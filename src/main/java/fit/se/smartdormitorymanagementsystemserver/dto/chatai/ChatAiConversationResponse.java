package fit.se.smartdormitorymanagementsystemserver.dto.chatai;

import java.time.Instant;

/**
 * Một cuộc trò chuyện trong lịch sử: {@code id} chính là {@code conversationId} gửi kèm khi hỏi tiếp,
 * tiêu đề là câu hỏi đầu tiên.
 */
public record ChatAiConversationResponse(String id, String title, Instant createdAt, Instant updatedAt, int messageCount) {}
