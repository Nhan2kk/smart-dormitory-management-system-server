package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.enums.PricingPeriod;
import fit.se.smartdormitorymanagementsystemserver.enums.ResidencyRecordType;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.ResidencyRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ResidencyRecordServiceTests {
    private ResidencyRecordRepository records;
    private RegistrationRepository registrations;
    private ResidencyRecordService service;

    @BeforeEach
    void setUp() {
        records = mock(ResidencyRecordRepository.class);
        registrations = mock(RegistrationRepository.class);
        when(records.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(records.findTopByCodeStartingWithOrderByCodeDesc(any())).thenReturn(Optional.empty());
        service = new ResidencyRecordService(records, mock(StudentRepository.class), registrations);
    }

    private Registration registration(PricingPeriod period, OffsetDateTime paidAt) {
        var registration = new Registration();
        registration.setId("reg-1");
        registration.setPricingPeriod(period);
        registration.setPaidAt(paidAt);
        return registration;
    }

    @Test
    void expectedEndIsPaymentDatePlusRegisteredPeriod() {
        var paidAt = OffsetDateTime.parse("2026-10-16T03:00:00Z");
        assertEquals(
                OffsetDateTime.parse("2027-04-16T03:00:00Z"),
                ResidencyRecordService.expectedEndOf(registration(PricingPeriod.SIX_MONTHS, paidAt), null));
        assertEquals(
                OffsetDateTime.parse("2027-10-16T03:00:00Z"),
                ResidencyRecordService.expectedEndOf(registration(PricingPeriod.ONE_YEAR, paidAt), null));
    }

    @Test
    void withoutPaymentDateFallsBackToApprovalThenGivenDate() {
        var registration = registration(PricingPeriod.SIX_MONTHS, null);
        var fallback = OffsetDateTime.parse("2026-09-01T00:00:00Z");
        assertEquals(fallback.plusMonths(6), ResidencyRecordService.expectedEndOf(registration, fallback));
        registration.setProcessedAt(OffsetDateTime.parse("2026-09-05T00:00:00Z"));
        assertEquals(
                OffsetDateTime.parse("2027-03-05T00:00:00Z"),
                ResidencyRecordService.expectedEndOf(registration, fallback));
        assertNull(ResidencyRecordService.expectedEndOf(registration(PricingPeriod.SIX_MONTHS, null), null));
    }

    @Test
    void newStayStoresPeriodAndExpectedEndFromRegistration() {
        var paidAt = OffsetDateTime.parse("2026-10-16T03:00:00Z");
        when(registrations.findById("reg-1")).thenReturn(Optional.of(registration(PricingPeriod.ONE_YEAR, paidAt)));
        var record = service.recordNewStay("s1", "reg-1", null, null, null, null);
        assertEquals(PricingPeriod.ONE_YEAR, record.getPricingPeriod());
        assertEquals(paidAt.plusYears(1), record.getExpectedEndDate());
    }

    @Test
    void transferAndCheckoutKeepTheCurrentStayEnd() {
        var previous = new ResidencyRecord();
        previous.setRecordType(ResidencyRecordType.NEW);
        previous.setPricingPeriod(PricingPeriod.SIX_MONTHS);
        previous.setExpectedEndDate(OffsetDateTime.parse("2027-04-16T03:00:00Z"));
        when(records.findFirstByStudentIdOrderByEffectiveDateDesc("s1")).thenReturn(Optional.of(previous));

        var transfer = service.recordRoomTransfer("s1", "rt-1", null, null, null, null, null, null, null, null);
        assertEquals(previous.getExpectedEndDate(), transfer.getExpectedEndDate());
        assertEquals(PricingPeriod.SIX_MONTHS, transfer.getPricingPeriod());

        var checkout = service.recordCheckout("s1", "co-1", null, null, null, null, "Trả phòng");
        assertEquals(previous.getExpectedEndDate(), checkout.getExpectedEndDate());
    }

    @Test
    void schoolYearFilterRejectsMalformedValues() {
        assertThrows(ApiException.class, () -> service.getRecords(0, 10, null, null, null, "2025-2027"));
        assertThrows(ApiException.class, () -> service.getRecords(0, 10, null, null, null, "2025"));
        assertTrue(ResidencyRecordService.currentSchoolYear().matches("\\d{4}-\\d{4}"));
    }
}
