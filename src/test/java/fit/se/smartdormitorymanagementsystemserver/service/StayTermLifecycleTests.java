package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityDirectory;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

/** Lifecycle regression tests with no database, clock changes, payments or external notifications. */
@ExtendWith(MockitoExtension.class)
class StayTermLifecycleTests {
    @Mock RegistrationRepository registrations;
    @Mock RegistrationCampaignRepository campaigns;
    @Mock CampaignTermReminderRepository reminders;
    @Mock CheckInRecordRepository checkIns;
    @Mock RoomCheckoutRequestRepository checkouts;
    @Mock StudentRepository students;
    @Mock UserRepository users;
    @Mock PermissionService permissions;
    @Mock RegistrationCampaignService campaignService;
    @Mock RoomCheckoutRequestService checkoutService;
    @Mock ResidencyRecordService residency;
    @Mock BusinessNotifier notifier;
    @Mock AuditLogService audit;
    @Mock BedRepository beds;
    @Mock StayTermHandover scheduledHandover;
    @Mock CampaignReminderConfigurationService reminderConfiguration;
    RegistrationService registrationService;
    StayTermScheduler scheduler;
    StayTermHandover handover;
    final LocalDate today = LocalDate.of(2027, 1, 17);

    @BeforeEach
    void setup() {
        registrationService = new RegistrationService(registrations, campaigns, null, null, null, null, beds,
                students, null, residency, null, audit, notifier, null, null, null, null, null, null, null,
                null, scheduledHandover, null, null, "24h");
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        lenient().when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        scheduler = new StayTermScheduler(EntityReferenceFixtures.resolver(), registrations, campaigns, reminders, checkIns, checkouts, students,
                users, permissions, campaignService, checkoutService, scheduledHandover, notifier, audit, tx,
                reminderConfiguration);
        lenient().when(reminderConfiguration.getDaysBefore()).thenReturn(CampaignReminderConfigurationService.DEFAULT_DAYS);
        handover = new StayTermHandover(EntityReferenceFixtures.resolver(), registrations, beds, students, residency, notifier, audit);
    }

    Registration registration(String id, String studentId) {
        RegistrationCampaign campaign = new RegistrationCampaign();
        campaign.setId("campaign-" + id);
        campaign.setName("Kỳ " + id);
        campaign.setStayStartDate(LocalDate.of(2026, 9, 1));
        campaign.setStayEndDate(LocalDate.of(2027, 1, 31));
        Building building = new Building();
        building.setName("A");
        Room room = new Room();
        room.setCode("101");
        Bed bed = new Bed();
        bed.setId("bed");
        bed.setCode("01");
        Registration r = new Registration();
        r.setId(id);
        r.setStudent(EntityReferenceFixtures.reference(Student.class, studentId));
        r.setCampaign(campaign);
        r.setBuilding(building);
        r.setRoom(room);
        r.setBed(bed);
        r.setStatus(RegistrationStatus.APPROVED);
        r.setStayStartDate(campaign.getStayStartDate());
        r.setStayEndDate(campaign.getStayEndDate());
        r.setTotalMonths(BigDecimal.valueOf(5));
        return r;
    }

    @Test void occupiedBedWaitsOnceThenHandsOverWhenVacated() {
        Registration r = registration("new", "new-student");
        r.getBed().setStatus(BedStatus.OCCUPIED);
        r.getBed().setStudent(EntityReferenceFixtures.reference(Student.class, "old-student"));
        assertFalse(handover.handOver(r));
        assertTrue(r.isBedHandoverPending());
        assertFalse(handover.handOver(r));
        verify(notifier, times(1)).staff(anyString(), eq("new"), eq("BED_HANDOVER_PENDING"),
                anyString(), anyString(), any(), any(), anyString());
        verifyNoInteractions(residency);
        r.getBed().setStatus(BedStatus.AVAILABLE);
        r.getBed().setStudent(null);
        assertTrue(handover.handOver(r));
        assertFalse(r.isBedHandoverPending());
        assertEquals(BedStatus.OCCUPIED, r.getBed().getStatus());
        assertEquals("new-student", r.getBed().studentId());
        assertNotNull(r.getBedHandedOverAt());
        assertTrue(handover.handOver(r));
        verify(residency, times(1)).recordNewStay(eq("new-student"), eq("new"), any(), any(), any(), any());
    }

    @Test void sameBedRenewalCompletesPreviousTermWithoutReleasingBed() {
        Registration r = registration("new", "student");
        r.setStayStartDate(LocalDate.of(2027, 2, 1));
        r.setStayEndDate(LocalDate.of(2027, 6, 30));
        r.getBed().setStatus(BedStatus.OCCUPIED);
        r.getBed().setStudent(EntityReferenceFixtures.reference(Student.class, "student"));
        Registration old = registration("old", "student");
        when(registrations.findByBedIdAndStatusIn(eq("bed"), anyList())).thenReturn(List.of(old, r));
        assertTrue(handover.handOver(r));
        assertEquals(RegistrationStatus.COMPLETED, old.getStatus());
        assertEquals(BedStatus.OCCUPIED, r.getBed().getStatus());
        verifyNoInteractions(beds, students);
        verify(residency).recordNewStay(eq("student"), eq("new"), any(), any(), any(), any());
    }

    @Test void renewalAllowsNextTermButRejectsOverlapAndSameCampaign() {
        Registration old = registration("old", "student");
        when(registrations.findByStudent_IdAndStatusIn(eq("student"), anyList())).thenReturn(List.of(old));
        RegistrationCampaign next = registration("next", "student").getCampaign();
        next.setStayStartDate(old.getStayEndDate());
        assertDoesNotThrow(() -> registrationService.requireCanRegister("student", next));
        next.setStayStartDate(old.getStayEndDate().minusDays(1));
        assertThrows(ApiException.class, () -> registrationService.requireCanRegister("student", next));
        assertThrows(ApiException.class, () -> registrationService.requireCanRegister("student", old.getCampaign()));
    }

    @Test void unpaidApplicationBlocksAnotherTerm() {
        Registration old = registration("old", "student");
        old.setStatus(RegistrationStatus.PENDING_PAYMENT);
        when(registrations.findByStudent_IdAndStatusIn(eq("student"), anyList())).thenReturn(List.of(old));
        RegistrationCampaign next = registration("next", "student").getCampaign();
        next.setStayStartDate(old.getStayEndDate().plusDays(1));
        assertThrows(ApiException.class, () -> registrationService.requireCanRegister("student", next));
    }

    @Test void checkInReminderWaitsSevenDaysAndDoesNotRepeat() {
        Registration r = registration("old", "student");
        r.setStayStartDate(today.minusDays(6));
        CheckInRecord record = new CheckInRecord();
        record.setId("check-in");
        record.setStudent(EntityReferenceFixtures.reference(Student.class, "student"));
        record.setRegistration(r);
        when(checkIns.findByStatusAndCheckInTypeAndRemindedAtIsNull(any(), any()))
                .thenAnswer(call -> record.getRemindedAt() == null ? List.of(record) : List.of());
        scheduler.remindPendingCheckIns(today);
        verifyNoInteractions(notifier);
        when(checkIns.findById("check-in")).thenReturn(Optional.of(record));
        scheduler.remindPendingCheckIns(today.plusDays(1));
        scheduler.remindPendingCheckIns(today.plusDays(2));
        assertNotNull(record.getRemindedAt());
        verify(checkIns, times(1)).save(record);
        verify(notifier, times(1)).student(eq("CHECKIN"), eq("check-in"), anyString(), eq("student"),
                anyString(), anyString(), any(), any(), anyString());
    }

    @Test void nextCampaignReminderCatchesUpAndStopsAfterNextCampaignExists() {
        RegistrationCampaign campaign = registration("old", "student").getCampaign();
        when(campaigns.findStayTermEndingBetween(any(), any())).thenReturn(List.of(campaign));
        when(campaigns.findById(campaign.getId())).thenReturn(Optional.of(campaign));
        when(campaignService.findNextCampaign(campaign)).thenReturn(Optional.empty());
        Set<Integer> sent = new HashSet<>();
        when(reminders.existsByCampaign_IdAndKindAndMilestoneLessThanEqual(anyString(), anyString(), anyInt()))
                .thenAnswer(call -> sent.stream().anyMatch(m -> m <= (int) call.getArgument(2)));
        when(reminders.save(any())).thenAnswer(call -> {
            CampaignTermReminder r = call.getArgument(0); sent.add(r.getMilestone()); return r;
        });
        scheduler.remindNextCampaigns(campaign.getStayEndDate().minusDays(32));
        scheduler.remindNextCampaigns(campaign.getStayEndDate().minusDays(31));
        assertEquals(Set.of(45), sent);
        when(campaignService.findNextCampaign(campaign)).thenReturn(Optional.of(new RegistrationCampaign()));
        scheduler.remindNextCampaigns(campaign.getStayEndDate().minusDays(30));
        scheduler.remindNextCampaigns(campaign.getStayEndDate().minusDays(14));
        verify(reminders, times(1)).save(any());
    }

    @Test void nextCampaignReminderUsesUpdatedMilestonesWithoutRestartAndDoesNotRepeat() {
        RegistrationCampaign campaign = registration("custom", "student").getCampaign();
        when(campaigns.findStayTermEndingBetween(any(), any())).thenReturn(List.of(campaign));
        when(campaigns.findById(campaign.getId())).thenReturn(Optional.of(campaign));
        Set<Integer> sent = new HashSet<>();
        when(reminders.existsByCampaign_IdAndKindAndMilestoneLessThanEqual(anyString(), anyString(), anyInt()))
                .thenAnswer(call -> sent.stream().anyMatch(m -> m <= (int) call.getArgument(2)));
        when(reminders.save(any())).thenAnswer(call -> {
            CampaignTermReminder reminder = call.getArgument(0);
            sent.add(reminder.getMilestone());
            return reminder;
        });
        LocalDate scanDate = campaign.getStayEndDate().minusDays(60);
        scheduler.remindNextCampaigns(scanDate);
        verify(reminders, never()).save(any());
        when(reminderConfiguration.getDaysBefore()).thenReturn(List.of(7, 30, 65));
        scheduler.remindNextCampaigns(scanDate);
        scheduler.remindNextCampaigns(scanDate);
        assertEquals(Set.of(65), sent);
        verify(campaigns, times(2)).findStayTermEndingBetween(scanDate, scanDate.plusDays(65));
        scheduler.remindNextCampaigns(campaign.getStayEndDate().minusDays(6));
        assertEquals(Set.of(65, 7), sent);
        scheduler.remindNextCampaigns(campaign.getStayEndDate().minusDays(5));
        verify(reminders, times(2)).save(any());
    }

    @Test void termEndRequestSkipsSameBedRenewalButIncludesDifferentBedRenewal() {
        Registration old = registration("old", "student");
        old.setBedHandedOverAt(OffsetDateTime.now());
        Registration next = registration("next", "student");
        next.setStayStartDate(old.getStayEndDate().plusDays(1));
        when(campaigns.findStayTermEndingBetween(any(), any())).thenReturn(List.of(old.getCampaign()));
        when(registrations.findByCampaign_IdAndStatusIn(anyString(), anyList())).thenReturn(List.of(old));
        when(registrations.findById("old")).thenReturn(Optional.of(old));
        when(registrations.findByBedIdAndStatusIn(eq("bed"), anyList())).thenReturn(List.of(old, next));
        scheduler.createTermEndRequests(today);
        verifyNoInteractions(checkoutService);
        // With the renewal on another bed, the old bed has only the current application.
        when(registrations.findByBedIdAndStatusIn(eq("bed"), anyList())).thenReturn(List.of(old));
        Student student = new Student();
        student.setId("student");
        when(students.findById("student")).thenReturn(Optional.of(student));
        scheduler.createTermEndRequests(today);
        verify(checkoutService).createTermEnd(student, old.getStayEndDate());
        when(checkouts.existsByStudent_IdAndRequestTypeAndExpectedCheckoutDate(anyString(), any(), any()))
                .thenReturn(true);
        scheduler.createTermEndRequests(today);
        verifyNoMoreInteractions(checkoutService);
    }

    @Test void reservedBedsAreNotUtilityMembers() {
        Bed reserved = new Bed();
        reserved.setStatus(BedStatus.RESERVED);
        reserved.setStudent(EntityReferenceFixtures.reference(Student.class, "next-term"));
        Bed occupied = new Bed();
        occupied.setStatus(BedStatus.OCCUPIED);
        occupied.setStudent(EntityReferenceFixtures.reference(Student.class, "current-term"));
        when(beds.findByRoom_IdOrderByCodeAsc("room")).thenReturn(List.of(reserved, occupied));
        RoomUtilityDirectory directory = new RoomUtilityDirectory(beds, users, mock(RoomUtilityAccountRepository.class));
        assertEquals(List.of("current-term"), directory.members("room"));
    }
}
