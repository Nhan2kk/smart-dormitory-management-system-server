package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.dashboard.AdminDashboardResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.JsonNode;

class DormOverviewToolTests {
    private static final ChatAiCaller ADMIN = new ChatAiCaller("a1", UserRole.ADMIN, Set.of());

    private final ChatAiToolCatalogFixture fixture = new ChatAiToolCatalogFixture();
    private final ChatAiToolExecutor executor =
            new ChatAiToolExecutor(fixture.registry, TransactionOperations.withoutTransaction());

    @Test
    void overviewSendsOutstandingTotalBoundToPendingPlusOverdue() {
        when(fixture.dashboardService.getOverview(any())).thenReturn(overview(
                new AdminDashboardResponse.Payments(
                        BigDecimal.valueOf(452_000_000), BigDecimal.valueOf(40_000_000), BigDecimal.ZERO)));

        JsonNode facts = run().path("facts");

        JsonNode outstanding = fact(facts, ChatAiFacts.OUTSTANDING);
        assertThat(outstanding.path("amount").asLong()).isEqualTo(40_000_000);
        assertThat(outstanding.path("text").asText())
                .isEqualTo("Công nợ chưa thu của các khoản phát sinh từ 2026-09-01 đến 2026-09-30: 40.000.000 đ.");
    }

    @Test
    void overviewOutstandingIsZeroOnlyWhenNothingIsPendingOrOverdue() {
        when(fixture.dashboardService.getOverview(any())).thenReturn(overview(
                new AdminDashboardResponse.Payments(BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO)));

        assertThat(fact(run().path("facts"), ChatAiFacts.OUTSTANDING).path("amount").asLong()).isZero();
    }

    private JsonNode run() {
        var execution = executor.execute(
                new ChatAiToolExecutor.Call("c1", "tong_quan_ky_tuc_xa", Map.of()),
                List.of(fixture.registry.find("tong_quan_ky_tuc_xa").orElseThrow()), ADMIN, "vi");
        assertThat(execution.ok()).isTrue();
        return execution.data();
    }

    private static JsonNode fact(JsonNode facts, String kind) {
        return facts.valueStream()
                .filter(fact -> kind.equals(fact.path("kind").asText()))
                .findFirst()
                .orElseThrow();
    }

    private static AdminDashboardResponse overview(AdminDashboardResponse.Payments payments) {
        return new AdminDashboardResponse(
                OffsetDateTime.now(), "2026-09-01", "2026-09-30", "day", null,
                new AdminDashboardResponse.Snapshot(800, 960, 130, 30, BigDecimal.ZERO, 0),
                payments.paid(), BigDecimal.valueOf(398_000_000), false, List.of(), List.of(), List.of(),
                payments, 0, List.of(), AdminDashboardResponse.TermAlerts.empty());
    }
}
