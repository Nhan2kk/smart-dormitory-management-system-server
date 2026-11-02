package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Column;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Stat;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import fit.se.smartdormitorymanagementsystemserver.dto.dashboard.AdminDashboardRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.dashboard.AdminDashboardResponse;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.AdminDashboardService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiFacts;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolException;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Công cụ chat AI: số liệu tổng quan toàn KTX: doanh thu trong khoảng ngày (so với kỳ trước liền kề), tỉ lệ lấp đầy, số sinh viên đang ở, giường trống, công nợ quá hạn, lấp đầy theo tòa, số yêu cầu đang chờ xử lý và số sự cố IoT đang mở.
 */
@Component
public class DormOverviewTool extends ManagementChatAiTool {
    private static final List<Column> BUILDING_COLUMNS = List.of(
            new Column("building", "text"), new Column("occupied", "number"), new Column("available", "number"),
            new Column("capacity", "number"), new Column("occupancyRate", "percent"));

    private final AdminDashboardService dashboardService;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public DormOverviewTool(ChatAiDataShaper shaper, AdminDashboardService dashboardService) {
        super(shaper);
        this.dashboardService = dashboardService;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "tong_quan_ky_tuc_xa";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Số liệu tổng quan toàn KTX: doanh thu trong khoảng ngày (so với kỳ trước liền kề), "
                + "tỉ lệ lấp đầy, số sinh viên đang ở, giường trống, công nợ quá hạn, lấp đầy theo tòa, "
                + "số yêu cầu đang chờ xử lý và số sự cố IoT đang mở. Trạng thái giường/công nợ/sự cố "
                + "là tại thời điểm hỏi; doanh thu tính theo khoảng ngày.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.DASHBOARD_READ);
    }

    /** Tham số model được truyền khi gọi công cụ. */
    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(
                ChatAiToolParameter.date("tu_ngay", "Ngày bắt đầu tính doanh thu (YYYY-MM-DD); mặc định đầu tháng này."),
                ChatAiToolParameter.date("den_ngay", "Ngày kết thúc (YYYY-MM-DD); mặc định hôm nay."));
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatAssistant.dataQuestions.revenue", "chatAssistant.dataQuestions.occupancy");
    }

    /**
     * Thực thi công cụ: số liệu tổng quan toàn KTX: doanh thu trong khoảng ngày (so với kỳ trước liền kề), tỉ lệ lấp đầy, số sinh viên đang ở, giường trống, công nợ quá hạn, lấp đầy theo tòa, số yêu cầu đang chờ xử lý và số sự cố IoT đang mở.
     */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        LocalDate from = arguments.date("tu_ngay");
        LocalDate to = arguments.date("den_ngay");
        if (from != null && to != null && (from.isAfter(to) || ChronoUnit.DAYS.between(from, to) > 366)) {
            throw new ChatAiToolException("Khoảng ngày không hợp lệ (tối đa 1 năm).");
        }
        AdminDashboardResponse overview = dashboardService.getOverview(new AdminDashboardRequest(
                from == null ? null : from.toString(), to == null ? null : to.toString()));
        AdminDashboardResponse.Snapshot snapshot = overview.snapshot();
        Double occupancyRate = rate(snapshot.residents(), snapshot.capacity());

        ObjectNode data = shaper.object();
        data.put("from", overview.from());
        data.put("to", overview.to());
        data.set("revenue", shaper.tree(overview.revenue()));
        data.set("previousRevenue", shaper.tree(overview.previousRevenue()));
        data.set("snapshot", shaper.tree(snapshot));
        if (occupancyRate != null) data.put("occupancyRatePercent", occupancyRate);
        ArrayNode buildings = shaper.array();
        overview.buildings().forEach(building -> {
            ObjectNode item = shaper.pick(building, List.of("building", "occupied", "available", "capacity"));
            Double buildingRate = rate(building.occupied(), building.capacity());
            if (buildingRate != null) item.put("occupancyRate", buildingRate);
            buildings.add(item);
        });
        data.set("buildings", buildings);
        data.set("pendingTasks", shaper.tree(overview.pendingTasks()));
        data.set("payments", shaper.tree(overview.payments()));
        data.put("openIncidentCount", overview.openIncidentCount());
        data.set("facts", new ChatAiFacts(shaper, arguments.language())
                .add(ChatAiFacts.MONEY, overview.revenue(),
                        "Doanh thu từ " + overview.from() + " đến " + overview.to() + ": %s.",
                        "Revenue from " + overview.from() + " to " + overview.to() + ": %s.")
                .add(ChatAiFacts.MONEY, overview.previousRevenue(),
                        "Doanh thu kỳ trước liền kề: %s.", "Revenue of the previous period: %s.")
                // Tổng công nợ chuẩn gắn với đúng trường: chưa thu = chờ thanh toán + quá hạn của các
                // khoản phát sinh trong khoảng ngày (cùng số liệu bảng điều khiển đang hiển thị).
                .add(ChatAiFacts.OUTSTANDING, outstanding(overview.payments()),
                        "Công nợ chưa thu của các khoản phát sinh từ " + overview.from() + " đến "
                                + overview.to() + ": %s.",
                        "Outstanding receivables for charges created from " + overview.from() + " to "
                                + overview.to() + ": %s.")
                .add(ChatAiFacts.MONEY, snapshot.overdueAmount(),
                        "Công nợ quá hạn hiện tại trên toàn hệ thống: %s.",
                        "Currently overdue receivables across the system: %s.")
                .toJson());
        if (overview.campaign() != null) data.set("openCampaign", shaper.tree(overview.campaign()));

        return ChatAiToolOutput.of(
                data,
                ChatAiDataBlock.stats("chatAssistant.data.titles.overview", SCOPE, List.of(
                        new Stat("revenue", overview.revenue(), "money"),
                        new Stat("previousRevenue", overview.previousRevenue(), "money"),
                        new Stat("occupancyRate", occupancyRate, "percent"),
                        new Stat("residents", snapshot.residents(), "number"),
                        new Stat("vacantBeds", snapshot.vacantBeds(), "number"),
                        new Stat("overdueAmount", snapshot.overdueAmount(), "money"),
                        new Stat("overdueStudents", snapshot.overdueStudents(), "number"),
                        new Stat("openIncidentCount", overview.openIncidentCount(), "number"))),
                shaper.table("chatAssistant.data.titles.buildingOccupancy", SCOPE, BUILDING_COLUMNS,
                        buildings, buildings.size()));
    }

    /** Tiền còn phải thu = chờ thu + quá hạn. */
    private static BigDecimal outstanding(AdminDashboardResponse.Payments payments) {
        if (payments == null) return BigDecimal.ZERO;
        BigDecimal pending = payments.pending() == null ? BigDecimal.ZERO : payments.pending();
        BigDecimal overdue = payments.overdue() == null ? BigDecimal.ZERO : payments.overdue();
        return pending.add(overdue);
    }

    /** Tỷ lệ phần trăm (làm tròn); tổng bằng 0 thì null. */
    private static Double rate(long part, long total) {
        if (total <= 0) return null;
        return Math.round(part * 1000.0 / total) / 10.0;
    }
}
