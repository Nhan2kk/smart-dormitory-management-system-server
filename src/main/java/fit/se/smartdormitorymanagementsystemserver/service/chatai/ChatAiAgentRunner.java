package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiMessageResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import fit.se.smartdormitorymanagementsystemserver.service.AiChatClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Vòng function calling hai pha: AI service đề nghị công cụ, Spring Boot kiểm tra quyền và thực thi
 * trong phiên đăng nhập của người hỏi, rồi gửi kết quả về để AI viết câu trả lời.
 */
@Component
public class ChatAiAgentRunner {
    /** Chặn vòng lặp vô hạn nếu AI service trả sai; AI service tự giới hạn 3 vòng. */
    static final int MAX_ROUNDS = 5;
    static final int MAX_CALLS_PER_ROUND = 6;
    static final int MAX_BLOCKS = 8;

    private final AiChatClient aiChatClient;
    private final ChatAiToolRegistry registry;
    private final ChatAiToolExecutor executor;

    /** Tạo bộ chạy agent dùng client AI, danh sách công cụ và bộ thực thi công cụ. */
    public ChatAiAgentRunner(AiChatClient aiChatClient, ChatAiToolRegistry registry, ChatAiToolExecutor executor) {
        this.aiChatClient = aiChatClient;
        this.registry = registry;
        this.executor = executor;
    }

    /**
     * Hỏi trợ lý AI theo vòng agent: model chọn công cụ, server thực thi trong phạm vi quyền của người hỏi,
     * lặp tới khi có câu trả lời; câu hỏi ngoài phạm vi trả lời từ chối.
     */
    public ChatAiMessageResponse ask(
            ChatAiCaller caller,
            List<ChatAiTool> tools,
            ChatAiConfiguration configuration,
            String question,
            String conversationId,
            boolean useRegulations) {
        String scope = caller.role() == UserRole.STUDENT ? "personal" : "management";
        String refusal = refusalMessage(caller.role(), configuration.getLanguage());
        List<Map<String, Object>> declarations = tools.stream().map(tool -> {
            Map<String, Object> declaration = registry.declaration(tool, caller, configuration);
            declaration.put("authorities", tool.requiredAuthorities().stream().filter(caller::has).sorted().toList());
            return declaration;
        }).toList();

        ChatAiAgentStep step = aiChatClient.startAgent(
                question,
                conversationId,
                caller.userId(),
                caller.role().name(),
                declarations,
                refusal,
                configuration.getTone(),
                configuration.getLanguage(),
                configuration.isAllowOutOfScope(),
                useRegulations);

        List<ChatAiDataBlock> blocks = new ArrayList<>();
        int successfulResults = 0;
        int rounds = 0;
        while (step.needsTools()) {
            if (++rounds > MAX_ROUNDS) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Chat AI xử lý quá nhiều bước tra cứu");
            }
            List<ChatAiToolExecutor.Execution> executions = new ArrayList<>();
            for (ChatAiToolExecutor.Call call : step.toolCalls().stream().limit(MAX_CALLS_PER_ROUND).toList()) {
                ChatAiToolExecutor.Execution execution = executor.execute(call, tools, caller, configuration.getLanguage());
                executions.add(execution);
                if (execution.ok()) {
                    successfulResults++;
                    blocks.addAll(execution.blocks());
                }
            }
            step = aiChatClient.continueAgent(step.turnId(), caller.userId(), executions);
        }

        if (step.isDataIntent()) {
            // Không có kết quả dữ liệu hợp lệ thì không để model tự nêu số liệu.
            boolean dataAnswer = successfulResults > 0 && step.dataAnswer() && step.answer() != null;
            return new ChatAiMessageResponse(
                    step.interactionId(),
                    step.conversationId(),
                    dataAnswer ? step.answer() : refusal,
                    List.of(),
                    false,
                    false,
                    dataAnswer,
                    scope,
                    dataAnswer ? blocks.stream().limit(MAX_BLOCKS).toList() : List.of());
        }
        boolean answered = step.grounded() || step.outOfScopeAnswer();
        return new ChatAiMessageResponse(
                step.interactionId(),
                step.conversationId(),
                answered ? step.answer() : configuration.getFallbackMessage(),
                step.citations(),
                step.grounded(),
                step.outOfScopeAnswer(),
                false,
                scope,
                List.of());
    }

    /** Câu từ chối chuẩn khi không tra cứu được dữ liệu trong phạm vi quyền của người hỏi. */
    public static String refusalMessage(UserRole role, String language) {
        boolean english = "en".equals(language);
        if (role == UserRole.STUDENT) {
            return english
                    ? "I can only look up your own information: your profile, current room and residency, "
                            + "bills and debts, your room's utilities, the requests you have sent and your "
                            + "dormitory registration. The information you asked for is outside this scope or "
                            + "not available. Please contact the dormitory office if you need more help."
                    : "Mình chỉ có thể tra cứu dữ liệu của chính bạn: hồ sơ, phòng và hồ sơ lưu trú hiện tại, "
                            + "hóa đơn và công nợ, điện nước phòng, các yêu cầu bạn đã gửi và đơn đăng ký KTX. "
                            + "Thông tin bạn hỏi nằm ngoài phạm vi này hoặc chưa có dữ liệu. Vui lòng liên hệ "
                            + "ban quản lý KTX nếu cần hỗ trợ thêm.";
        }
        return english
                ? "I could not look up this data. Your account may not have permission to view it, or the "
                        + "question is outside the figures the assistant supports (revenue, receivables, "
                        + "occupancy, vacant rooms, IoT incidents, pending requests and registrations, "
                        + "student information)."
                : "Mình chưa tra cứu được dữ liệu này. Có thể tài khoản của bạn chưa được cấp quyền xem dữ liệu "
                        + "tương ứng, hoặc câu hỏi nằm ngoài các số liệu trợ lý hỗ trợ (doanh thu, công nợ, "
                        + "lấp đầy, phòng trống, sự cố IoT, yêu cầu và đơn đăng ký đang chờ, thông tin sinh viên).";
    }
}
