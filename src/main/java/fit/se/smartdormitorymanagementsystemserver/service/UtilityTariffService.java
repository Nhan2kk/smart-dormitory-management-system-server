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
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UtilityTariffService {
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    private final UtilityTariffVersionRepository repository;
    private final UtilityPricingService pricing;
    private final CurrentUserService users;
    private final AuditLogService audit;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private final EntityManager entityManager;
    private final RoomUtilityNotifier notifier;
    private final RoomUtilityDirectory directory;
    public UtilityTariffService(UtilityTariffVersionRepository repository, UtilityPricingService pricing,
                               CurrentUserService users, AuditLogService audit, EntityManager entityManager,
                               RoomUtilityNotifier notifier, RoomUtilityDirectory directory) {
        this.repository = repository; this.pricing = pricing; this.users = users; this.audit = audit;
        this.entityManager = entityManager; this.notifier = notifier; this.directory = directory;
    }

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

    @Transactional
    public TariffDtos.Tariff create(TariffDtos.Create request) {
        if (request == null || request.effectiveFrom() == null) bad("Thiếu ngày hiệu lực");
        String commodity = validateCommodity(request.commodity());
        String mode = validateMode(request.pricingMode());
        validateTiers(request.tiers(), mode);
        UtilityTariffVersion tariff = new UtilityTariffVersion();
        tariff.setCommodity(commodity); tariff.setPricingMode(mode); tariff.setEffectiveFrom(request.effectiveFrom());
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
                .collect(java.util.stream.Collectors.joining("; "));
    }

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
            return pricing.calculate(unsavedTariff, request.consumption());
        }
        return pricing.calculate(find(request.tariffId()), request.consumption());
    }

    private void lockCommodity(String commodity) {
        // Serialize publication even when no previous tariff row exists to lock.
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(:commodity))")
                .setParameter("commodity", commodity).getSingleResult();
    }
    private List<UtilityTariffVersion> publishedTariffs(String commodity) {
        return repository.findByCommodityOrderByEffectiveFromDesc(commodity).stream()
                .filter(t -> !"DRAFT".equals(t.getStatus()))
                .toList();
    }

    private void setTiers(UtilityTariffVersion tariff, List<TariffDtos.Tier> input) {
        while (tariff.getTiers().size() > input.size())
            tariff.getTiers().remove(tariff.getTiers().size() - 1);
        for (int i = 0; i < input.size(); i++) {
            TariffDtos.Tier row = input.get(i);
            UtilityTariffTier tier;
            if (i < tariff.getTiers().size()) tier = tariff.getTiers().get(i);
            else {
                tier = new UtilityTariffTier(); tier.setTariff(tariff); tariff.getTiers().add(tier);
            }
            tier.setOrdinal(i);
            tier.setLowerInclusive(row.lowerInclusive()); tier.setUpperExclusive(row.upperExclusive()); tier.setUnitPrice(row.unitPrice());
        }
    }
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
    private String validateCommodity(String value) {
        if (!"ELECTRICITY".equals(value) && !"WATER".equals(value)) bad("Loại giá không hợp lệ");
        return value;
    }
    private String validateMode(String value) {
        if (!"PROGRESSIVE".equals(value) && !"FLAT_PER_UNIT".equals(value)) bad("Kiểu giá không hợp lệ");
        return value;
    }
    private UtilityTariffVersion find(String id) {
        if (id == null) bad("Thiếu mã giá");
        return repository.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy cấu hình giá"));
    }
    private void bad(String message) { throw new ApiException(HttpStatus.BAD_REQUEST, message); }
    private TariffDtos.Tariff response(UtilityTariffVersion t) {
        return new TariffDtos.Tariff(t.getId(), t.getCommodity(), t.getPricingMode(), t.getEffectiveFrom(), t.getEffectiveTo(),
                effectiveStatus(t), t.getVersion(), t.getTiers().stream().map(x -> new TariffDtos.Tier(x.getLowerInclusive(), x.getUpperExclusive(), x.getUnitPrice())).toList(),
                t.getCreatedBy(), t.getCreatedAt());
    }
    private String effectiveStatus(UtilityTariffVersion tariff) {
        if ("DRAFT".equals(tariff.getStatus())) return "DRAFT";
        LocalDate today = LocalDate.now(VN);
        if (tariff.getEffectiveTo() != null && !tariff.getEffectiveTo().isAfter(today)) return "SUPERSEDED";
        return tariff.getEffectiveFrom().isAfter(today) ? "SCHEDULED" : "ACTIVE";
    }
    private void log(String action, UtilityTariffVersion tariff) {
        audit.recordSuccessAfterCommit("UTILITY_TARIFF", action, "Cấu hình giá điện nước", "UTILITY_TARIFF",
                tariff.getId(), tariff.getCommodity(), null, response(tariff), users.getCurrentUser(), Map.of());
    }
}
