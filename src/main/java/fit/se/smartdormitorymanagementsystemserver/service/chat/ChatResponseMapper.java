package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.ConversationResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.MessageResponse;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatConversation;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatMessage;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * Chuyển document chat thành DTO kèm ảnh đại diện hiện tại của người tham gia.
 * Ảnh không lưu trong Mongo mà tra từ bảng users lúc trả về (một truy vấn cho cả trang),
 * nên đổi/gỡ ảnh thì mọi cuộc trò chuyện và tin cũ hiện đúng ảnh mới; không có ảnh → client dùng chữ cái đầu.
 */
@Component
public class ChatResponseMapper {
    private final UserRepository users;

    /** Tạo mapper dùng kho người dùng để tra ảnh đại diện. */
    public ChatResponseMapper(UserRepository users) {
        this.users = users;
    }

    public ConversationResponse conversation(ChatConversation c) {
        return conversations(List.of(c)).getFirst();
    }

    public List<ConversationResponse> conversations(List<ChatConversation> list) {
        Map<String, String> avatars = avatars(list.stream()
                .flatMap(c -> Stream.of(c.getStudentId(), c.getAssignedEmployeeId())).collect(Collectors.toSet()));
        return list.stream().map(c -> ConversationResponse.from(c, avatars)).toList();
    }

    public MessageResponse message(ChatMessage m) {
        return messages(List.of(m)).getFirst();
    }

    public List<MessageResponse> messages(List<ChatMessage> list) {
        Map<String, String> avatars = avatars(list.stream().map(ChatMessage::getSenderId).collect(Collectors.toSet()));
        return list.stream().map(m -> MessageResponse.from(m, avatars)).toList();
    }

    /** id người dùng → URL ảnh đại diện (chỉ những người đang có ảnh). */
    Map<String, String> avatars(Collection<String> ids) {
        Set<String> wanted = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        Map<String, String> result = new HashMap<>();
        if (wanted.isEmpty()) return result;
        for (User user : users.findAllById(wanted)) {
            if (user.getAvatarUrl() != null) result.put(user.getId(), user.getAvatarUrl());
        }
        return result;
    }
}
