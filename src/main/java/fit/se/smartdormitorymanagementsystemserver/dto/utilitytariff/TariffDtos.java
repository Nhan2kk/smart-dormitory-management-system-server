package fit.se.smartdormitorymanagementsystemserver.dto.utilitytariff;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class TariffDtos {
    private TariffDtos() {}
    public record Tier(BigDecimal lowerInclusive, BigDecimal upperExclusive, BigDecimal unitPrice) {}
    public record Search(String commodity, String status, LocalDate at, Integer page, Integer size) {}
    public record Create(String commodity, String pricingMode, LocalDate effectiveFrom, List<Tier> tiers) {}
    public record Update(String tariffId, Long version, LocalDate effectiveFrom, String pricingMode, List<Tier> tiers) {}
    public record Preview(String tariffId, BigDecimal consumption, LocalDate calculationDate) {}
    public record Activate(String tariffId, Long version, LocalDate effectiveFrom) {}
    public record Tariff(String id, String commodity, String pricingMode, LocalDate effectiveFrom,
                         LocalDate effectiveTo, String status, long version, List<Tier> tiers,
                         String createdBy, OffsetDateTime createdAt) {}
    public record Calculation(BigDecimal consumption, BigDecimal estimatedCost, String priceStatus,
                              String tariffVersionId, List<Line> lines) {}
    public record Line(BigDecimal from, BigDecimal to, BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount) {}
}
