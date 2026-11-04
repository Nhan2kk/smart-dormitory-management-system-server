package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.enums.ChatMessageType;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.chat.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ChatRealtimePublisherTest {
    SimpMessagingTemplate messaging=mock(SimpMessagingTemplate.class);
    ChatParticipantResolver participants=mock(ChatParticipantResolver.class);
    ChatRealtimePublisher publisher=new ChatRealtimePublisher(messaging,participants,new ChatResponseMapper(mock(fit.se.smartdormitorymanagementsystemserver.repository.UserRepository.class)));
    ChatConversation conversation=new ChatConversation();
    User student=new User(),staff=new User();
    @BeforeEach void setup() {
        conversation.setId("chat"); conversation.setStudentId("student");
        student.setUsername("student"); staff.setUsername("staff");
        when(participants.staff()).thenReturn(List.of(staff)); when(participants.student("student")).thenReturn(Optional.of(student));
    }
    @AfterEach void cleanup() {
        if(TransactionSynchronizationManager.isSynchronizationActive()) TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }
    @Test void noteIsNeverPublishedToStudent() {
        ChatMessage m=new ChatMessage(); m.setType(ChatMessageType.NOTE);
        publisher.publish("MESSAGE_CREATED",conversation,m);
        verify(messaging).convertAndSendToUser(eq("staff"),eq("/queue/chat"),any(Object.class));
        verify(messaging,never()).convertAndSendToUser(eq("student"),anyString(),any(Object.class));
        verify(participants,never()).student(anyString());
    }
    @Test void publicReplyGoesToStudentAndOnlyResolvedStaff() {
        ChatMessage m=new ChatMessage(); m.setType(ChatMessageType.TEXT);
        publisher.publish("MESSAGE_CREATED",conversation,m);
        verify(messaging).convertAndSendToUser(eq("staff"),eq("/queue/chat"),any(Object.class));
        verify(messaging).convertAndSendToUser(eq("student"),eq("/queue/chat"),any(Object.class));
        verifyNoMoreInteractions(messaging);
    }
    @Test void activeJpaTransactionDefersRealtimeUntilCommitAndRechecksRecipients() {
        TransactionSynchronizationManager.initSynchronization(); TransactionSynchronizationManager.setActualTransactionActive(true);
        publisher.publish("CONVERSATION_UPDATED",conversation,null);
        verifyNoInteractions(messaging,participants);
        when(participants.staff()).thenReturn(List.of()); // Staff permission revoked before commit.
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCommit());
        verify(messaging,never()).convertAndSendToUser(eq("staff"),anyString(),any(Object.class));
        verify(messaging).convertAndSendToUser(eq("student"),eq("/queue/chat"),any(Object.class));
    }
    @Test void rollbackNeverPublishes() {
        TransactionSynchronizationManager.initSynchronization(); TransactionSynchronizationManager.setActualTransactionActive(true);
        publisher.publish("CONVERSATION_UPDATED",conversation,null);
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(1));
        verifyNoInteractions(messaging);
    }
}
