package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.CampaignReminderConfiguration;
import fit.se.smartdormitorymanagementsystemserver.repository.CampaignReminderConfigurationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomCheckoutRequestRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class CampaignReminderConfigurationTests {
    final CampaignReminderConfigurationRepository repository = mock(CampaignReminderConfigurationRepository.class);
    final CampaignReminderConfigurationService service = new CampaignReminderConfigurationService(
            repository, mock(AuditLogService.class), mock(CurrentUserService.class));

    @Test void missingConfigurationUsesThreeDefaultsWithoutWriting() {
        assertEquals(List.of(14, 30, 45), service.getDaysBefore());
        verify(repository, never()).save(any());
    }

    @Test void savedConfigurationIsSortedAndUsedBySubsequentReads() {
        when(repository.save(any())).thenAnswer(call -> {
            CampaignReminderConfiguration configuration = call.getArgument(0);
            when(repository.findById("DEFAULT")).thenReturn(Optional.of(configuration));
            return configuration;
        });
        assertEquals(List.of(7, 30, 65), service.save(List.of(decimal(65), decimal(7), decimal(30))));
        assertEquals(List.of(7, 30, 65), service.getDaysBefore());
    }

    @Test void rejectsEmptyTooManyDuplicateFractionalAndNonPositiveDays() {
        assertThrows(ApiException.class, () -> service.save(null));
        assertThrows(ApiException.class, () -> service.save(List.of()));
        assertThrows(ApiException.class, () -> service.save(IntStream.rangeClosed(1, 11)
                .mapToObj(CampaignReminderConfigurationTests::decimal).toList()));
        assertThrows(ApiException.class, () -> service.save(List.of(decimal(14), decimal(14))));
        assertThrows(ApiException.class, () -> service.save(List.of(decimal(0))));
        assertThrows(ApiException.class, () -> service.save(List.of(decimal(-1))));
        assertThrows(ApiException.class, () -> service.save(List.of(new BigDecimal("14.5"))));
        assertThrows(ApiException.class, () -> service.save(List.of(new BigDecimal("2147483648"))));
        assertThrows(ApiException.class, () -> service.save(Arrays.asList(decimal(14), null)));
        verify(repository, never()).save(any());
    }

    @Test void allowsOneOrTenDistinctMilestones() {
        assertEquals(List.of(65), CampaignReminderConfigurationService.validate(List.of(decimal(65))));
        assertEquals(10, CampaignReminderConfigurationService.validate(IntStream.rangeClosed(1, 10)
                .mapToObj(CampaignReminderConfigurationTests::decimal).toList()).size());
    }

    @Test void dashboardUsesLargestConfiguredMilestone() {
        CampaignReminderConfigurationService configuration = mock(CampaignReminderConfigurationService.class);
        when(configuration.getDaysBefore()).thenReturn(List.of(7, 30, 65));
        RegistrationCampaignRepository campaigns = mock(RegistrationCampaignRepository.class);
        StayTermAlerts alerts = new StayTermAlerts(campaigns, mock(RegistrationCampaignService.class),
                mock(RoomCheckoutRequestRepository.class), configuration);
        LocalDate today = LocalDate.of(2026, 10, 25);
        alerts.build(today);
        verify(campaigns).findStayTermEndingBetween(today, today.plusDays(65));
    }

    private static BigDecimal decimal(int day) { return BigDecimal.valueOf(day); }
}
