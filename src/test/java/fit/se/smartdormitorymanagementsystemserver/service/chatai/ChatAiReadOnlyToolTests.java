package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentRegistrationCampaignStateResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.enums.PricingPeriod;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionOperations;

class ChatAiReadOnlyToolTests {
    private static final ChatAiCaller STUDENT =
            new ChatAiCaller("s1", UserRole.STUDENT, Set.of("hoa_don.xem", "dang_ky.xem"));
    private static final ChatAiCaller ADMIN = new ChatAiCaller("a1", UserRole.ADMIN, Set.of());

    private final ChatAiToolCatalogFixture fixture = new ChatAiToolCatalogFixture();
    private final ChatAiToolExecutor executor =
            new ChatAiToolExecutor(fixture.registry, TransactionOperations.withoutTransaction());

    @Test
    void everyToolRunsInsideANewReadOnlyTransaction() {
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(fixture.studentDebtService.summary()).thenReturn(summary(0));
        var transactional = new ChatAiToolExecutor(fixture.registry, manager);

        var execution = transactional.execute(
                new ChatAiToolExecutor.Call("c1", "xem_cong_no", Map.of()),
                List.of(fixture.registry.find("xem_cong_no").orElseThrow()), STUDENT);

        assertThat(execution.ok()).isTrue();
        ArgumentCaptor<TransactionDefinition> definition = ArgumentCaptor.forClass(TransactionDefinition.class);
        verify(manager).getTransaction(definition.capture());
        assertThat(definition.getValue().isReadOnly()).isTrue();
        assertThat(definition.getValue().getPropagationBehavior())
                .isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Test
    void registrationToolReadsRepositoryAndOnlyFlagsAnOverdueDeadline() {
        var student = new Student();
        student.setId("s1");
        when(fixture.currentUserService.getCurrentStudent()).thenReturn(student);
        Registration registration = registration(OffsetDateTime.now().minusDays(1));
        when(fixture.registrationRepository.findFirstByStudent_IdOrderByCreatedAtDesc("s1"))
                .thenReturn(java.util.Optional.of(registration));
        var campaignService = fixture.campaignService;
        when(campaignService.current()).thenReturn(
                new StudentRegistrationCampaignStateResponse("closed", null, null, List.of(), null, null, null));

        var execution = executor.execute(
                new ChatAiToolExecutor.Call("c1", "xem_dang_ky_ktx", Map.of()),
                List.of(fixture.registry.find("xem_dang_ky_ktx").orElseThrow()), STUDENT);

        assertThat(execution.ok()).isTrue();
        assertThat(execution.data().path("registration").path("status").asText()).isEqualTo("pending_payment");
        assertThat(execution.data().path("registration").path("paymentDeadlinePassed").asBoolean()).isTrue();
        // Không ai đổi trạng thái đơn: tool chỉ đọc, việc cho hết hạn thuộc lịch quét của hệ thống.
        assertThat(registration.getStatus()).isEqualTo(RegistrationStatus.PENDING_PAYMENT);
    }

    @Test
    @SuppressWarnings("unchecked")
    void pendingRequestsAreQueriedFromRepositoriesWithoutServiceSideEffects() {
        var request = new RoomTransferRequest();
        request.setStudentName("Nguyễn A");
        request.setStudentCode("21000001");
        request.setSubmittedAt(OffsetDateTime.now());
        when(fixture.transferRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(request), Pageable.ofSize(10), 37));
        when(fixture.callerResolver.current()).thenReturn(ADMIN);

        var execution = executor.execute(
                new ChatAiToolExecutor.Call("c1", "yeu_cau_dang_cho", Map.of("loai", "chuyen_phong")),
                List.of(fixture.registry.find("yeu_cau_dang_cho").orElseThrow()), ADMIN);

        assertThat(execution.ok()).isTrue();
        assertThat(execution.data().path("pendingCounts").path("chuyen_phong").asLong()).isEqualTo(37);
        assertThat(execution.data().path("items").get(0).path("studentCode").asText()).isEqualTo("21000001");
    }

    @Test
    void vacantRoomTotalsCoverEveryRoomWhileListIsLimited() {
        List<Object[]> rows = new ArrayList<>();
        IntStream.range(0, 2_500).forEach(index -> rows.add(new Object[] {
            "R" + index, index % 2 == 0 ? "A1" : "B2", "Tầng 1", Gender.MALE, "4 người", BigDecimal.TEN, 2L
        }));
        when(fixture.bedRepository.countBedsByRoomWithStatus(BedStatus.AVAILABLE)).thenReturn(rows);

        var execution = executor.execute(
                new ChatAiToolExecutor.Call("c1", "tim_phong_trong", Map.of()),
                List.of(fixture.registry.find("tim_phong_trong").orElseThrow()), ADMIN);

        assertThat(execution.data().path("roomsWithVacancy").asLong()).isEqualTo(2_500);
        assertThat(execution.data().path("vacantBeds").asLong()).isEqualTo(5_000);
        assertThat(execution.data().path("rooms")).hasSize(20);
        assertThat(execution.blocks().getFirst().totalRows()).isEqualTo(2_500);

        var filtered = executor.execute(
                new ChatAiToolExecutor.Call("c2", "tim_phong_trong", Map.of("toa", "a1", "gioi_tinh", "male")),
                List.of(fixture.registry.find("tim_phong_trong").orElseThrow()), ADMIN);
        assertThat(filtered.data().path("roomsWithVacancy").asLong()).isEqualTo(1_250);
    }

    @Test
    void debtToolSendsStructuredOutstandingFact() {
        when(fixture.studentDebtService.summary()).thenReturn(summary(1_200_000));

        var execution = executor.execute(
                new ChatAiToolExecutor.Call("c1", "xem_cong_no", Map.of()),
                List.of(fixture.registry.find("xem_cong_no").orElseThrow()), STUDENT, "vi");

        var fact = execution.data().path("facts").get(0);
        assertThat(fact.path("kind").asText()).isEqualTo(ChatAiFacts.OUTSTANDING);
        assertThat(fact.path("amount").asLong()).isEqualTo(1_200_000);
        assertThat(fact.path("text").asText()).isEqualTo("Tổng số tiền bạn còn phải trả: 1.200.000 đ.");
    }

    private static StudentDebtSummaryResponse summary(long outstanding) {
        return new StudentDebtSummaryResponse(outstanding, 1, 0, 0, 0, 0, 0, 0, 0);
    }

    private static Registration registration(OffsetDateTime deadline) {
        var building = new Building();
        building.setName("A1");
        var floor = new Floor();
        floor.setName("Tầng 1");
        var room = new Room();
        room.setCode("A101");
        var bed = new Bed();
        bed.setCode("G1");
        var registration = new Registration();
        registration.setStudent(EntityReferenceFixtures.reference(Student.class, "s1"));
        registration.setBuilding(building);
        registration.setFloor(floor);
        registration.setRoom(room);
        registration.setBed(bed);
        registration.setPricingPeriod(PricingPeriod.SIX_MONTHS);
        registration.setTotalAmount(BigDecimal.valueOf(3_000_000));
        registration.setStatus(RegistrationStatus.PENDING_PAYMENT);
        registration.setPaymentDeadline(deadline);
        return registration;
    }
}
