package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffTier;
import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffVersion;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class UtilityPricingServiceTests {
    private final UtilityPricingService pricing = new UtilityPricingService(null);

    @Test
    void calculatesProgressiveMonthlyConsumption() {
        UtilityTariffVersion tariff = new UtilityTariffVersion();
        add(tariff, 0, "0", "50", "1728");
        add(tariff, 1, "50", "100", "1786");
        add(tariff, 2, "100", "200", "2074");
        add(tariff, 3, "200", "300", "2612");
        add(tariff, 4, "300", "400", "2919");
        add(tariff, 5, "400", null, "3015");

        var calculation = pricing.calculate(tariff, new BigDecimal("250"));

        assertEquals(new BigDecimal("513700"), calculation.estimatedCost());
        assertEquals(new BigDecimal("50"), calculation.lines().get(3).quantity());
        assertEquals(BigDecimal.ZERO, calculation.lines().get(4).quantity());
    }

    @Test
    void handlesFlatWaterPriceAndMissingData() {
        UtilityTariffVersion tariff = new UtilityTariffVersion();
        add(tariff, 0, "0", null, "15000");
        assertEquals(new BigDecimal("37500"), pricing.calculate(tariff, new BigDecimal("2.5")).estimatedCost());
        assertNull(pricing.calculate(null, BigDecimal.ONE).estimatedCost());
        assertNull(pricing.calculate(tariff, null).estimatedCost());
    }

    private void add(UtilityTariffVersion tariff, int ordinal, String lower, String upper, String price) {
        UtilityTariffTier tier = new UtilityTariffTier();
        tier.setOrdinal(ordinal);
        tier.setLowerInclusive(new BigDecimal(lower));
        tier.setUpperExclusive(upper == null ? null : new BigDecimal(upper));
        tier.setUnitPrice(new BigDecimal(price));
        tier.setTariff(tariff);
        tariff.getTiers().add(tier);
    }
}
