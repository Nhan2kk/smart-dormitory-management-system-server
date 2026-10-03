package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.utilitytariff.TariffDtos;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffTier;
import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffVersion;
import fit.se.smartdormitorymanagementsystemserver.repository.UtilityTariffVersionRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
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
    private final EntityManager entityManager;
    public UtilityTariffService(UtilityTariffVersionRepository repository, UtilityPricingService pricing,
                               CurrentUserService users, AuditLogService audit, EntityManager entityManager) {
        this.repository = repository; this.pricing = pricing; this.users = users; this.audit = audit;
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public List<TariffDtos.Tariff> search(TariffDtos.Search request) {
        List<UtilityTariffVersion> all = request != null && request.commodity() != null
                ? repository.findByCommodityOrderByEffectiveFromDesc(validateCommodity(request.commodity()))
                : repository.findAll();
        return all.stream().filter(t -> request == null || request.status() == null || effectiveStatus(t).equals(request.status()))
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
        UtilityTariffVersion saved = repository.saveAndFlush(tariff);
        log("CREATE", saved);
        return response(saved);
    }

    @Transactional
    public TariffDtos.Tariff update(TariffDtos.Update request) {
        if (request == null) bad("Thiếu request");
        UtilityTariffVersion tariff = find(request.tariffId());
        requireDraft(tariff); requireVersion(tariff, request.version());
        if (request.effectiveFrom() != null) tariff.setEffectiveFrom(request.effectiveFrom());
        String mode = request.pricingMode() == null ? tariff.getPricingMode() : validateMode(request.pricingMode());
        List<TariffDtos.Tier> tiers = request.tiers() == null ? tariff.getTiers().stream()
                .map(t -> new TariffDtos.Tier(t.getLowerInclusive(), t.getUpperExclusive(), t.getUnitPrice())).toList() : request.tiers();
        validateTiers(tiers, mode);
        tariff.setPricingMode(mode);
        if (request.tiers() != null) setTiers(tariff, tiers);
        tariff.setUpdatedAt(OffsetDateTime.now());
        UtilityTariffVersion saved = repository.saveAndFlush(tariff);
        log("UPDATE", saved);
        return response(saved);
    }

    @Transactional(readOnly = true)
    public TariffDtos.Calculation preview(TariffDtos.Preview request) {
        if (request == null || request.consumption() == null) bad("Thiếu sản lượng");
        return pricing.calculate(find(request.tariffId()), request.consumption());
    }

    @Transactional
    public TariffDtos.Tariff activate(TariffDtos.Activate request) {
        if (request == null) bad("Thiếu request");
        UtilityTariffVersion tariff = find(request.tariffId());
        requireDraft(tariff); requireVersion(tariff, request.version());
        if (request.effectiveFrom() != null) tariff.setEffectiveFrom(request.effectiveFrom());
        validateTiers(tariff.getTiers().stream().map(t -> new TariffDtos.Tier(t.getLowerInclusive(), t.getUpperExclusive(), t.getUnitPrice())).toList(), tariff.getPricingMode());
        // Serialize activation for one commodity even when there is no existing active row to lock.
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(:commodity))")
                .setParameter("commodity", tariff.getCommodity()).getSingleResult();
        List<UtilityTariffVersion> others = repository.findByCommodityOrderByEffectiveFromDesc(tariff.getCommodity()).stream()
                .filter(t -> !t.getId().equals(tariff.getId()))
                .filter(t -> "ACTIVE".equals(t.getStatus()) || "SCHEDULED".equals(t.getStatus()))
                .toList();
        if (others.stream().anyMatch(t -> t.getEffectiveFrom().equals(tariff.getEffectiveFrom()))) bad("Đã có giá bắt đầu cùng ngày");
        UtilityTariffVersion previous = others.stream().filter(t -> t.getEffectiveFrom().isBefore(tariff.getEffectiveFrom()))
                .max(Comparator.comparing(UtilityTariffVersion::getEffectiveFrom)).orElse(null);
        UtilityTariffVersion next = others.stream().filter(t -> t.getEffectiveFrom().isAfter(tariff.getEffectiveFrom()))
                .min(Comparator.comparing(UtilityTariffVersion::getEffectiveFrom)).orElse(null);
        if (previous != null) { previous.setEffectiveTo(tariff.getEffectiveFrom()); repository.save(previous); }
        tariff.setEffectiveTo(next == null ? null : next.getEffectiveFrom());
        tariff.setStatus(tariff.getEffectiveFrom().isAfter(LocalDate.now(VN)) ? "SCHEDULED" : "ACTIVE");
        tariff.setActivatedBy(users.getCurrentUser().getUsername()); tariff.setActivatedAt(OffsetDateTime.now());
        UtilityTariffVersion saved = repository.saveAndFlush(tariff);
        log("ACTIVATE", saved);
        return response(saved);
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
    private void requireDraft(UtilityTariffVersion tariff) { if (!"DRAFT".equals(tariff.getStatus())) bad("Chỉ sửa được bản nháp"); }
    private void requireVersion(UtilityTariffVersion tariff, Long version) {
        if (version == null || tariff.getVersion() != version) throw new ApiException(HttpStatus.CONFLICT, "Cấu hình đã được người khác cập nhật");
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
