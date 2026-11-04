package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.chat.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.RedisReadRateLimiter;
import fit.se.smartdormitorymanagementsystemserver.service.NotifyService;
import java.time.Instant;
import java.util.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.http.HttpStatus;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ChatMessageServiceTest {
    MongoTemplate mongo=mock(MongoTemplate.class);
    ChatMessageRepository messages=mock(ChatMessageRepository.class);
    AttachmentRepository attachments=mock(AttachmentRepository.class);
    ChatConversationService conversations=mock(ChatConversationService.class);
    ChatAccessPolicy access=mock(ChatAccessPolicy.class);
    ChatSettingsService settings=mock(ChatSettingsService.class);
    ChatWorkingHoursPolicy hours=mock(ChatWorkingHoursPolicy.class);
    ChatRealtimePublisher realtime=mock(ChatRealtimePublisher.class);
    ChatParticipantResolver participants=mock(ChatParticipantResolver.class);
    ChatPresenceTracker presence=mock(ChatPresenceTracker.class);
    NotifyService notifies=mock(NotifyService.class);
    RedisReadRateLimiter limiter=mock(RedisReadRateLimiter.class);
    ChatMessageService service=new ChatMessageService(mongo,messages,attachments,conversations,access,settings,hours,realtime,participants,presence,notifies,limiter,new ChatResponseMapper(mock(fit.se.smartdormitorymanagementsystemserver.repository.UserRepository.class)));
    User actor=new User(); ChatConversation conversation=new ChatConversation();
    String uuid=UUID.randomUUID().toString();
    @BeforeEach void setup() {
        actor.setId("student"); actor.setRole(UserRole.STUDENT); actor.setFullName("Student");
        conversation.setId("conversation"); conversation.setStudentId(actor.getId());
        when(access.student()).thenReturn(actor); when(access.reply()).thenReturn(actor); when(access.view()).thenReturn(actor);
        when(conversations.mineDocument()).thenReturn(conversation); when(conversations.require("conversation")).thenReturn(conversation);
        when(conversations.openDocument(any())).thenReturn(conversation);
        when(conversations.update(anyString(),any())).thenReturn(conversation);
        when(conversations.locked(anyString(),any())).thenAnswer(i -> ((Supplier<?>)i.getArgument(1)).get());
        when(messages.insert(any(ChatMessage.class))).thenAnswer(i -> i.getArgument(0));
        when(settings.load()).thenReturn(new ChatSettings());
        when(participants.student(anyString())).thenReturn(Optional.empty());
    }
    SendRequest send(String content,List<String> ids) { return new SendRequest("conversation",uuid,content,ids,false); }
    @Test void studentHistoryExcludesNotesInDatabaseQueryBeforePagination() {
        when(mongo.find(any(Query.class),eq(ChatMessage.class))).thenReturn(List.of());
        service.search(new MessageSearch("someone-elses-conversation",null,null,30),true);
        ArgumentCaptor<Query> query=ArgumentCaptor.forClass(Query.class);
        verify(mongo).find(query.capture(),eq(ChatMessage.class));
        assertEquals("conversation",query.getValue().getQueryObject().getString("conversationId"));
        assertEquals(ChatMessageType.NOTE,((org.bson.Document)query.getValue().getQueryObject().get("type")).get("$ne"));
    }
    @Test void cursorUsesIdTieBreakerForMessagesWithEqualTimestamps() {
        when(mongo.find(any(Query.class),eq(ChatMessage.class))).thenReturn(List.of());
        service.search(new MessageSearch(null,Instant.parse("2026-11-04T00:00:00Z"),"id",30),true);
        ArgumentCaptor<Query> query=ArgumentCaptor.forClass(Query.class); verify(mongo).find(query.capture(),eq(ChatMessage.class));
        assertTrue(query.getValue().getQueryObject().containsKey("$or"));
        assertEquals(31,query.getValue().getLimit());
    }
    @Test void retryReturnsSameMessageWithoutRateLimitCountersOrRealtime() {
        ChatMessage stored=new ChatMessage(); stored.setSenderId(actor.getId()); stored.setClientMessageId(uuid);
        when(messages.findByConversationIdAndClientMessageId("conversation",uuid)).thenReturn(Optional.of(stored));
        assertEquals(uuid,service.send(send("text",List.of()),true,false).clientMessageId());
        verifyNoInteractions(limiter,realtime); verify(messages,never()).insert(any(ChatMessage.class));
        verify(conversations,never()).update(anyString(),any());
    }
    @Test void idempotencyKeyCannotExposeAnotherSendersMessage() {
        ChatMessage stored=new ChatMessage(); stored.setSenderId("staff"); stored.setType(ChatMessageType.NOTE);
        when(messages.findByConversationIdAndClientMessageId(anyString(),anyString())).thenReturn(Optional.of(stored));
        assertThrows(ApiException.class,() -> service.send(send("text",List.of()),true,false));
    }
    @Test void simultaneousDuplicateInsertReturnsStoredRecordOnlyOnce() {
        ChatMessage stored=new ChatMessage(); stored.setSenderId(actor.getId()); stored.setClientMessageId(uuid);
        when(messages.findByConversationIdAndClientMessageId("conversation",uuid)).thenReturn(Optional.empty(),Optional.of(stored));
        when(messages.insert(any(ChatMessage.class))).thenThrow(new DuplicateKeyException("duplicate"));
        assertEquals(uuid,service.send(send("text",List.of()),true,false).clientMessageId());
        verify(conversations,never()).update(anyString(),any()); verifyNoInteractions(realtime);
    }
    @Test void emptyOversizedInvalidUuidAndTooManyFilesAreRejected() {
        assertThrows(ApiException.class,() -> service.send(send("   ",List.of()),true,false));
        assertThrows(ApiException.class,() -> service.send(send("x".repeat(2001),List.of()),true,false));
        assertThrows(ApiException.class,() -> service.send(new SendRequest(null,"bad","x",List.of(),false),true,false));
        assertThrows(ApiException.class,() -> service.send(send("x",List.of("1","2","3","4","5","6")),true,false));
        verify(messages,never()).insert(any(ChatMessage.class));
    }
    @Test void attachmentsMustBelongToSenderAndHaveAllowedMimeAndSize() {
        Attachment a=new Attachment(); a.setId("file"); a.setContentType("image/png"); a.setSizeBytes(10); a.setUploader(new User());
        when(attachments.findById("file")).thenReturn(Optional.of(a));
        assertEquals(HttpStatus.FORBIDDEN,assertThrows(ApiException.class,() -> service.send(send("x",List.of("file")),true,false)).getStatus());
        a.setUploader(actor); a.setContentType("text/html"); assertThrows(ApiException.class,() -> service.send(send("x",List.of("file")),true,false));
        a.setContentType("image/png"); a.setSizeBytes(5L*1024*1024+1); assertThrows(ApiException.class,() -> service.send(send("x",List.of("file")),true,false));
    }
    @Test void studentSendReopensAndUsesAtomicUnreadIncrement() {
        conversation.setStatus(ChatConversationStatus.CLOSED);
        var sent=service.send(send("  hello  ",List.of()),true,false);
        assertEquals("hello",sent.content()); verify(conversations).openDocument(conversation);
        ArgumentCaptor<Update> update=ArgumentCaptor.forClass(Update.class); verify(conversations).update(eq("conversation"),update.capture());
        assertEquals(1,((org.bson.Document)update.getValue().getUpdateObject().get("$inc")).get("unreadByStaff"));
        verify(realtime).publish(eq("MESSAGE_CREATED"),eq(conversation),any());
    }
    @Test void noteDoesNotChangeStudentUnreadOrPreview() {
        assertEquals(ChatMessageType.NOTE,service.send(send("handover",List.of()),false,true).type());
        verify(conversations,never()).update(anyString(),any()); verifyNoInteractions(notifies);
    }
    @Test void staffReplyClaimsUnassignedConversationAndRecordsFirstResponse() {
        service.send(send("answer",List.of()),false,false);
        verify(conversations).assign(new AssignRequest("conversation",null,null),false);
        ArgumentCaptor<Update> update=ArgumentCaptor.forClass(Update.class); verify(conversations).update(anyString(),update.capture());
        var doc=update.getValue().getUpdateObject();
        assertEquals(1,((org.bson.Document)doc.get("$inc")).get("unreadByStudent"));
        assertNotNull(((org.bson.Document)doc.get("$set")).get("firstResponseAt"));
        assertTrue(((org.bson.Document)doc.get("$unset")).containsKey("waitingSince"));
    }
    @Test void replyingOverAnotherAssigneeRequiresConfirmation() {
        conversation.setAssignedEmployeeId("other"); conversation.setAssignedEmployeeName("Other");
        assertEquals(HttpStatus.CONFLICT,assertThrows(ApiException.class,() -> service.send(send("answer",List.of()),false,false)).getStatus());
        service.send(new SendRequest("conversation",uuid,"answer",List.of(),true),false,false);
        verify(messages).insert(any(ChatMessage.class));
    }
    @Test void rateLimitBlocksWrites() {
        when(limiter.acquire(anyString(),anyString(),anyString(),anyInt(),anyInt())).thenReturn(1000L);
        assertEquals(HttpStatus.TOO_MANY_REQUESTS,assertThrows(ApiException.class,() -> service.send(send("hello",List.of()),true,false)).getStatus());
        verify(messages,never()).insert(any(ChatMessage.class));
    }
    @Test void onlyOfflineStudentsReceiveGroupedNotification() {
        User student=new User(); student.setUsername("student-user");
        when(participants.student("student")).thenReturn(Optional.of(student));
        service.send(send("answer",List.of()),false,false); verify(notifies).createChatNotify("conversation",student);
        reset(notifies); when(presence.online("student-user")).thenReturn(true);
        service.send(new SendRequest("conversation",UUID.randomUUID().toString(),"answer2",List.of(),false),false,false);
        verifyNoInteractions(notifies);
    }
}
