package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.SchedulePreview;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilitySchedule;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityScheduleRepository;
import fit.se.smartdormitorymanagementsystemserver.service.CampaignReminderConfigurationService;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationService;
import fit.se.smartdormitorymanagementsystemserver.service.RoomTransferRequestService;
import fit.se.smartdormitorymanagementsystemserver.service.SupportMaintenanceRequestService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCaller;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiCallerResolver;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityPolicy;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityScheduleService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class CurrentPoliciesToolTests {
    private static final ChatAiCaller STUDENT = new ChatAiCaller("s1", UserRole.STUDENT, Set.of());
    private static final ChatAiCaller ADMIN = new ChatAiCaller("a1", UserRole.ADMIN, Set.of());

    private final ChatAiCallerResolver callers = mock(ChatAiCallerResolver.class);
    private final RoomUtilityScheduleService schedules = mock(RoomUtilityScheduleService.class);
    private final RoomUtilityScheduleRepository versions = mock(RoomUtilityScheduleRepository.class);
    private final RegistrationService registrations = mock(RegistrationService.class);
    private final RoomTransferRequestService transfers = mock(RoomTransferRequestService.class);
    private final SupportMaintenanceRequestService maintenance = mock(SupportMaintenanceRequestService.class);
    private final CampaignReminderConfigurationService reminders = mock(CampaignReminderConfigurationService.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private CurrentPoliciesTool tool;

    @BeforeEach
    void setUp() {
        ChatAiDataShaper shaper = new ChatAiDataShaper(JsonMapper.builder().build());
        DatabaseQueryReader reader = new DatabaseQueryReader(shaper, callers, null, null);
        tool = new CurrentPoliciesTool(
                shaper, reader, schedules, versions, registrations, transfers, maintenance, reminders, entityManager);
        when(callers.current()).thenReturn(STUDENT);
    }

    @Test
    void utilityRulesComeFromTheActiveScheduleAndListUpcomingChanges() {
        when(schedules.activeAt(any())).thenReturn(Optional.empty());
        when(schedules.example(any(), any())).thenReturn(preview("2026-10"), preview("2026-11"));
        RoomUtilitySchedule upcoming = new RoomUtilitySchedule();
        upcoming.setId("v2");
        upcoming.setCloseDay(20);
        upcoming.setCloseHour(14);
        upcoming.setPaymentDays(10);
        upcoming.setDueHour(23);
        upcoming.setDueDayOfMonth(5);
        upcoming.setEffectiveFrom(Instant.parse("2026-12-01T00:00:00Z"));
        when(versions.findByEffectiveFromAfterOrderByEffectiveFromAsc(any())).thenReturn(List.of(upcoming));

        JsonNode data = run("dien_nuoc");

        JsonNode utility = data.path("utility");
        assertThat(utility.path("rule").asText())
                .contains("chốt chỉ số 00:00 ngày 1 hằng tháng", "hạn đóng 23:59, 9 ngày sau ngày chốt");
        assertThat(utility.path("paymentDaysAfterClose").asInt()).isEqualTo(9);
        assertThat(utility.path("lateIssueRule").asText()).contains("9 ngày kể từ ngày phát hành");
        assertThat(utility.path("thisPeriod").path("dueAt").asText()).isEqualTo("06:59 11/10/2026");
        assertThat(utility.path("upcomingChanges").get(0).path("rule").asText()).contains("ngày 20", "ngày 5");
        assertThat(data.has("registration")).isFalse();
        assertThat(data.has("deadlines")).isFalse();
    }

    @Test
    void registrationCountsOpenAndUpcomingCampaignsOnly() {
        OffsetDateTime now = OffsetDateTime.now();
        RegistrationCampaign open = campaign("Đợt 1", now.minusDays(1), now.plusDays(5));
        RegistrationCampaign upcoming = campaign("Đợt 2", now.plusDays(10), now.plusDays(20));
        RegistrationCampaign closed = campaign("Đợt cũ", now.minusDays(30), now.minusDays(2));
        mockCampaigns(List.of(closed, open, upcoming));

        JsonNode registration = run("dang_ky").path("registration");

        assertThat(registration.path("openCount").asInt()).isEqualTo(1);
        assertThat(registration.path("upcomingCount").asInt()).isEqualTo(1);
        assertThat(registration.path("open").get(0).path("name").asText()).isEqualTo("Đợt 1");
        assertThat(registration.has("nextCampaignReminderDaysBefore")).isFalse();
    }

    @Test
    void staffAlsoSeeCampaignReminderConfiguration() {
        when(callers.current()).thenReturn(ADMIN);
        when(reminders.getDaysBefore()).thenReturn(List.of(45, 30, 14));
        mockCampaigns(List.of());

        JsonNode registration = run("dang_ky").path("registration");

        assertThat(registration.path("nextCampaignReminderDaysBefore").toString()).isEqualTo("[45,30,14]");
    }

    @Test
    void deadlinesReflectTheRunningConfiguration() {
        when(registrations.paymentDeadline()).thenReturn(Duration.ofHours(24));
        when(transfers.settlementDeadlineDays()).thenReturn(3L);
        when(maintenance.autoConfirmDays()).thenReturn(7L);

        JsonNode deadlines = run("thanh_toan").path("deadlines");

        assertThat(deadlines.path("registrationPaymentText").asText()).isEqualTo("24 giờ");
        assertThat(deadlines.path("roomTransferSettlementDays").asLong()).isEqualTo(3);
        assertThat(deadlines.path("maintenanceAutoConfirmDays").asLong()).isEqualTo(7);
        assertThat(deadlines.has("utilityMinPaymentDays")).isFalse();
    }

    private JsonNode run(String topic) {
        ChatAiToolArguments arguments = ChatAiToolArguments.validate(tool.parameters(), Map.of("chu_de", topic));
        return tool.execute(arguments).data();
    }

    @SuppressWarnings("unchecked")
    private void mockCampaigns(List<RegistrationCampaign> campaigns) {
        TypedQuery<RegistrationCampaign> query = mock(TypedQuery.class);
        when(entityManager.createQuery(anyString(), eq(RegistrationCampaign.class))).thenReturn(query);
        when(query.setHint(anyString(), anyInt())).thenReturn(query);
        when(query.getResultList()).thenReturn(campaigns);
    }

    private static RegistrationCampaign campaign(String name, OffsetDateTime start, OffsetDateTime end) {
        RegistrationCampaign campaign = new RegistrationCampaign();
        campaign.setCode(name);
        campaign.setName(name);
        campaign.setRegistrationStart(start.truncatedTo(ChronoUnit.MINUTES));
        campaign.setRegistrationEnd(end.truncatedTo(ChronoUnit.MINUTES));
        return campaign;
    }

    /** Mốc mẫu: chốt 00:00 ngày 1, hạn 23:59 ngày 10 (giờ Việt Nam = UTC+7). */
    private static SchedulePreview preview(String month) {
        Instant close = Instant.parse(month + "-01T00:00:00Z").minus(Duration.ofHours(7));
        Instant due = Instant.parse(month + "-10T23:59:00Z");
        return new SchedulePreview(month, close, due.minus(Duration.ofHours(72)), due, due.plus(Duration.ofHours(9)),
                due.plus(Duration.ofDays(4)), due.plus(Duration.ofDays(5)), due.plus(Duration.ofDays(30)), 10);
    }
}
