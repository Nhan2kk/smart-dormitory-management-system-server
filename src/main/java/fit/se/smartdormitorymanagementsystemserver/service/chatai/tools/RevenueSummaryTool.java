package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolException;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import fit.se.smartdormitorymanagementsystemserver.service.report.ReportCharge;
import fit.se.smartdormitorymanagementsystemserver.service.report.ReportChargeCollector;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.stereotype.Component;

/** Công cụ chat AI: doanh thu thực thu theo tháng/ngày thanh toán, dùng cùng nguồn sổ thu với báo cáo. */
@Component
public class RevenueSummaryTool extends ManagementChatAiTool {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_YEARS = 2;

    /** Doanh thu một tháng, tách theo nhóm khoản thu của báo cáo. */
    private static final class MonthRevenue {
        private long room;
        private long utilities;
        private long other;

        /** Cộng một khoản thu vào tổng của tháng theo loại và trạng thái. */
        void add(ReportCharge charge) {
            switch (charge.category()) {
                case "room" -> room += charge.amount();
                case "utilities" -> utilities += charge.amount();
                default -> other += charge.amount();
            }
        }

        /** Một dòng doanh thu của tháng. */
        Map<String, Object> toRow(YearMonth month) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month", month.toString());
            row.put("roomRevenue", room);
            row.put("utilityRevenue", utilities);
            row.put("otherRevenue", other);
            row.put("totalAmount", room + utilities + other);
            return row;
        }
    }

    private final DatabaseQueryReader reader;
    private final ReportChargeCollector charges;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public RevenueSummaryTool(ChatAiDataShaper shaper, DatabaseQueryReader reader, ReportChargeCollector charges) {
        super(shaper);
        this.reader = reader;
        this.charges = charges;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "doanh_thu";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Doanh thu thực thu theo tháng/ngày thanh toán, dùng cùng nguồn sổ thu với báo cáo; gồm tiền "
                + "phòng, điện nước và thu khác, không trộn khoản chưa thu. Khoảng ngày tối đa 2 năm; tổng tính "
                + "trên toàn bộ khoản khớp lọc.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.REPORT_REVENUE_READ);
    }

    /** Nguồn dữ liệu (bật/tắt ở trang cấu hình chat AI) của công cụ. */
    @Override
    public String dataSourceId() {
        return ChatAiDataSources.MANAGEMENT_DATA;
    }

    /** Tham số model được truyền khi gọi công cụ. */
    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(
                ChatAiToolParameter.date("tu_ngay", "Ngày bắt đầu, mặc định ngày đầu tháng này"),
                ChatAiToolParameter.date("den_ngay", "Ngày kết thúc, mặc định hôm nay"));
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatDatabase.questions." + name());
    }

    /** Thực thi công cụ: doanh thu thực thu theo tháng/ngày thanh toán, dùng cùng nguồn sổ thu với báo cáo. */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        LocalDate today = LocalDate.now(VIETNAM);
        LocalDate from = arguments.date("tu_ngay") == null ? today.withDayOfMonth(1) : arguments.date("tu_ngay");
        LocalDate to = arguments.date("den_ngay") == null ? today : arguments.date("den_ngay");
        if (to.isBefore(from) || to.isAfter(from.plusYears(MAX_YEARS))) {
            throw new ChatAiToolException("Khoảng ngày không hợp lệ hoặc vượt quá 2 năm");
        }

        Instant start = from.atStartOfDay(VIETNAM).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(VIETNAM).toInstant();
        List<ReportCharge> paid = charges.collect().stream()
                .filter(ReportCharge::paid)
                .filter(charge -> charge.paidAt() != null
                        && !charge.paidAt().isBefore(start)
                        && charge.paidAt().isBefore(end))
                .toList();

        Map<YearMonth, MonthRevenue> months = new TreeMap<>();
        for (ReportCharge charge : paid) {
            YearMonth month = YearMonth.from(charge.paidAt().atZone(VIETNAM));
            months.computeIfAbsent(month, key -> new MonthRevenue()).add(charge);
        }
        List<Map<String, Object>> rows = months.entrySet().stream()
                .map(entry -> entry.getValue().toRow(entry.getKey()))
                .toList();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("from", from.toString());
        data.put("to", to.toString());
        data.put("total", paid.size());
        data.put("totalAmount", paid.stream().mapToLong(ReportCharge::amount).sum());
        data.put("groups", rows);
        return ChatAiToolOutput.of(shaper.tree(data), reader.table("revenue", rows, rows.size()));
    }
}
