package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffTier;
import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffVersion;
import fit.se.smartdormitorymanagementsystemserver.dto.utilitytariff.TariffDtos;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class UtilityPricingServiceTests {
    private final UtilityTariffService pricing = new UtilityTariffService(null, null, null, null, null, null);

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

    @Test
    void previewsUnsavedTiersWithoutRepository() {
        UtilityTariffService service = new UtilityTariffService(null, null, null, null, null, null);
        var preview = service.preview(new TariffDtos.Preview(null, new BigDecimal("60"), null,
                "PROGRESSIVE", List.of(
                        new TariffDtos.Tier(BigDecimal.ZERO, new BigDecimal("50"), new BigDecimal("1728")),
                        new TariffDtos.Tier(new BigDecimal("50"), null, new BigDecimal("1786")))));
        assertEquals(new BigDecimal("104260"), preview.estimatedCost());
        assertNull(preview.tariffVersionId());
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
