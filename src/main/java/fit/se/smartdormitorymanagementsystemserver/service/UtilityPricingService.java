package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.utilitytariff.TariffDtos;
import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffVersion;
import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffTier;
import fit.se.smartdormitorymanagementsystemserver.repository.UtilityTariffVersionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UtilityPricingService {
    private final UtilityTariffVersionRepository repository;
    public UtilityPricingService(UtilityTariffVersionRepository repository) { this.repository = repository; }

    @Transactional(readOnly = true)
    public UtilityTariffVersion tariffAt(String commodity, LocalDate date) {
        return repository.findByCommodityOrderByEffectiveFromDesc(commodity).stream()
                .filter(t -> !"DRAFT".equals(t.getStatus()) && !"SUPERSEDED".equals(t.getStatus()))
                .filter(t -> !t.getEffectiveFrom().isAfter(date))
                .filter(t -> t.getEffectiveTo() == null || date.isBefore(t.getEffectiveTo()))
                .findFirst().orElse(null);
    }

    @Transactional(readOnly = true)
    public UtilityTariffVersion tariffForMonth(String commodity, YearMonth month) {
        UtilityTariffVersion first = tariffAt(commodity, month.atDay(1));
        if (first == null) return null;
        UtilityTariffVersion last = tariffAt(commodity, month.atEndOfMonth());
        return last != null && first.getId().equals(last.getId()) ? first : null;
    }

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
