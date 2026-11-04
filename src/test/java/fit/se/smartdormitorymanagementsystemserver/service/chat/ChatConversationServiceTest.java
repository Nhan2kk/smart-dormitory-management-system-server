package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.chat.*;
import fit.se.smartdormitorymanagementsystemserver.repository.ChatConversationRepository;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.*;
import org.springframework.data.mongodb.core.query.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ChatConversationServiceTest {
    MongoTemplate mongo=mock(MongoTemplate.class);
    ChatConversationRepository repository=mock(ChatConversationRepository.class);
    ChatAccessPolicy access=mock(ChatAccessPolicy.class);
    ChatParticipantResolver participants=mock(ChatParticipantResolver.class);
    ChatRealtimePublisher realtime=mock(ChatRealtimePublisher.class);
    AuditLogService audit=mock(AuditLogService.class);
    ChatConversationService service=new ChatConversationService(mongo,repository,access,participants,realtime,audit,new ChatResponseMapper(mock(fit.se.smartdormitorymanagementsystemserver.repository.UserRepository.class)));
    User actor=new User(); ChatConversation c=new ChatConversation();
    @BeforeEach void setup() {
        actor.setId("actor"); c.setId("conversation"); c.setStudentId("actor");
        when(access.reply()).thenReturn(actor); when(access.view()).thenReturn(actor); when(access.student()).thenReturn(actor);
        when(repository.findById(c.getId())).thenReturn(Optional.of(c));
        when(repository.findByStudentId(actor.getId())).thenReturn(Optional.of(c));
        when(mongo.findAndModify(any(Query.class),any(Update.class),any(FindAndModifyOptions.class),eq(ChatConversation.class))).thenReturn(c);
    }
    @Test void studentWithoutRoomCanCreateExactlyOneConversationUsingAtomicUpsert() throws Exception {
        when(repository.findByStudentId(actor.getId())).thenReturn(Optional.empty());
        when(mongo.findAndModify(any(),any(Update.class),any(),eq(ChatConversation.class))).thenReturn(c);
        try(var executor=Executors.newFixedThreadPool(2)) {
            var a=executor.submit(service::mineDocument); var b=executor.submit(service::mineDocument);
            assertEquals(a.get().getId(),b.get().getId());
        }
        ArgumentCaptor<FindAndModifyOptions> options=ArgumentCaptor.forClass(FindAndModifyOptions.class);
        verify(mongo,times(2)).findAndModify(any(),any(Update.class),options.capture(),eq(ChatConversation.class));
        assertTrue(options.getAllValues().stream().allMatch(FindAndModifyOptions::isUpsert));
        assertNull(c.getBuildingId()); assertNull(c.getRoomCode());
    }
    @Test void conversationLockSerializesSimultaneousUnreadUpdates() throws Exception {
        AtomicInteger counter=new AtomicInteger();
        try(var executor=Executors.newFixedThreadPool(8)) {
            List<Future<?>> futures=new ArrayList<>();
            for(int i=0;i<100;i++) futures.add(executor.submit(() -> service.locked("conversation",() -> {
                int value=counter.get(); Thread.yield(); counter.set(value+1); return null;
            })));
            for(var future:futures) future.get();
        }
        assertEquals(100,counter.get());
    }
    @Test void readResetsOnlyTheCorrectSide() {
        service.read(c.getId(),true);
        ArgumentCaptor<Update> update=ArgumentCaptor.forClass(Update.class);
        verify(mongo).findAndModify(any(),update.capture(),any(),eq(ChatConversation.class));
        var set=(org.bson.Document)update.getValue().getUpdateObject().get("$set");
        assertEquals(0,set.get("unreadByStudent")); assertTrue(set.containsKey("studentLastReadAt")); assertFalse(set.containsKey("unreadByStaff"));
        verify(access).own(c,actor);
    }
    @Test void assignmentCannotStealAnAlreadyClaimedConversation() {
        c.setAssignedEmployeeId("other"); when(participants.eligibleAssignee(actor.getId())).thenReturn(Optional.of(actor));
        assertThrows(ApiException.class,() -> service.assign(new AssignRequest(c.getId(),null,null),false));
        verify(mongo,never()).insert(any(ChatMessage.class));
    }
    @Test void transferRequiresEligibleRecipientAndKeepsReasonInternal() {
        assertThrows(ApiException.class,() -> service.assign(new AssignRequest(c.getId(),"disabled","reason"),true));
        User next=new User(); next.setId("next"); next.setFullName("Next");
        when(participants.eligibleAssignee("next")).thenReturn(Optional.of(next));
        service.assign(new AssignRequest(c.getId(),"next","private handover"),true);
        ArgumentCaptor<ChatMessage> sent=ArgumentCaptor.forClass(ChatMessage.class); verify(mongo,times(2)).insert(sent.capture());
        assertEquals(ChatMessageType.NOTE,sent.getAllValues().getFirst().getType());
        assertEquals("private handover",sent.getAllValues().getFirst().getContent());
        assertFalse(sent.getAllValues().getLast().getContent().contains("private handover"));
    }
    @Test void reopeningClearsRatingFirstResponseAndAssignmentForNewSession() {
        c.setStatus(ChatConversationStatus.CLOSED); service.openDocument(c);
        ArgumentCaptor<Update> update=ArgumentCaptor.forClass(Update.class); verify(mongo).findAndModify(any(),update.capture(),any(),eq(ChatConversation.class));
        var unset=(org.bson.Document)update.getValue().getUpdateObject().get("$unset");
        assertTrue(unset.keySet().containsAll(Set.of("rating","ratingComment","firstResponseAt","assignedEmployeeId","lastStaffMessageAt")));
    }
    @Test void ratingOnlyOncePerClosedSession() {
        assertThrows(ApiException.class,() -> service.rate(new RatingRequest(5,null)));
        c.setStatus(ChatConversationStatus.CLOSED); c.setRating(5);
        assertThrows(ApiException.class,() -> service.rate(new RatingRequest(4,null)));
        c.setRating(null); service.rate(new RatingRequest(5,"thanks"));
        verify(mongo).findAndModify(any(),any(Update.class),any(),eq(ChatConversation.class));
    }
    @Test void revokedAssigneeIsReturnedToUnassigned() {
        when(mongo.findDistinct(any(Query.class),eq("assignedEmployeeId"),eq(ChatConversation.class),eq(String.class))).thenReturn(List.of("revoked"));
        service.reconcileAssignments();
        ArgumentCaptor<Update> update=ArgumentCaptor.forClass(Update.class);
        verify(mongo).updateMulti(any(Query.class),update.capture(),eq(ChatConversation.class));
        assertTrue(((org.bson.Document)update.getValue().getUpdateObject().get("$unset")).containsKey("assignedEmployeeId"));
    }
}
