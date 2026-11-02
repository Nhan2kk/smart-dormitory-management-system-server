package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/** Bậc giá điện/nước (bảng utility_tariff_tier). */
@Entity
@Table(name = "utility_tariff_tier", uniqueConstraints = @UniqueConstraint(columnNames = {"tariff_id", "ordinal"}))
@Getter @Setter
public class UtilityTariffTier {
    @Id @Column(length = 36) private String id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "tariff_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private UtilityTariffVersion tariff;
    @Column(nullable = false) private int ordinal;
    @Column(name = "lower_inclusive", nullable = false, precision = 16, scale = 4) private BigDecimal lowerInclusive;
    @Column(name = "upper_exclusive", precision = 16, scale = 4) private BigDecimal upperExclusive;
    @Column(name = "unit_price", nullable = false, precision = 16, scale = 4) private BigDecimal unitPrice;
    @PrePersist void initialize() { if (id == null) id = UUID.randomUUID().toString(); }
}
