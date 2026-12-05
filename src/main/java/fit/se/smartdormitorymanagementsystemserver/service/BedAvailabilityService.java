package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.registration.BedAvailabilityDtos.BedAvailabilityEvent;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.BedAvailabilityDtos.BedAvailabilitySnapshot;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.BedAvailabilityDtos.BedHoldResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import jakarta.annotation.PreDestroy;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Chọn giường realtime khi đăng ký KTX.
 * <ul>
 *   <li>Sinh viên bấm chọn giường → giữ tạm giường đó trong {@code holdSeconds} (client gia hạn định kỳ khi còn ở
 *   màn chọn). Người khác không chọn/đặt được giường đang bị giữ; mỗi sinh viên chỉ giữ một giường.</li>
 *   <li>Mọi lần giữ/nhả và mọi thay đổi bản ghi giường (sau commit) được phát lên {@link #TOPIC} kèm số giường còn
 *   chọn được của phòng/tầng/tòa, để client ẩn ngay phòng/tầng/tòa đã hết chỗ.</li>
 * </ul>
 * Lượt giữ nằm trong bộ nhớ (một instance server) — mất khi khởi động lại cũng không sao vì chỉ là giữ tạm.
 */
@Slf4j
@Service
public class BedAvailabilityService {
    public static final String TOPIC = "/topic/registration/beds";
    private static final Object PENDING_KEY = new Object();
    private static volatile BedAvailabilityService instance;

    /** Vị trí và trạng thái của một giường dùng để tính số giường trống. */
    private record Location(
            String bedId, BedStatus status, String roomId, String floorId, String buildingId, Gender floorGender,
            RoomStatus roomStatus) {}

    /** {@code expiresAt}: hạn gia hạn gần nhất (không vượt {@code deadline}); {@code deadline}: giữ tối đa tính từ lúc chọn. */
    private record Hold(String studentId, Location location, OffsetDateTime expiresAt, OffsetDateTime deadline) {
        /** Lượt giữ giường đã hết hạn. */
        boolean expired(OffsetDateTime now) {
            return !expiresAt.isAfter(now);
        }
    }

    private final Map<String, Hold> holds = new ConcurrentHashMap<>();
    private final BedRepository bedRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final TransactionTemplate readOnlyTx;
    private final ExecutorService publisher = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "bed-availability-publisher");
        thread.setDaemon(true);
        return thread;
    });
    private final long holdSeconds;
    private final long maxHoldMinutes;

    /** Tạo dịch vụ giữ giường tạm thời khi sinh viên chọn giường đăng ký và đẩy số giường trống realtime. */
    public BedAvailabilityService(
            BedRepository bedRepository,
            SimpMessagingTemplate messagingTemplate,
            PlatformTransactionManager transactionManager,
            @Value("${app.registration.bed-hold-seconds:120}") long holdSeconds,
            @Value("${app.registration.bed-hold-max-minutes:10}") long maxHoldMinutes) {
        this.bedRepository = bedRepository;
        this.messagingTemplate = messagingTemplate;
        this.readOnlyTx = new TransactionTemplate(transactionManager);
        this.readOnlyTx.setReadOnly(true);
        this.holdSeconds = holdSeconds;
        this.maxHoldMinutes = maxHoldMinutes;
        instance = this;
    }

    /** Dừng luồng phát realtime khi tắt ứng dụng. */
    @PreDestroy
    void shutdown() {
        publisher.shutdownNow();
        if (instance == this) {
            instance = null;
        }
    }

    /** Gọi từ {@code BedChangeListener}: gom các giường đổi trong giao dịch, phát sau khi commit. */
    public static void notifyBedChanged(String bedId) {
        BedAvailabilityService service = instance;
        if (service != null && bedId != null) {
            service.bedChanged(bedId);
        }
    }

    /** Khi giường thay đổi: phát lại số giường trống sau khi giao dịch commit. */
    @SuppressWarnings("unchecked")
    void bedChanged(String bedId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            publishAsync(List.of(bedId));
            return;
        }
        Set<String> pending = (Set<String>) TransactionSynchronizationManager.getResource(PENDING_KEY);
        if (pending == null) {
            Set<String> ids = new LinkedHashSet<>();
            TransactionSynchronizationManager.bindResource(PENDING_KEY, ids);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    TransactionSynchronizationManager.unbindResourceIfPossible(PENDING_KEY);
                    if (status == STATUS_COMMITTED) {
                        publishAsync(List.copyOf(ids));
                    }
                }
            });
            pending = ids;
        }
        pending.add(bedId);
    }

    // ── Giữ giường ─────────────────────────────────────────────────────────

    /**
     * Giữ (hoặc gia hạn) giường cho sinh viên; nhả giường khác sinh viên đang giữ. Giường đang bị người khác giữ
     * → 409. Nơi gọi đã kiểm tra giường còn trống, đúng giới tính.
     * <p>
     * Một lượt giữ kéo dài tối đa {@code maxHoldMinutes} tính từ lúc bấm chọn, dù client có gia hạn liên tục (sinh
     * viên chọn giường rồi bỏ đó). {@code renew = true} chỉ gia hạn lượt đang có: lượt đã hết thì báo
     * {@code BED_HOLD_EXPIRED}, sinh viên phải tự bấm chọn lại.
     */
    public BedHoldResponse hold(String studentId, String bedId, boolean renew) {
        Location location = loadLocation(bedId);
        if (location == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy giường");
        }
        OffsetDateTime now = now();
        boolean[] conflict = {false};
        boolean[] lapsed = {false};
        boolean[] fresh = {false};
        Hold hold = holds.compute(bedId, (id, existing) -> {
            boolean active = existing != null && !existing.expired(now);
            if (active && !existing.studentId().equals(studentId)) {
                conflict[0] = true;
                return existing;
            }
            if (active) {
                // Gia hạn: giữ nguyên mốc tối đa của lượt chọn ban đầu.
                return new Hold(studentId, location, capped(now, existing.deadline()), existing.deadline());
            }
            if (renew) {
                // Lượt cũ (nếu còn trong map) để purgeExpired dọn và phát "available".
                lapsed[0] = true;
                return existing;
            }
            fresh[0] = true;
            OffsetDateTime deadline = now.plusMinutes(maxHoldMinutes);
            return new Hold(studentId, location, capped(now, deadline), deadline);
        });
        if (conflict[0]) {
            throw new ApiException(HttpStatus.CONFLICT, "Giường đang được sinh viên khác chọn", "BED_HELD", null);
        }
        if (lapsed[0]) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Đã hết " + maxHoldMinutes + " phút giữ giường, vui lòng chọn lại", "BED_HOLD_EXPIRED", null);
        }
        List<Location> released = releaseWhere(studentId, bedId);
        if (fresh[0]) {
            released.add(location);
        }
        publishLocationsAsync(released);
        return toResponse(bedId, hold);
    }

    /** Nhả mọi giường sinh viên đang giữ (rời màn chọn, bỏ chọn giường). */
    public void release(String studentId) {
        publishLocationsAsync(releaseWhere(studentId, null));
    }

    /** Đã tạo đăng ký cho {@code bedId}: bỏ lượt giữ mà không phát "available" (giường sẽ được phát RESERVED). */
    public void consume(String studentId, String bedId) {
        holds.computeIfPresent(bedId, (id, existing) -> existing.studentId().equals(studentId) ? null : existing);
        release(studentId);
    }

    /** Giường đang được sinh viên khác giữ (chưa hết hạn). */
    public boolean heldByOther(String bedId, String studentId) {
        Hold hold = holds.get(bedId);
        return hold != null && !hold.expired(now()) && !hold.studentId().equals(studentId);
    }

    /** Định kỳ: bỏ các lượt giữ giường đã hết hạn và phát lại số giường trống. */
    @Scheduled(fixedDelayString = "${app.registration.bed-hold-scan-ms:10000}")
    public void purgeExpired() {
        OffsetDateTime now = now();
        List<Location> expired = new ArrayList<>();
        holds.forEach((bedId, hold) -> {
            if (hold.expired(now) && holds.remove(bedId, hold)) {
                expired.add(hold.location());
            }
        });
        publishLocationsAsync(expired);
    }

    /** Bỏ các lượt giữ của sinh viên (trừ giường cần giữ lại); trả vị trí đã giải phóng. */
    private List<Location> releaseWhere(String studentId, String keepBedId) {
        List<Location> released = new ArrayList<>();
        holds.forEach((bedId, hold) -> {
            if (hold.studentId().equals(studentId) && !bedId.equals(keepBedId) && holds.remove(bedId, hold)) {
                released.add(hold.location());
            }
        });
        return released;
    }

    // ── Ảnh chụp số chỗ ────────────────────────────────────────────────────

    /** Số giường trống theo phòng/tầng/tòa cho sinh viên (trừ giường người khác đang giữ). */
    public BedAvailabilitySnapshot snapshot(String studentId, Gender studentGender) {
        return snapshot(studentId, studentGender, Map.of());
    }

    /** Như {@link #snapshot(String, Gender)} và cộng thêm giường đặt trước được của đợt theo kỳ. */
    public BedAvailabilitySnapshot snapshot(
            String studentId, Gender studentGender, Map<String, LocalDate> preBookable) {
        return snapshot(studentId, studentGender, preBookable, TermGenders.NONE);
    }

    /**
     * Như {@link #snapshot(String, Gender, Map)}, số giường theo tòa đếm theo giới tính tầng của kỳ đang đăng ký
     * ({@code termGenders}) thay vì giới tính hiện tại.
     */
    public BedAvailabilitySnapshot snapshot(
            String studentId, Gender studentGender, Map<String, LocalDate> preBookable, TermGenders termGenders) {
        OffsetDateTime now = now();
        List<Object[]> rows = new ArrayList<>();
        for (Object[] row : bedRepository.countBedsByRoom(BedStatus.AVAILABLE, RoomStatus.MAINTENANCE)) {
            rows.add(new Object[] {row[0], row[1], row[2], termGenders.of((String) row[1], (Gender) row[3]), row[4]});
        }
        if (!preBookable.isEmpty()) {
            for (Object[] row : bedRepository.findLocations(preBookable.keySet())) {
                Location location = toLocation(row);
                rows.add(new Object[] {
                    location.roomId(), location.floorId(), location.buildingId(),
                    termGenders.of(location.floorId(), location.floorGender()), 1L});
            }
        }
        List<Hold> others = new ArrayList<>();
        BedHoldResponse mine = null;
        for (Map.Entry<String, Hold> entry : holds.entrySet()) {
            Hold hold = entry.getValue();
            if (hold.expired(now)) {
                continue;
            }
            if (hold.studentId().equals(studentId)) {
                mine = toResponse(entry.getKey(), hold);
            } else {
                others.add(hold);
            }
        }
        Counts counts = Counts.of(rows, others, termGenders);
        Map<String, Long> buildings = new HashMap<>();
        counts.byBuildingGender.forEach((buildingId, perGender) -> {
            long value = studentGender == null ? perGender.getOrDefault("all", 0L)
                    : perGender.getOrDefault(genderKey(studentGender), 0L);
            if (value > 0) {
                buildings.put(buildingId, value);
            }
        });
        return new BedAvailabilitySnapshot(
                others.stream().map(hold -> hold.location().bedId()).toList(), mine,
                positive(counts.byRoom), positive(counts.byFloor), buildings, now, Map.copyOf(preBookable),
                termGenders.hasOverrides());
    }

    // ── Phát realtime ──────────────────────────────────────────────────────

    /** Phát số giường trống của các giường thay đổi (chạy nền). */
    private void publishAsync(Collection<String> bedIds) {
        if (bedIds.isEmpty()) {
            return;
        }
        submit(() -> {
            for (Object[] row : bedRepository.findLocations(bedIds)) {
                Location location = toLocation(row);
                if (location.status() != BedStatus.AVAILABLE) {
                    // Giường đã được đặt/ở/bảo trì: lượt giữ (nếu còn) không còn ý nghĩa.
                    holds.remove(location.bedId());
                }
                publish(location);
            }
        });
    }

    /** Phát số giường trống của các vị trí cho trước (chạy nền). */
    private void publishLocationsAsync(List<Location> locations) {
        if (locations.isEmpty()) {
            return;
        }
        publishAsync(locations.stream().map(Location::bedId).toList());
    }

    /** Đưa tác vụ phát realtime vào luồng nền; hàng đợi đầy thì bỏ qua. */
    private void submit(Runnable task) {
        try {
            publisher.execute(() -> {
                try {
                    readOnlyTx.executeWithoutResult(status -> task.run());
                } catch (Exception exception) {
                    log.warn("Cannot publish bed availability", exception);
                }
            });
        } catch (Exception exception) {
            log.warn("Cannot schedule bed availability publish", exception);
        }
    }

    /** Gửi số giường trống mới của phòng/tầng/tòa qua WebSocket. */
    private void publish(Location location) {
        OffsetDateTime now = now();
        List<Hold> active = holds.values().stream()
                .filter(hold -> !hold.expired(now)
                        && hold.location().buildingId().equals(location.buildingId()))
                .toList();
        Counts counts = Counts.of(
                bedRepository.countBedsByRoomInBuilding(
                        BedStatus.AVAILABLE, RoomStatus.MAINTENANCE, location.buildingId()),
                active);
        boolean held = location.status() == BedStatus.AVAILABLE && holds.containsKey(location.bedId())
                && !holds.get(location.bedId()).expired(now);
        String status = held ? "held" : location.status().name().toLowerCase(Locale.ROOT);
        BedAvailabilityEvent event = new BedAvailabilityEvent(
                location.bedId(), location.roomId(), location.floorId(), location.buildingId(), status,
                counts.byRoom.getOrDefault(location.roomId(), 0L),
                counts.byFloor.getOrDefault(location.floorId(), 0L),
                counts.byBuildingGender.getOrDefault(location.buildingId(),
                        Map.of("all", 0L, "male", 0L, "female", 0L)),
                now);
        try {
            messagingTemplate.convertAndSend(TOPIC, event);
        } catch (Exception exception) {
            log.warn("Cannot publish bed availability to {}", TOPIC, exception);
        }
    }

    /** Số giường còn chọn được (AVAILABLE trừ giường đang bị giữ) theo phòng, tầng và tòa × giới tính. */
    private static final class Counts {
        final Map<String, Long> byRoom = new HashMap<>();
        final Map<String, Long> byFloor = new HashMap<>();
        final Map<String, Map<String, Long>> byBuildingGender = new HashMap<>();

        /** Đếm giường trống theo phòng/tầng/tòa/giới tính, trừ giường đang được giữ. */
        static Counts of(List<Object[]> rows, List<Hold> holds) {
            return of(rows, holds, TermGenders.NONE);
        }

        /** Như {@link #of(List, List)}; giới tính tầng của giường đang giữ tính theo {@code termGenders}. */
        static Counts of(List<Object[]> rows, List<Hold> holds, TermGenders termGenders) {
            Counts counts = new Counts();
            for (Object[] row : rows) {
                counts.add((String) row[0], (String) row[1], (String) row[2], (Gender) row[3],
                        ((Number) row[4]).longValue());
            }
            for (Hold hold : holds) {
                Location location = hold.location();
                if (counts.byRoom.getOrDefault(location.roomId(), 0L) > 0) {
                    counts.add(location.roomId(), location.floorId(), location.buildingId(),
                            termGenders.of(location.floorId(), location.floorGender()), -1);
                }
            }
            return counts;
        }

        /** Cộng số giường vào các cấp phòng, tầng, tòa và giới tính. */
        private void add(String roomId, String floorId, String buildingId, Gender floorGender, long delta) {
            byRoom.merge(roomId, delta, Long::sum);
            byFloor.merge(floorId, delta, Long::sum);
            Map<String, Long> perGender = byBuildingGender.computeIfAbsent(buildingId, id -> new HashMap<>(
                    Map.of("all", 0L, "male", 0L, "female", 0L)));
            perGender.merge("all", delta, Long::sum);
            if (floorGender == null || floorGender == Gender.MALE) {
                perGender.merge("male", delta, Long::sum);
            }
            if (floorGender == null || floorGender == Gender.FEMALE) {
                perGender.merge("female", delta, Long::sum);
            }
        }
    }

    /** Vị trí của giường; không thấy thì null. */
    private Location loadLocation(String bedId) {
        List<Object[]> rows = bedRepository.findLocations(List.of(bedId));
        return rows.isEmpty() ? null : toLocation(rows.get(0));
    }

    /** Vị trí giường từ một dòng truy vấn. */
    private static Location toLocation(Object[] row) {
        return new Location((String) row[0], (BedStatus) row[1], (String) row[2], (String) row[3],
                (String) row[4], (Gender) row[5], (RoomStatus) row[6]);
    }

    /** Thông tin lượt giữ giường trả về. */
    private static BedHoldResponse toResponse(String bedId, Hold hold) {
        Location location = hold.location();
        return new BedHoldResponse(bedId, location.roomId(), location.floorId(), location.buildingId(),
                hold.expiresAt(), hold.deadline());
    }

    /** Gia hạn giữ giường nhưng không vượt hạn chót. */
    private OffsetDateTime capped(OffsetDateTime now, OffsetDateTime deadline) {
        OffsetDateTime renewed = now.plusSeconds(holdSeconds);
        return renewed.isAfter(deadline) ? deadline : renewed;
    }

    /** Chỉ giữ các mục có số lượng dương. */
    private static Map<String, Long> positive(Map<String, Long> values) {
        Map<String, Long> result = new HashMap<>();
        values.forEach((key, value) -> {
            if (value > 0) {
                result.put(key, value);
            }
        });
        return result;
    }

    /** Khóa giới tính: male hoặc female. */
    private static String genderKey(Gender gender) {
        return gender == Gender.MALE ? "male" : "female";
    }

    /** Thời điểm hiện tại (UTC). */
    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }
}
