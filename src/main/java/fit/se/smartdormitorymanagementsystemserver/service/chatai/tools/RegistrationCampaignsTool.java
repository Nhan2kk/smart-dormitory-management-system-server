package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationCampaignService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Công cụ chat AI: tra cứu đợt đăng ký theo trạng thái OPEN/UPCOMING/CLOSED/CANCELLED. */
@Component
public class RegistrationCampaignsTool extends ManagementChatAiTool {
    private static final int LIMIT = 20;
    private static final int QUERY_TIMEOUT_MS = 3000;
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final List<RegistrationStatus> PAID_STATUSES =
            List.of(RegistrationStatus.PAID, RegistrationStatus.APPROVED, RegistrationStatus.COMPLETED);

    private final DatabaseQueryReader reader;
    private final EntityManager entityManager;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public RegistrationCampaignsTool(ChatAiDataShaper shaper, DatabaseQueryReader reader, EntityManager entityManager) {
        super(shaper);
        this.reader = reader;
        this.entityManager = entityManager;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "dot_dang_ky";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Tra cứu đợt đăng ký theo trạng thái OPEN/UPCOMING/CLOSED/CANCELLED; số đã đăng ký (đơn đang giữ "
                + "chỉ tiêu: chờ thanh toán, đã thanh toán, đã duyệt), số đã thanh toán, chỉ tiêu theo tòa. "
                + "Tổng tính trước khi cắt danh sách 20 đợt.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.REGISTRATION_READ);
    }

    /** Nguồn dữ liệu (bật/tắt ở trang cấu hình chat AI) của công cụ. */
    @Override
    public String dataSourceId() {
        return ChatAiDataSources.MANAGEMENT_DATA;
    }

    /** Tham số model được truyền khi gọi công cụ. */
    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(ChatAiToolParameter.oneOf(
                "trang_thai", "Trạng thái đợt", List.of("OPEN", "UPCOMING", "CLOSED", "CANCELLED")));
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatDatabase.questions." + name());
    }

    /** Thực thi công cụ: tra cứu đợt đăng ký theo trạng thái OPEN/UPCOMING/CLOSED/CANCELLED. */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        String status = arguments.text("trang_thai");
        List<RegistrationCampaign> matches = entityManager
                .createQuery("select c from RegistrationCampaign c order by c.createdAt desc", RegistrationCampaign.class)
                .setHint("jakarta.persistence.query.timeout", QUERY_TIMEOUT_MS)
                .getResultList()
                .stream()
                .filter(campaign -> status == null || statusOf(campaign).equals(status))
                .toList();
        List<Map<String, Object>> rows = matches.stream().limit(LIMIT).map(this::row).toList();
        Map<String, Object> data = Map.of("total", matches.size(), "items", rows);
        return ChatAiToolOutput.of(shaper.tree(data), reader.table("campaigns", rows, matches.size()));
    }

    /** Một dòng đợt đăng ký kèm số đơn theo trạng thái và chỉ tiêu. */
    private Map<String, Object> row(RegistrationCampaign campaign) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("code", campaign.getCode());
        row.put("name", campaign.getName());
        row.put("status", statusOf(campaign));
        row.put("registrationStart", text(campaign.getRegistrationStart()));
        row.put("registrationEnd", text(campaign.getRegistrationEnd()));
        row.put("quota", campaign.getTotalQuota());
        // Cùng cách đếm "Đã đăng ký" trên giao diện: chỉ đơn đang giữ chỉ tiêu, không tính đơn đã hủy/hết hạn.
        row.put("registered", countRegistrations(campaign.getId(), RegistrationCampaignService.OCCUPYING_STATUSES));
        row.put("paid", countRegistrations(campaign.getId(), PAID_STATUSES));
        row.put("buildingQuotas", buildingQuotas(campaign.getId()));
        return row;
    }

    /** Số đơn của đợt theo các trạng thái. */
    private long countRegistrations(String campaignId, List<RegistrationStatus> statuses) {
        return entityManager
                .createQuery(
                        "select count(r) from Registration r where r.campaign.id = :id and r.status in :statuses",
                        Long.class)
                .setParameter("id", campaignId)
                .setParameter("statuses", statuses)
                .getSingleResult();
    }

    /** Chỉ tiêu theo tòa của đợt dạng chuỗi. */
    private String buildingQuotas(String campaignId) {
        return entityManager.createQuery(
                        "select q.building.name, q.quota from RegistrationCampaignBuildingQuota q "
                                + "where q.campaign.id = :id",
                        Object[].class)
                .setParameter("id", campaignId)
                .getResultList()
                .stream()
                .map(quota -> quota[0] + ": " + quota[1])
                .collect(Collectors.joining(", "));
    }

    /** Trạng thái hiển thị của đợt (sắp mở, đang mở, đã đóng, đã hủy). */
    private static String statusOf(RegistrationCampaign campaign) {
        return CampaignPhase.of(campaign, OffsetDateTime.now(VIETNAM)).name();
    }

    /** Giá trị dạng chuỗi; null thì rỗng. */
    private static String text(Object value) {
        return value == null ? null : value.toString();
    }
}
