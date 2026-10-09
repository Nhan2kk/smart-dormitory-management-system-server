package fit.se.smartdormitorymanagementsystemserver.dto.chatai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Chọn một cuộc trò chuyện của người đang đăng nhập (xem tin nhắn / xoá). */
public record ChatAiConversationRequest(@NotBlank @Size(max = 100) String conversationId) {}
