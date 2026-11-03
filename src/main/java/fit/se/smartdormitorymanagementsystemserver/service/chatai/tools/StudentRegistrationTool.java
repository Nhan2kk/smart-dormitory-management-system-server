package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock.Stat;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentRegistrationCampaignStateResponse;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationCampaignService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.node.ObjectNode;

/**
 * Công cụ chat AI: đơn đăng ký KTX gần nhất của chính sinh viên đang hỏi (phòng/giường đã chọn, số tiền, trạng thái, hạn thanh toán) và tình trạng đợt đăng ký đang mở dành cho sinh viên này.
 */
@Component
public class StudentRegistrationTool extends StudentChatAiTool {
    private final SnapshotLocationResolver locations;

    private static final List<String> REGISTRATION_FIELDS = List.of(
            "campaignCode", "buildingName", "floorName", "roomCode", "bedCode", "pricingPeriod",
            "totalAmount", "status", "paymentDeadline", "paidAt", "processedNote", "createdAt");
    private static final List<String> CAMPAIGN_FIELDS = List.of(
            "code", "name", "registrationStart", "registrationEnd", "description");

    private final CurrentUserService currentUserService;
    private final RegistrationRepository registrationRepository;
    private final RegistrationCampaignService campaignService;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public StudentRegistrationTool(SnapshotLocationResolver locations,
            ChatAiDataShaper shaper,
            CurrentUserService currentUserService,
            RegistrationRepository registrationRepository,
            RegistrationCampaignService campaignService) {
        super(shaper);
        this.locations = locations;
        this.currentUserService = currentUserService;
        this.registrationRepository = registrationRepository;
        this.campaignService = campaignService;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "xem_dang_ky_ktx";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Đơn đăng ký KTX gần nhất của chính sinh viên đang hỏi (phòng/giường đã chọn, số tiền, "
                + "trạng thái, hạn thanh toán) và tình trạng đợt đăng ký đang mở dành cho sinh viên này.";
    }

    /** Người hỏi cần ít nhất một trong các quyền này (ADMIN luôn đủ quyền). */
    @Override
    public Set<String> requiredAuthorities() {
        return Set.of(PermissionCodes.REGISTRATION_READ);
    }

    /** Khóa câu hỏi gợi ý hiển thị ở màn chat khi người dùng có công cụ này. */
    @Override
    public List<String> suggestionKeys() {
        return List.of("chatAssistant.dataQuestions.myRegistration");
    }

    /**
     * Thực thi công cụ: đơn đăng ký KTX gần nhất của chính sinh viên đang hỏi (phòng/giường đã chọn, số tiền, trạng thái, hạn thanh toán) và tình trạng đợt đăng ký đang mở dành cho sinh viên này.
     */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        ObjectNode data = shaper.object();
        RegistrationResponse registration = latestRegistration();
        if (registration == null) {
            data.putNull("registration");
        } else {
            ObjectNode item = shaper.pick(registration, REGISTRATION_FIELDS);
            // Chỉ đọc: không tự chuyển đơn sang hết hạn (việc đó do lịch quét của hệ thống làm);
            // báo cho model biết hạn thanh toán đã qua để không khẳng định đơn còn hiệu lực.
            if ("pending_payment".equalsIgnoreCase(registration.status())
                    && registration.paymentDeadline() != null
                    && registration.paymentDeadline().isBefore(OffsetDateTime.now())) {
                item.put("paymentDeadlinePassed", true);
            }
            data.set("registration", item);
        }

        StudentRegistrationCampaignStateResponse state = campaignService.current();
        ObjectNode campaign = shaper.object();
        campaign.put("state", state.state());
        if (state.message() != null) campaign.put("message", state.message());
        if (state.campaign() != null) campaign.set("campaign", shaper.pick(state.campaign(), CAMPAIGN_FIELDS));
        data.set("campaign", campaign);

        List<ChatAiDataBlock> blocks = new ArrayList<>();
        if (registration != null) {
            blocks.add(ChatAiDataBlock.stats("chatAssistant.data.titles.registration", SCOPE, List.of(
                    new Stat("status", registration.status(), "status"),
                    new Stat("roomCode", registration.roomCode(), "text"),
                    new Stat("bedCode", registration.bedCode(), "text"),
                    new Stat("totalAmount", registration.totalAmount(), "money"),
                    new Stat("paymentDeadline", registration.paymentDeadline(), "datetime"))));
        }
        return new ChatAiToolOutput(data, blocks);
    }

    /**
     * Đơn mới nhất của sinh viên đang hỏi, đọc thẳng từ repository. Không dùng
     * {@code RegistrationService.getMine()} vì hàm đó khóa dòng và có thể cho đơn hết hạn, trả giường,
     * hủy lượt thanh toán và gửi thông báo.
     */
    private RegistrationResponse latestRegistration() {
        String studentId = currentUserService.getCurrentStudent().getId();
        return registrationRepository.findFirstByStudent_IdOrderByCreatedAtDesc(studentId)
                .map(value -> RegistrationResponse.from(locations, value))
                .orElse(null);
    }
}
