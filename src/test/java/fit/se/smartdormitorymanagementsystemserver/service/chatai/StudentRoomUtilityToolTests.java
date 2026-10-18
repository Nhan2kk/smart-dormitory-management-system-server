package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.Bill;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.Search;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.http.HttpStatus;

class StudentRoomUtilityToolTests {
    private static final ChatAiCaller STUDENT = new ChatAiCaller("s1", UserRole.STUDENT, Set.of("hoa_don.xem"));

    private final ChatAiToolCatalogFixture fixture = new ChatAiToolCatalogFixture();
    private final ChatAiToolExecutor executor = new ChatAiToolExecutor(fixture.registry, TransactionOperations.withoutTransaction());
    private final ChatAiTool tool = fixture.registry.find("xem_dien_nuoc_phong").orElseThrow();

    @BeforeEach
    void setUp() {
        var student = new Student();
        student.setId("s1");
        when(fixture.currentUserService.getCurrentStudent()).thenReturn(student);
        when(fixture.studentUtilitiesService.getMyUtilities(any())).thenThrow(new IllegalStateException("IoT down"));
    }

    @Test
    void onlyBillsOfCurrentRoomAndRequestedMonthAreReturned() {
        when(fixture.residencyRecordService.getCurrentOrThrow("s1")).thenReturn(residency("room-new", "B202"));
        when(fixture.roomUtilityService.search(any())).thenReturn(List.of(
                bill("old", "room-old", "A101", "2026-09-01T00:00:00Z", "2026-09-30T00:00:00Z", 900_000),
                bill("sep", "room-new", "B202", "2026-09-01T00:00:00Z", "2026-09-30T00:00:00Z", 400_000),
                bill("aug", "room-new", "B202", "2026-08-01T00:00:00Z", "2026-08-31T00:00:00Z", 350_000)));

        var execution = executor.execute(
                new ChatAiToolExecutor.Call("c1", "xem_dien_nuoc_phong", Map.of("thang", "2026-09")),
                List.of(tool), STUDENT);

        assertThat(execution.ok()).isTrue();
        String json = execution.data().toString();
        assertThat(json).doesNotContain("A101", "900000");
        assertThat(execution.data().path("billsInMonth")).hasSize(1);
        assertThat(execution.data().path("billsInMonth").get(0).path("amount").asLong()).isEqualTo(400_000);
        assertThat(execution.data().path("latestBill").path("amount").asLong()).isEqualTo(400_000);
        verify(fixture.roomUtilityService).search(new Search("room-new", false));
    }

    @Test
    void studentWithoutCurrentRoomGetsNoUtilityData() {
        when(fixture.residencyRecordService.getCurrentOrThrow("s1"))
                .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "Không có hồ sơ lưu trú"));

        var execution = executor.execute(
                new ChatAiToolExecutor.Call("c1", "xem_dien_nuoc_phong", Map.of()), List.of(tool), STUDENT);

        assertThat(execution.ok()).isTrue();
        assertThat(execution.data().path("currentRoom").isNull()).isTrue();
        assertThat(execution.blocks()).isEmpty();
    }

    private static ResidencyRecordResponse residency(String roomId, String roomCode) {
        return build(ResidencyRecordResponse.class, Map.of("roomId", roomId, "roomCode", roomCode));
    }

    private static Bill bill(String id, String roomId, String roomCode, String from, String to, long amount) {
        return build(Bill.class, Map.of(
                "id", id, "roomId", roomId, "roomCode", roomCode,
                "periodFrom", Instant.parse(from), "periodTo", Instant.parse(to),
                "amount", BigDecimal.valueOf(amount), "status", "PENDING"));
    }

    /** Dựng record nhiều trường: chỉ đặt các trường cần cho kiểm thử, còn lại để mặc định. */
    private static <T extends Record> T build(Class<T> type, Map<String, Object> values) {
        RecordComponent[] components = type.getRecordComponents();
        Object[] arguments = Arrays.stream(components).map(component -> {
            Object value = values.get(component.getName());
            if (value != null) return value;
            Class<?> kind = component.getType();
            if (kind == boolean.class) return false;
            if (kind == int.class) return 0;
            if (kind == long.class) return 0L;
            if (kind == double.class) return 0.0;
            return null;
        }).toArray();
        try {
            Class<?>[] parameterTypes = Arrays.stream(components).map(RecordComponent::getType).toArray(Class[]::new);
            return type.getDeclaredConstructor(parameterTypes).newInstance(arguments);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
