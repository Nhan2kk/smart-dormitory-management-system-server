package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.StudentDebtSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

class ChatAiToolExecutorTests {
    private static final ChatAiCaller STUDENT =
            new ChatAiCaller("s1", UserRole.STUDENT, Set.of("hoa_don.xem", "sinh_vien.xem", "bao_tri.xem"));

    private final ChatAiToolCatalogFixture fixture = new ChatAiToolCatalogFixture();
    private final ChatAiToolExecutor executor = new ChatAiToolExecutor(fixture.registry, TransactionOperations.withoutTransaction());

    @Test
    void rejectsToolThatWasNotDeclaredForThisTurn() {
        var declared = List.of(fixture.registry.find("xem_cong_no").orElseThrow());

        var execution = executor.execute(
                new ChatAiToolExecutor.Call("c1", "tong_quan_ky_tuc_xa", Map.of()), declared, STUDENT);

        assertThat(execution.ok()).isFalse();
        assertThat(execution.error()).isEqualTo(ChatAiToolExecutor.NOT_ALLOWED);
    }

    @Test
    void rechecksPermissionEvenForDeclaredTool() {
        var declared = List.of(fixture.registry.find("tong_quan_ky_tuc_xa").orElseThrow());

        var execution = executor.execute(
                new ChatAiToolExecutor.Call("c1", "tong_quan_ky_tuc_xa", Map.of()), declared,
                new ChatAiCaller("s1", UserRole.STUDENT, Set.of("bang_dieu_khien.xem")));

        assertThat(execution.ok()).isFalse();
    }

    @Test
    void studentToolIgnoresInjectedStudentIdAndUsesCurrentSession() {
        when(fixture.studentDebtService.search(any()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0, true, true));
        when(fixture.studentDebtService.summary())
                .thenReturn(new StudentDebtSummaryResponse(0, 0, 0, 0, 0, 0, 0, 0, 0));
        var tool = fixture.registry.find("xem_hoa_don").orElseThrow();

        var execution = executor.execute(
                new ChatAiToolExecutor.Call("c1", "xem_hoa_don",
                        Map.of("nhom", "overdue", "studentId", "other-student", "userId", "u2")),
                List.of(tool), STUDENT);

        assertThat(execution.ok()).isTrue();
        ArgumentCaptor<StudentDebtSearchRequest> request = ArgumentCaptor.forClass(StudentDebtSearchRequest.class);
        verify(fixture.studentDebtService).search(request.capture());
        assertThat(request.getValue()).isEqualTo(new StudentDebtSearchRequest(0, 20, "overdue", null));
        assertThat(execution.data().toString()).doesNotContain("other-student");
    }

    @Test
    void invalidArgumentNeverReachesService() {
        var tool = fixture.registry.find("xem_hoa_don").orElseThrow();

        var execution = executor.execute(
                new ChatAiToolExecutor.Call("c1", "xem_hoa_don", Map.of("nhom", "everything; drop")),
                List.of(tool), STUDENT);

        assertThat(execution.ok()).isFalse();
        verify(fixture.studentDebtService, never()).search(any());
    }

    @Test
    void businessErrorMessageIsReturnedToModel() {
        when(fixture.studentDebtService.summary())
                .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ sinh viên"));
        var tool = fixture.registry.find("xem_cong_no").orElseThrow();

        var execution = executor.execute(new ChatAiToolExecutor.Call("c1", "xem_cong_no", null), List.of(tool), STUDENT);

        assertThat(execution.ok()).isFalse();
        assertThat(execution.error()).isEqualTo("Không tìm thấy hồ sơ sinh viên");
    }

    @Test
    void unexpectedErrorIsHidden() {
        when(fixture.studentDebtService.summary()).thenThrow(new IllegalStateException("SQL state 42P01 at db"));
        var tool = fixture.registry.find("xem_cong_no").orElseThrow();

        var execution = executor.execute(new ChatAiToolExecutor.Call("c1", "xem_cong_no", Map.of()), List.of(tool), STUDENT);

        assertThat(execution.error()).isEqualTo(ChatAiToolExecutor.FAILED);
    }

    @Test
    void debtSummaryProducesDataAndDisplayBlock() {
        when(fixture.studentDebtService.summary())
                .thenReturn(new StudentDebtSummaryResponse(1_200_000, 2, 500_000, 1, 0, 0, 3_000_000, 4, 3_000_000));
        var tool = fixture.registry.find("xem_cong_no").orElseThrow();

        var execution = executor.execute(new ChatAiToolExecutor.Call("c1", "xem_cong_no", Map.of()), List.of(tool), STUDENT);

        assertThat(execution.data().path("outstandingAmount").asLong()).isEqualTo(1_200_000);
        assertThat(execution.blocks()).singleElement()
                .satisfies(block -> assertThat(block.stats().getFirst().value()).isEqualTo(1_200_000L));
    }

    @Test
    void profileToolNeverExposesSensitiveFields() {
        var user = new User();
        user.setUsername("sv01");
        when(fixture.currentUserService.requireCurrentUser()).thenReturn(user);
        var entity = new Student();
        entity.setId("id");
        entity.setStudentCode("21000001");
        entity.setFullName("Nguyễn A");
        entity.setCccd("079200000001");
        entity.setPhone("0901234567");
        entity.setEmail("a@x.vn");
        entity.setAccountNumber("123456789");
        when(fixture.studentService.getCurrentStudent("sv01")).thenReturn(StudentResponse.from(entity));
        var tool = fixture.registry.find("xem_ho_so_ca_nhan").orElseThrow();

        var execution = executor.execute(
                new ChatAiToolExecutor.Call("c1", "xem_ho_so_ca_nhan", Map.of()), List.of(tool), STUDENT);

        String json = execution.data().toString();
        assertThat(json).contains("21000001").doesNotContain("079200000001", "123456789", "0901234567", "a@x.vn");
    }

    @Test
    void requestToolEnforcesPerKindPermission() {
        when(fixture.callerResolver.current()).thenReturn(STUDENT);
        var tool = fixture.registry.find("xem_yeu_cau_cua_toi").orElseThrow();

        var execution = executor.execute(
                new ChatAiToolExecutor.Call("c1", "xem_yeu_cau_cua_toi", Map.of("loai", "roomTransfer")),
                List.of(tool), STUDENT);

        assertThat(execution.ok()).isFalse();
        verifyNoInteractions(fixture.myRequestsService);
    }

    @Test
    void argumentsAreParsedStrictly() {
        var parameters = List.of(
                ChatAiToolParameter.month("thang", "m"),
                ChatAiToolParameter.text("toa", "t", 5, false));

        var arguments = ChatAiToolArguments.validate(parameters, Map.of("thang", "2026-09", "khac", "x"));

        assertThat(arguments.month("thang")).isEqualTo(YearMonth.of(2026, 9));
        assertThatThrownBy(() -> ChatAiToolArguments.validate(parameters, Map.of("thang", "09/2026")))
                .isInstanceOf(ChatAiToolException.class);
        assertThatThrownBy(() -> ChatAiToolArguments.validate(parameters, Map.of("toa", "A1 OR 1=1")))
                .isInstanceOf(ChatAiToolException.class);
    }
}
