package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;

class LegacyPriceSnapshotTests {
    @Test void legacyPriceUsesFrozenAmountAndThenTheLatestTransferSnapshot() {
        var registrations=mock(RegistrationRepository.class);var checkIns=mock(CheckInRecordRepository.class);var residencies=mock(ResidencyRecordRepository.class);
        var registration=new Registration();registration.setPricingPeriod(PricingPeriod.SIX_MONTHS);registration.setTotalAmount(new BigDecimal("3000000"));
        var checkIn=new CheckInRecord();checkIn.setRegistration(registration);checkIn.setStayStartDate(LocalDate.now().minusMonths(1));
        when(registrations.findByStudent_IdAndStatusIn(eq("student"),anyList())).thenReturn(List.of(registration));
        when(checkIns.findFirstByStudent_IdAndCheckInTypeOrderByCreatedAtDesc("student",CheckInType.REGISTRATION)).thenReturn(Optional.of(checkIn));
        when(residencies.findFirstByStudent_IdOrderByEffectiveDateDesc("student")).thenReturn(Optional.empty());
        var resolver=new StayBasisResolver(registrations,checkIns,residencies);
        assertEquals(0,new BigDecimal("500000").compareTo(resolver.resolve("student").orElseThrow().monthlyPrice()));
        registration.setMonthlyPrice(new BigDecimal("510000.25"));assertEquals(0,new BigDecimal("510000.25").compareTo(resolver.resolve("student").orElseThrow().monthlyPrice()));
        var transferred=new ResidencyRecord();transferred.setRecordType(ResidencyRecordType.ROOM_TRANSFER);transferred.setMonthlyPrice(new BigDecimal("600000.50"));
        when(residencies.findFirstByStudent_IdOrderByEffectiveDateDesc("student")).thenReturn(Optional.of(transferred));
        assertEquals(0,new BigDecimal("600000.50").compareTo(resolver.resolve("student").orElseThrow().monthlyPrice()));
    }
}
