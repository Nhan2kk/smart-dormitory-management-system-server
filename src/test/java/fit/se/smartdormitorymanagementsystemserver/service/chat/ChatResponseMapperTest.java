package fit.se.smartdormitorymanagementsystemserver.service.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatConversation;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatMessage;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChatResponseMapperTest {
    private final UserRepository users = mock(UserRepository.class);
    private final ChatResponseMapper mapper = new ChatResponseMapper(users);

    @Test
    void attachesCurrentAvatarsAndLeavesMissingOnesNullForInitials() {
        when(users.findAllById(any())).thenReturn(List.of(user("student", "https://cdn/s.png"), user("staff", null)));
        ChatConversation c = new ChatConversation();
        c.setId("c1");
        c.setStudentId("student");
        c.setAssignedEmployeeId("staff");

        var response = mapper.conversation(c);

        assertEquals("https://cdn/s.png", response.studentAvatarUrl());
        assertNull(response.assignedEmployeeAvatarUrl());
    }

    @Test
    void resolvesAllSendersOfAPageInOneQuery() {
        when(users.findAllById(any())).thenReturn(List.of(user("staff", "https://cdn/t.png")));

        var page = mapper.messages(List.of(message("m1", "staff"), message("m2", "student"), message("m3", "staff")));

        assertEquals("https://cdn/t.png", page.get(0).senderAvatarUrl());
        assertNull(page.get(1).senderAvatarUrl());
        assertEquals("https://cdn/t.png", page.get(2).senderAvatarUrl());
        verify(users, times(1)).findAllById(any());
    }

    private static User user(String id, String avatarUrl) {
        User user = new User();
        user.setId(id);
        user.setAvatarUrl(avatarUrl);
        return user;
    }

    private static ChatMessage message(String id, String senderId) {
        ChatMessage m = new ChatMessage();
        m.setId(id);
        m.setSenderId(senderId);
        return m;
    }
}
