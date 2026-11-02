package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.utilitytariff.TariffDtos;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffTier;
import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffVersion;
import fit.se.smartdormitorymanagementsystemserver.repository.UtilityTariffVersionRepository;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityDirectory;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityNotifier;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Biểu giá điện nước: tra cứu, tạo phiên bản giá mới, xem trước và tính tiền theo bậc. */
@Service
public class UtilityTariffService {
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private final UtilityTariffVersionRepository repository;
    private final CurrentUserService users;
    private final AuditLogService audit;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final EntityManager entityManager;
    private final RoomUtilityNotifier notifier;
    private final RoomUtilityDirectory directory;
    /** Tạo dịch vụ biểu giá. */
    public UtilityTariffService(UtilityTariffVersionRepository repository,
                               CurrentUserService users, AuditLogService audit, EntityManager entityManager,
                               RoomUtilityNotifier notifier, RoomUtilityDirectory directory) {
        this.repository = repository;
        this.users = users;
        this.audit = audit;
        this.entityManager = entityManager;
        this.notifier = notifier;
        this.directory = directory;
    }

    /** Danh sách giá (bỏ bản nháp) theo loại, trạng thái, thời điểm; phân trang. */
    @Transactional(readOnly = true)
    public List<TariffDtos.Tariff> search(TariffDtos.Search request) {
        List<UtilityTariffVersion> all = request != null && request.commodity() != null
                ? repository.findByCommodityOrderByEffectiveFromDesc(validateCommodity(request.commodity()))
                : repository.findAll();
        return all.stream().filter(t -> !"DRAFT".equals(t.getStatus()))
                .filter(t -> request == null || request.status() == null || effectiveStatus(t).equals(request.status()))
                .filter(t -> request == null || request.at() == null || (!t.getEffectiveFrom().isAfter(request.at())
                        && (t.getEffectiveTo() == null || request.at().isBefore(t.getEffectiveTo()))))
                .sorted(Comparator.comparing(UtilityTariffVersion::getCreatedAt).reversed())
                .skip(request == null || request.page() == null || request.size() == null ? 0L : (long) Math.max(0, request.page()) * Math.max(1, request.size()))
                .limit(request == null || request.size() == null ? 100 : Math.max(1, Math.min(100, request.size())))
                .map(this::response).toList();
    }

    /** Tạo phiên bản giá mới từ ngày 01 của tháng, đóng giá cũ, ghi nhật ký và thông báo sinh viên. */
    @Transactional
    public TariffDtos.Tariff create(TariffDtos.Create request) {
        if (request == null || request.effectiveFrom() == null) bad("Thiếu ngày hiệu lực");
        String commodity = validateCommodity(request.commodity());
        String mode = validateMode(request.pricingMode());
        validateTiers(request.tiers(), mode);
        UtilityTariffVersion tariff = new UtilityTariffVersion();
        tariff.setCommodity(commodity);
        tariff.setPricingMode(mode);
        tariff.setEffectiveFrom(request.effectiveFrom());
        tariff.setCreator(users.getCurrentUser());
        tariff.setCreatedBy(users.getCurrentUser().getUsername());
        setTiers(tariff, request.tiers());
        lockCommodity(commodity);
        List<UtilityTariffVersion> others = publishedTariffs(commodity);
        validateEffectiveMonth(tariff.getEffectiveFrom(), others);
        if (others.stream().anyMatch(t -> t.getEffectiveFrom().equals(tariff.getEffectiveFrom())))
            bad("Đã có giá bắt đầu cùng ngày");
        UtilityTariffVersion previous = others.stream().filter(t -> t.getEffectiveFrom().isBefore(tariff.getEffectiveFrom()))
                .max(Comparator.comparing(UtilityTariffVersion::getEffectiveFrom)).orElse(null);
        UtilityTariffVersion next = others.stream().filter(t -> t.getEffectiveFrom().isAfter(tariff.getEffectiveFrom()))
                .min(Comparator.comparing(UtilityTariffVersion::getEffectiveFrom)).orElse(null);
        if (previous != null) { previous.setEffectiveTo(tariff.getEffectiveFrom()); repository.save(previous); }
        tariff.setEffectiveTo(next == null ? null : next.getEffectiveFrom());
        tariff.setStatus(tariff.getEffectiveFrom().isAfter(LocalDate.now(VN)) ? "SCHEDULED" : "ACTIVE");
        tariff.setActivator(users.getCurrentUser());
        tariff.setActivatedBy(users.getCurrentUser().getUsername());
        tariff.setActivatedAt(OffsetDateTime.now());
        UtilityTariffVersion saved = repository.saveAndFlush(tariff);
        log("CREATE", saved);
        notifyStudents(saved, previous);
        return response(saved);
    }

    /**
     * Giá chỉ đổi theo tháng: ngày hiệu lực luôn là ngày 01. Khi đang có giá áp dụng, giá mới (dù tạo
     * giữa tháng) chỉ có hiệu lực từ ngày 01 tháng sau trở đi, để tháng/kỳ đang chạy giữ nguyên giá cũ.
     * Chưa từng có giá thì cho phép bắt đầu từ ngày 01 tháng hiện tại.
     */
    private void validateEffectiveMonth(LocalDate from, List<UtilityTariffVersion> published) {
        if (from.getDayOfMonth() != 1) bad("Giá mới chỉ áp dụng từ ngày 01 của tháng");
        LocalDate today = LocalDate.now(VN);
        LocalDate thisMonth = today.withDayOfMonth(1);
        boolean inUse = published.stream().anyMatch(t -> !t.getEffectiveFrom().isAfter(today));
        LocalDate earliest = inUse ? thisMonth.plusMonths(1) : thisMonth;
        if (from.isBefore(earliest))
            bad(inUse
                    ? "Đang có giá áp dụng: giá mới chỉ áp dụng từ " + DAY.format(earliest) + " (tháng sau) trở đi"
                    : "Không thể áp dụng giá cho tháng đã qua");
    }

    /**
     * Báo cho toàn bộ sinh viên đang ở KTX khi có giá mới: ngày áp dụng, giá cũ (nếu có) và bảng giá
     * mới. Ghi outbox cùng transaction nên chỉ gửi khi lưu giá thành công.
     */
    private void notifyStudents(UtilityTariffVersion tariff, UtilityTariffVersion previous) {
        List<String> recipients = directory.residentIds();
        if (recipients.isEmpty()) return;
        boolean electric = "ELECTRICITY".equals(tariff.getCommodity());
        String name = electric ? "điện" : "nước";
        String unit = electric ? "kWh" : "m³";
        String text = "Giá " + name + " mới áp dụng từ " + DAY.format(tariff.getEffectiveFrom())
                + "; tháng và kỳ hóa đơn đang chạy vẫn tính theo giá cũ. "
                + (previous == null ? "" : "Giá cũ: " + tiers(previous, unit) + ". ")
                + "Giá mới: " + tiers(tariff, unit) + ".";
        notifier.enqueue("UTILITY_TARIFF:CREATED:" + tariff.getId(), recipients,
                "Thay đổi giá " + name, text, RoomUtilityNotifier.STUDENT_PATH, null, false);
    }

    /** Mô tả bậc giá: "0–50 kWh: 1.984 ₫/kWh; từ 50 kWh: 2.050 ₫/kWh". */
    private static String tiers(UtilityTariffVersion tariff, String unit) {
        return tariff.getTiers().stream().sorted(Comparator.comparingInt(UtilityTariffTier::getOrdinal))
                .map(t -> (t.getUpperExclusive() == null
                        ? (t.getLowerInclusive().signum() == 0 ? "" : "từ " + t.getLowerInclusive().stripTrailingZeros().toPlainString() + " " + unit + ": ")
                        : t.getLowerInclusive().stripTrailingZeros().toPlainString() + "–" + t.getUpperExclusive().stripTrailingZeros().toPlainString() + " " + unit + ": ")
                        + RoomUtilityNotifier.money(t.getUnitPrice()) + "/" + unit)
                .collect(Collectors.joining("; "));
    }

    /** Tính thử tiền theo giá đã lưu hoặc bảng bậc gửi lên. */
    @Transactional(readOnly = true)
    public TariffDtos.Calculation preview(TariffDtos.Preview request) {
        if (request == null || request.consumption() == null || request.consumption().signum() < 0)
            bad("Sản lượng không hợp lệ");
        if (request.pricingMode() != null || request.tiers() != null) {
            String mode = validateMode(request.pricingMode());
            validateTiers(request.tiers(), mode);
            UtilityTariffVersion unsavedTariff = new UtilityTariffVersion();
            unsavedTariff.setPricingMode(mode);
            setTiers(unsavedTariff, request.tiers());
            return calculate(unsavedTariff, request.consumption());
        }
        return calculate(find(request.tariffId()), request.consumption());
    }

    /** Khóa tư vấn theo loại giá để tuần tự hóa việc tạo giá. */
    private void lockCommodity(String commodity) {
        // Serialize publication even when no previous tariff row exists to lock.
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(:commodity))")
                .setParameter("commodity", commodity).getSingleResult();
    }

    /** Các giá đã phát hành của loại, mới nhất trước. */
    private List<UtilityTariffVersion> publishedTariffs(String commodity) {
        return repository.findByCommodityOrderByEffectiveFromDesc(commodity).stream()
                .filter(t -> !"DRAFT".equals(t.getStatus()))
                .toList();
    }

    /** Thay bảng bậc giá theo dữ liệu gửi lên. */
    private void setTiers(UtilityTariffVersion tariff, List<TariffDtos.Tier> input) {
        while (tariff.getTiers().size() > input.size())
            tariff.getTiers().remove(tariff.getTiers().size() - 1);
        for (int i = 0; i < input.size(); i++) {
            TariffDtos.Tier row = input.get(i);
            UtilityTariffTier tier;
            if (i < tariff.getTiers().size()) tier = tariff.getTiers().get(i);
            else {
                tier = new UtilityTariffTier();
                tier.setTariff(tariff);
                tariff.getTiers().add(tier);
            }
            tier.setOrdinal(i);
            tier.setLowerInclusive(row.lowerInclusive());
            tier.setUpperExclusive(row.upperExclusive());
            tier.setUnitPrice(row.unitPrice());
        }
    }

    /** Bậc giá phải liên tục từ 0, giá không âm, bậc cuối không giới hạn; giá một mức chỉ có một bậc. */
    private void validateTiers(List<TariffDtos.Tier> tiers, String mode) {
        if (tiers == null || tiers.isEmpty()) bad("Cần ít nhất một bậc giá");
        if ("FLAT_PER_UNIT".equals(mode) && tiers.size() != 1) bad("Giá một mức chỉ có một bậc");
        BigDecimal next = BigDecimal.ZERO;
        for (int i = 0; i < tiers.size(); i++) {
            TariffDtos.Tier row = tiers.get(i);
            if (row == null || row.lowerInclusive() == null || row.unitPrice() == null
                    || row.lowerInclusive().compareTo(next) != 0 || row.unitPrice().signum() < 0) bad("Bậc giá không hợp lệ");
            if (i == tiers.size() - 1) { if (row.upperExclusive() != null) bad("Bậc cuối phải không giới hạn"); }
            else {
                if (row.upperExclusive() == null || row.upperExclusive().compareTo(row.lowerInclusive()) <= 0) bad("Ngưỡng bậc không hợp lệ");
                next = row.upperExclusive();
            }
        }
    }

    /** Loại giá phải là ELECTRICITY hoặc WATER. */
    private String validateCommodity(String value) {
        if (!"ELECTRICITY".equals(value) && !"WATER".equals(value)) bad("Loại giá không hợp lệ");
        return value;
    }

    /** Kiểu giá phải là PROGRESSIVE hoặc FLAT_PER_UNIT. */
    private String validateMode(String value) {
        if (!"PROGRESSIVE".equals(value) && !"FLAT_PER_UNIT".equals(value)) bad("Kiểu giá không hợp lệ");
        return value;
    }

    /** Giá theo id; thiếu thì 400, không thấy thì 404. */
    private UtilityTariffVersion find(String id) {
        if (id == null) bad("Thiếu mã giá");
        return repository.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy cấu hình giá"));
    }

    /** Báo lỗi 400 với nội dung cho trước. */
    private void bad(String message) {
        throw new ApiException(HttpStatus.BAD_REQUEST, message);
    }

    /** Giá trả về kèm trạng thái hiệu lực và bảng bậc. */
    private TariffDtos.Tariff response(UtilityTariffVersion t) {
        return new TariffDtos.Tariff(t.getId(), t.getCommodity(), t.getPricingMode(), t.getEffectiveFrom(), t.getEffectiveTo(),
                effectiveStatus(t), t.getVersion(), t.getTiers().stream().map(x -> new TariffDtos.Tier(x.getLowerInclusive(), x.getUpperExclusive(), x.getUnitPrice())).toList(),
                t.getCreatedBy(), t.getCreatedAt());
    }

    /** Trạng thái hiệu lực hôm nay: DRAFT, SUPERSEDED, SCHEDULED hoặc ACTIVE. */
    private String effectiveStatus(UtilityTariffVersion tariff) {
        if ("DRAFT".equals(tariff.getStatus())) return "DRAFT";
        LocalDate today = LocalDate.now(VN);
        if (tariff.getEffectiveTo() != null && !tariff.getEffectiveTo().isAfter(today)) return "SUPERSEDED";
        return tariff.getEffectiveFrom().isAfter(today) ? "SCHEDULED" : "ACTIVE";
    }

    /** Ghi nhật ký thao tác trên giá. */
    private void log(String action, UtilityTariffVersion tariff) {
        audit.recordSuccessAfterCommit("UTILITY_TARIFF", action, "Cấu hình giá điện nước", "UTILITY_TARIFF",
                tariff.getId(), tariff.getCommodity(), null, response(tariff), users.getCurrentUser(), Map.of());
    }

    /** Giá có hiệu lực của loại vào ngày cho trước; không có thì null. */
    @Transactional(readOnly = true)
    public UtilityTariffVersion tariffAt(String commodity, LocalDate date) {
        return repository.findByCommodityOrderByEffectiveFromDesc(commodity).stream()
                .filter(t -> !"DRAFT".equals(t.getStatus()) && !"SUPERSEDED".equals(t.getStatus()))
                .filter(t -> !t.getEffectiveFrom().isAfter(date))
                .filter(t -> t.getEffectiveTo() == null || date.isBefore(t.getEffectiveTo()))
                .findFirst().orElse(null);
    }

    /**
     * Giá áp dụng cho cả tháng: bản giá có hiệu lực ngày 01. Giá mới chỉ được đặt hiệu lực từ ngày 01
     * của một tháng sau (xem UtilityTariffService#create), nên giá không đổi giữa tháng; dữ liệu cũ có
     * giá bắt đầu giữa tháng thì tháng đó vẫn tính theo giá ngày 01, giá mới áp dụng từ tháng sau.
     */
    @Transactional(readOnly = true)
    public UtilityTariffVersion tariffForMonth(String commodity, YearMonth month) {
        return tariffAt(commodity, month.atDay(1));
    }

    /**
     * Giá áp dụng cho một kỳ hóa đơn: bản giá có hiệu lực vào ngày bắt đầu kỳ. Giá đổi trong kỳ thì kỳ
     * đó vẫn tính giá cũ, giá mới áp dụng từ kỳ sau — không chia sản lượng theo nhiều mức giá.
     */
    @Transactional(readOnly = true)
    public UtilityTariffVersion tariffForPeriod(String commodity, LocalDate periodStart) {
        return tariffAt(commodity, periodStart);
    }

    /** Tính tiền theo bậc cho sản lượng; thiếu giá hoặc dữ liệu thì trả trạng thái tương ứng. */
    public TariffDtos.Calculation calculate(UtilityTariffVersion tariff, BigDecimal consumption) {
        if (tariff == null) return new TariffDtos.Calculation(consumption, null, "MISSING", null, List.of());
        if (consumption == null || consumption.signum() < 0)
            return new TariffDtos.Calculation(consumption, null, "INSUFFICIENT_DATA", tariff.getId(), List.of());
        List<TariffDtos.Line> lines = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (UtilityTariffTier tier : tariff.getTiers().stream().sorted(Comparator.comparingInt(UtilityTariffTier::getOrdinal)).toList()) {
            BigDecimal limit = tier.getUpperExclusive() == null ? consumption : consumption.min(tier.getUpperExclusive());
            BigDecimal quantity = limit.subtract(tier.getLowerInclusive()).max(BigDecimal.ZERO);
            BigDecimal amount = quantity.multiply(tier.getUnitPrice());
            lines.add(new TariffDtos.Line(tier.getLowerInclusive(), tier.getUpperExclusive(), quantity, tier.getUnitPrice(), amount));
            total = total.add(amount);
        }
        return new TariffDtos.Calculation(consumption, total.setScale(0, RoundingMode.HALF_UP), "CONFIGURED", tariff.getId(), lines);
    }
}
