package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Thực thi lời gọi công cụ mà AI service đề nghị. Không tin tên công cụ hay tham số do model
 * đưa ra: chỉ chạy công cụ có trong danh sách đã khai báo cho lượt này và người hỏi vẫn đủ quyền.
 *
 * <p>Mỗi công cụ chạy trong một transaction riêng, chỉ đọc: kể cả khi một service bên dưới có nhánh
 * cập nhật (hết hạn đơn, tự hoàn tất yêu cầu...), transaction chỉ đọc không cho ghi xuống CSDL nên
 * câu hỏi chat không bao giờ làm thay đổi dữ liệu nghiệp vụ.
 */
@Component
public class ChatAiToolExecutor {
    private static final Logger log = LoggerFactory.getLogger(ChatAiToolExecutor.class);
    static final String NOT_ALLOWED = "Công cụ không khả dụng cho tài khoản này.";
    static final String FAILED = "Không tra cứu được dữ liệu lúc này.";

    private final ChatAiToolRegistry registry;
    private final TransactionOperations readOnlyTransaction;
    private final ChatAiDataShaper shaper;

    /** Tạo bộ thực thi chạy công cụ trong giao dịch chỉ đọc. */
    @Autowired
    public ChatAiToolExecutor(ChatAiToolRegistry registry, PlatformTransactionManager transactionManager, ChatAiDataShaper shaper) {
        this.registry = registry;
        this.readOnlyTransaction = readOnly(transactionManager);
        this.shaper = shaper;
    }

    /** Tạo bộ thực thi với giao dịch chỉ đọc cho trước. */
    ChatAiToolExecutor(ChatAiToolRegistry registry, TransactionOperations readOnlyTransaction) {
        this.registry = registry;
        this.readOnlyTransaction = readOnlyTransaction;
        this.shaper = new ChatAiDataShaper(new ObjectMapper());
    }
    /** Tạo bộ thực thi không kèm bộ dựng dữ liệu. */
    public ChatAiToolExecutor(ChatAiToolRegistry registry, PlatformTransactionManager transactionManager) {
        this(registry, readOnly(transactionManager));
    }

    /** Một lần model yêu cầu gọi công cụ. */
    public record Call(String id, String name, Map<String, Object> arguments) {}

    /** Kết quả gọi công cụ: thành công kèm dữ liệu/khối hiển thị, hoặc lỗi. */
    public record Execution(
            String id, String name, boolean ok, JsonNode data, String error, List<ChatAiDataBlock> blocks) {
        /** Kết quả lỗi của một lần gọi. */
        static Execution failed(Call call, String error) {
            return new Execution(call.id(), call.name(), false, null, error, List.of());
        }
    }

    /** Thực thi một lần gọi (trả lời tiếng Việt). */
    public Execution execute(Call call, Collection<ChatAiTool> declaredTools, ChatAiCaller caller) {
        return execute(call, declaredTools, caller, "vi");
    }

    /**
     * Kiểm tra công cụ đã khai báo và người hỏi được phép, kiểm tra tham số rồi chạy công cụ
     * trong giao dịch chỉ đọc; mọi lỗi trả về dạng kết quả lỗi cho model.
     */
    public Execution execute(Call call, Collection<ChatAiTool> declaredTools, ChatAiCaller caller, String language) {
        ChatAiTool tool = declaredTools.stream()
                .filter(candidate -> candidate.name().equals(call.name()))
                .findFirst()
                .orElse(null);
        if (tool == null || !registry.isPermitted(tool, caller)) {
            log.warn("Chat AI tool rejected: user={} role={} tool={}", caller.userId(), caller.role(), call.name());
            return Execution.failed(call, NOT_ALLOWED);
        }
        try {
            ChatAiToolArguments arguments =
                    ChatAiToolArguments.validate(tool.parameters(), call.arguments(), language);
            ChatAiToolOutput output = shaper.secure(readOnlyTransaction.execute(status -> tool.execute(arguments)));
            log.info("Chat AI tool executed: user={} role={} tool={} args={}",
                    caller.userId(), caller.role(), tool.name(), call.arguments() == null ? Map.of() : call.arguments().keySet());
            return new Execution(call.id(), call.name(), true, output.data(), null, output.blocks());
        } catch (ChatAiToolException exception) {
            return Execution.failed(call, exception.getMessage());
        } catch (ApiException exception) {
            // Thông điệp ApiException là thông điệp nghiệp vụ hiển thị cho người dùng, an toàn để gửi lại.
            log.info("Chat AI tool returned business error: tool={} status={}", tool.name(), exception.getStatus());
            return Execution.failed(call, exception.getMessage());
        } catch (RuntimeException exception) {
            log.warn("Chat AI tool failed: tool={}", tool.name(), exception);
            return Execution.failed(call, FAILED);
        }
    }

    /** Giao dịch chỉ đọc dùng để chạy công cụ. */
    private static TransactionOperations readOnly(PlatformTransactionManager transactionManager) {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setReadOnly(true);
        // Transaction mới: không nhập vào transaction ghi nào bên ngoài (nếu có).
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }
}
