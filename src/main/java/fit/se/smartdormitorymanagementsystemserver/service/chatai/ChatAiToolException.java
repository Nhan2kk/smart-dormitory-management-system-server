package fit.se.smartdormitorymanagementsystemserver.service.chatai;

/** Lỗi tra cứu có thông điệp an toàn để gửi lại cho model (không chứa chi tiết kỹ thuật). */
public class ChatAiToolException extends RuntimeException {
    public ChatAiToolException(String message) {
        super(message);
    }
}
