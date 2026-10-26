package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.PricingPeriod;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignScopeType;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/** Ca kiểm thử chấp nhận phần server của kỳ lưu trú cố định (KT02, KT04–KT06, KT12, KT16, KT20). */
class FixedStayTermTests {
    private static LocalDate d(int year, int month, int day) {
        return LocalDate.of(year, month, day);
    }

    private static RegistrationCampaign term(String id, LocalDate start, LocalDate end) {
        RegistrationCampaign campaign = new RegistrationCampaign();
        campaign.setId(id);
        campaign.setCode("DK" + id);
        campaign.setStayStartDate(start);
        campaign.setStayEndDate(end);
        return campaign;
    }

    private static Room room(long price) {
        Room room = new Room();
        room.setId("room-1");
        room.setPrice(BigDecimal.valueOf(price));
        return room;
    }

    private static void assertAmount(long expected, BigDecimal actual) {
        assertEquals(0, BigDecimal.valueOf(expected).compareTo(actual), "expected " + expected + " but was " + actual);
    }

    @Test
    void registrationAmountMatchesSpecTable9() {
        RegistrationCampaign campaign = term("A", d(2026, 9, 1), d(2027, 1, 31));
        Room room = room(500_000);
        var before = RegistrationService.pricePreview(campaign, room, d(2026, 8, 15));
        assertTrue(before.beforeTerm());
        assertEquals(d(2026, 9, 1), before.stayStartDate());
        assertAmount(2_500_000, before.totalAmount());
        assertAmount(5, before.totalMonths());

        var late = RegistrationService.pricePreview(campaign, room, d(2026, 9, 20));
        assertFalse(late.beforeTerm());
        assertEquals(d(2026, 9, 20), late.stayStartDate());
        assertEquals(d(2027, 1, 31), late.stayEndDate());
        assertAmount(2_250_000, late.totalAmount());
        assertEquals("20/09/2026→20/01/2027 = 4 tháng; 20/01/2027→hết 31/01/2027 = 12 ngày lẻ (tính 0,5 tháng)",
                late.explanation());

        assertAmount(2_500_000, RegistrationService.pricePreview(campaign, room, d(2026, 9, 10)).totalAmount());
        assertAmount(750_000, RegistrationService.pricePreview(campaign, room, d(2026, 12, 25)).totalAmount());
    }

    @Test
    void campaignWarningAndStayStatus() {
        assertEquals(1, RegistrationCampaignService.warningsOf(d(2026, 8, 31)).size());
        assertTrue(RegistrationCampaignService.warningsOf(d(2026, 9, 1)).isEmpty());
        RegistrationCampaign campaign = term("A", d(2026, 9, 1), d(2027, 1, 31));
        assertEquals("NOT_STARTED", RegistrationCampaignService.stayStatus(campaign, d(2026, 8, 31)));
        assertEquals("IN_TERM", RegistrationCampaignService.stayStatus(campaign, d(2027, 1, 31)));
        assertEquals("ENDED", RegistrationCampaignService.stayStatus(campaign, d(2027, 2, 1)));
        assertNull(RegistrationCampaignService.stayStatus(new RegistrationCampaign(), d(2027, 2, 1)));
    }

    @Test
    void scopesIntersectByBuilding() {
        Building a = new Building();
        a.setId("A");
        RegistrationCampaign selected = term("X", d(2026, 9, 1), d(2027, 1, 31));
        selected.setScopeType(RegistrationCampaignScopeType.SELECTED_BUILDINGS);
        selected.setSelectedBuildings(List.of(a));
        assertTrue(RegistrationCampaignService.scopesIntersect(Set.of("A"), selected));
        assertFalse(RegistrationCampaignService.scopesIntersect(Set.of("B"), selected));
        assertTrue(RegistrationCampaignService.scopesIntersect(Set.of(), selected));
        assertTrue(RegistrationCampaignService.scopesIntersect(Set.of("B"), term("Y", d(2026, 9, 1), d(2027, 1, 31))));
    }

    @Test
    void nextCampaignReminderMilestones() {
        List<Integer> days = CampaignReminderConfigurationService.DEFAULT_DAYS;
        assertNull(StayTermScheduler.dueMilestone(46, days));
        assertEquals(45, StayTermScheduler.dueMilestone(45, days));
        assertEquals(45, StayTermScheduler.dueMilestone(31, days));
        assertEquals(30, StayTermScheduler.dueMilestone(30, days));
        assertEquals(14, StayTermScheduler.dueMilestone(14, days));
        assertEquals(14, StayTermScheduler.dueMilestone(0, days));
    }

    private static Registration holder(RegistrationCampaign campaign, Bed bed, LocalDate stayEnd) {
        Registration registration = new Registration();
        registration.setId("REG-" + campaign.getId());
        registration.setStudent(EntityReferenceFixtures.reference(Student.class, "old-student"));
        registration.setCampaign(campaign);
        registration.setBed(bed);
        registration.setStatus(RegistrationStatus.APPROVED);
        registration.setStayStartDate(campaign.getStayStartDate());
        registration.setStayEndDate(stayEnd);
        registration.setTotalMonths(BigDecimal.valueOf(5));
        return registration;
    }

    @Test
    void bedOfExpiringResidentIsPreBookableForNextTerm() {
        RegistrationCampaign current = term("A", d(2026, 9, 1), d(2027, 1, 31));
        RegistrationCampaign next = term("B", d(2027, 2, 1), d(2027, 6, 30));
        Bed bed = new Bed();
        bed.setId("bed-1");
        bed.setStatus(BedStatus.OCCUPIED);
        bed.setStudent(EntityReferenceFixtures.reference(Student.class, "old-student"));

        RegistrationRepository repository = Mockito.mock(RegistrationRepository.class);
        TermBedPolicy policy = new TermBedPolicy(repository);
        Registration currentHolder = holder(current, bed, d(2027, 1, 31));
        Mockito.when(repository.findByBedIdAndStatusIn(Mockito.eq("bed-1"), Mockito.anyList()))
                .thenReturn(List.of(currentHolder));
        assertEquals(d(2027, 2, 1), policy.preBookableFrom(bed, next));
        // Đợt cùng kỳ hiện tại thì không đặt trước được.
        assertNull(policy.preBookableFrom(bed, current));

        // Đã có người đặt cho đợt kế tiếp → không đặt trước được nữa.
        Registration booked = holder(next, bed, d(2027, 6, 30));
        booked.setId("REG-next");
        Mockito.when(repository.findByBedIdAndStatusIn(Mockito.eq("bed-1"), Mockito.anyList()))
                .thenReturn(List.of(currentHolder, booked));
        assertNull(policy.preBookableFrom(bed, next));
    }

    @Test
    void legacyRegistrationKeepsOldModel() {
        Registration legacy = new Registration();
        legacy.setPricingPeriod(PricingPeriod.SIX_MONTHS);
        legacy.setStayEndDate(d(2027, 1, 31));
        legacy.setTotalMonths(BigDecimal.valueOf(6));
        assertFalse(legacy.hasStayTerm());
    }
}
