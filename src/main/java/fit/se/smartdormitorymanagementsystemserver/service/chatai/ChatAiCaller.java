package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import java.util.Set;

/**
 * Người đang hỏi, lấy từ JWT của chính request (SecurityContext) — không bao giờ từ nội dung câu
 * hỏi hay từ AI service.
 */
public record ChatAiCaller(String userId, UserRole role, Set<String> authorities) {
    /** Người hỏi từ tài khoản và tập quyền hiệu lực. */
    public static ChatAiCaller of(User user, Set<String> authorities) {
        return new ChatAiCaller(user.getId(), user.getRole(), Set.copyOf(authorities));
    }

    /** Có quyền cho trước không (ADMIN luôn có). */
    public boolean has(String authority) {
        return role == UserRole.ADMIN || authorities.contains(authority);
    }
}
