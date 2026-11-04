package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.models.chat.*;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.*;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class ChatAutoCloseJobTest {
    MongoTemplate mongo=mock(MongoTemplate.class);
    ChatSettingsService settings=mock(ChatSettingsService.class);
    ChatConversationService conversations=mock(ChatConversationService.class);
    ChatRealtimePublisher realtime=mock(ChatRealtimePublisher.class);
    AuditLogService audit=mock(AuditLogService.class);
    ChatAutoCloseJob job=new ChatAutoCloseJob(mongo,settings,conversations,realtime,audit);
    ChatConversation c=new ChatConversation();
    @BeforeEach void setup() {
        c.setId("conversation"); c.setLastStaffMessageAt(Instant.now().minus(Duration.ofHours(49)));
        when(settings.load()).thenReturn(new ChatSettings());
        when(mongo.find(any(Query.class),eq(ChatConversation.class))).thenReturn(List.of(c));
        when(conversations.locked(anyString(),any())).thenAnswer(i -> ((Supplier<?>)i.getArgument(1)).get());
        when(conversations.require(c.getId())).thenReturn(c); when(conversations.closeDocument(anyString(),anyString(),any())).thenReturn(c);
    }
    @Test void closesAfterStaffReplyAnd48HoursWithoutStudentResponse() {
        job.closeInactive(); verify(conversations).closeDocument(c.getId(),"SYSTEM",ChatCloseReason.AUTO_INACTIVE);
    }
    @Test void newStudentMessageBetweenScanAndLockPreventsAutoClose() {
        c.setWaitingSince(Instant.now()); job.closeInactive(); verify(conversations,never()).closeDocument(anyString(),anyString(),any());
    }
    @Test void recentStaffReplyAndAlreadyClosedConversationsAreNotClosedAgain() {
        c.setLastStaffMessageAt(Instant.now()); job.closeInactive();
        c.setStatus(ChatConversationStatus.CLOSED); c.setLastStaffMessageAt(Instant.now().minus(Duration.ofDays(3))); job.closeInactive();
        verify(conversations,never()).closeDocument(anyString(),anyString(),any());
    }
}
