package fit.se.smartdormitorymanagementsystemserver.service.chatai;

/** Lỗi tra cứu có thông điệp an toàn để gửi lại cho model (không chứa chi tiết kỹ thuật). */
public class ChatAiToolException extends RuntimeException {
    /** Lỗi công cụ với thông điệp trả cho model. */
    public ChatAiToolException(String message) {
        super(message);
    }
}
