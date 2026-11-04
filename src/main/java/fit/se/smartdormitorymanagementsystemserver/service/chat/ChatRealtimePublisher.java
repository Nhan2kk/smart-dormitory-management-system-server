package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.ChatMessageType;
import fit.se.smartdormitorymanagementsystemserver.models.chat.*;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.*;

@Service
@RequiredArgsConstructor
public class ChatRealtimePublisher {
    private static final Logger LOG=LoggerFactory.getLogger(ChatRealtimePublisher.class);
    private final SimpMessagingTemplate messaging;
    private final ChatParticipantResolver participants;
    private final ChatResponseMapper responses;
    public void publish(String event,ChatConversation c,ChatMessage m) {
        RealtimeEvent payload=new RealtimeEvent(event,c.getId(),m==null?null:responses.message(m),responses.conversation(c));
        Runnable send=() -> {
            try {
                for(var staff:participants.staff()) messaging.convertAndSendToUser(staff.getUsername(),"/queue/chat",payload);
                if(m==null || m.getType()!=ChatMessageType.NOTE) participants.student(c.getStudentId()).ifPresent(student ->
                        messaging.convertAndSendToUser(student.getUsername(),"/queue/chat",payload));
            } catch(RuntimeException e) { LOG.warn("Chat realtime delivery failed for conversation {}",c.getId()); }
        };
        afterCommit(send);
    }
    public static void afterCommit(Runnable action) {
        if(TransactionSynchronizationManager.isActualTransactionActive() && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { action.run(); }
            });
        } else action.run();
    }
}
