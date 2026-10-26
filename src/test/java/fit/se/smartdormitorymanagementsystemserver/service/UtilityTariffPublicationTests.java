package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.utilitytariff.TariffDtos;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityNotification;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffVersion;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityNotificationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UtilityTariffVersionRepository;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityDirectory;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityNotifier;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class UtilityTariffPublicationTests {
    private static final LocalDate THIS_MONTH = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).withDayOfMonth(1);
    private UtilityTariffVersionRepository repository;
    private RoomUtilityNotificationRepository outbox;
    private RoomUtilityDirectory directory;
    private UtilityTariffService service;

    @BeforeEach
    void setUp() {
        repository = mock(UtilityTariffVersionRepository.class);
        outbox = mock(RoomUtilityNotificationRepository.class);
        directory = mock(RoomUtilityDirectory.class);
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
        RoomUtilityNotifier notifier = new RoomUtilityNotifier(EntityReferenceFixtures.resolver(), outbox, directory, audit, users);
        service = new UtilityTariffService(repository, new UtilityPricingService(repository),
                users, audit, entityManager, notifier, directory);
    }

    private TariffDtos.Create electricity(LocalDate from) {
        return new TariffDtos.Create("ELECTRICITY", "PROGRESSIVE", from,
                List.of(new TariffDtos.Tier(BigDecimal.ZERO, null, new BigDecimal("1984"))));
    }

    private UtilityTariffVersion published(LocalDate from) {
        UtilityTariffVersion current = new UtilityTariffVersion();
        current.setCommodity("ELECTRICITY");
        current.setPricingMode("PROGRESSIVE");
        current.setEffectiveFrom(from);
        current.setStatus("ACTIVE");
        return current;
    }

    @Test
    void createPublishesPriceImmediatelyWithoutSavingDraft() {
        TariffDtos.Tariff created = service.create(electricity(LocalDate.of(2099, 1, 1)));

        assertEquals("SCHEDULED", created.status());
        assertEquals("BQL", created.createdBy());
    }

    @Test
    void priceMustStartOnTheFirstDayOfAMonth() {
        var error = assertThrows(ApiException.class, () -> service.create(electricity(LocalDate.of(2099, 1, 15))));
        assertEquals("Giá mới chỉ áp dụng từ ngày 01 của tháng", error.getMessage());
    }

    @Test
    void whilePriceIsInUseNewPriceStartsNextMonth() {
        when(repository.findByCommodityOrderByEffectiveFromDesc("ELECTRICITY"))
                .thenReturn(List.of(published(THIS_MONTH.minusMonths(2))));

        var error = assertThrows(ApiException.class, () -> service.create(electricity(THIS_MONTH)));
        assertTrue(error.getMessage().contains("tháng sau"));

        var created = service.create(electricity(THIS_MONTH.plusMonths(1)));
        assertEquals("SCHEDULED", created.status());
    }

    @Test
    void firstEverPriceMayStartThisMonth() {
        assertEquals("ACTIVE", service.create(electricity(THIS_MONTH)).status());
    }

    @Test
    void newPriceIsAnnouncedToEveryResident() {
        when(directory.residentIds()).thenReturn(List.of("s1", "s2"));

        service.create(electricity(LocalDate.of(2099, 1, 1)));

        var saved = ArgumentCaptor.forClass(RoomUtilityNotification.class);
        verify(outbox).save(saved.capture());
        assertEquals("s1,s2", saved.getValue().getRecipientIds());
        assertEquals("Thay đổi giá điện", saved.getValue().getTitle());
        assertTrue(saved.getValue().getContent().contains("01/01/2099"));
        assertTrue(saved.getValue().getContent().contains("1.984 ₫/kWh"));
    }

    @Test
    void noResidentsMeansNoAnnouncement() {
        when(directory.residentIds()).thenReturn(List.of());
        service.create(electricity(LocalDate.of(2099, 1, 1)));
        verify(outbox, never()).existsById(anyString());
    }
}
