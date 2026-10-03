package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.utilitytariff.TariffDtos;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffVersion;
import fit.se.smartdormitorymanagementsystemserver.repository.UtilityTariffVersionRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class UtilityTariffPublicationTests {
    @Test
    void createPublishesPriceImmediatelyWithoutSavingDraft() {
        UtilityTariffVersionRepository repository = mock(UtilityTariffVersionRepository.class);
        CurrentUserService users = mock(CurrentUserService.class);
        AuditLogService audit = mock(AuditLogService.class);
        EntityManager entityManager = mock(EntityManager.class);
        Query query = mock(Query.class);
        User user = new User();
        user.setUsername("BQL");
        when(users.getCurrentUser()).thenReturn(user);
        when(entityManager.createNativeQuery(any(String.class))).thenReturn(query);
        when(query.setParameter(any(String.class), any())).thenReturn(query);
        when(query.getSingleResult()).thenReturn(1);
        when(repository.findByCommodityOrderByEffectiveFromDesc("ELECTRICITY")).thenReturn(List.of());
        when(repository.saveAndFlush(any(UtilityTariffVersion.class))).thenAnswer(invocation -> invocation.getArgument(0));
        UtilityTariffService service = new UtilityTariffService(repository, new UtilityPricingService(repository),
                users, audit, entityManager);

        TariffDtos.Tariff created = service.create(new TariffDtos.Create("ELECTRICITY", "PROGRESSIVE",
                LocalDate.of(2099, 1, 1), List.of(new TariffDtos.Tier(BigDecimal.ZERO, null, BigDecimal.ONE))));

        assertEquals("SCHEDULED", created.status());
        assertEquals("BQL", created.createdBy());
    }
}
