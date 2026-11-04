package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.models.chat.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.SupportMaintenanceRequestService;
import java.time.LocalTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ChatOperationsTest {
    @Test void settingsRejectInvalidTimezoneOverlappingOrEmptyShifts() {
        MongoTemplate mongo=mock(MongoTemplate.class); ChatAccessPolicy access=mock(ChatAccessPolicy.class);
        when(access.admin()).thenReturn(new User());
        ChatSettingsService service=new ChatSettingsService(mongo,access,new ChatWorkingHoursPolicy());
        var a=new WorkingHourRequest(1,LocalTime.of(7,30),LocalTime.of(11,30));
        var overlap=new WorkingHourRequest(1,LocalTime.of(10,0),LocalTime.of(12,0));
        assertThrows(ApiException.class,() -> service.save(settings("Invalid/Timezone",List.of(a))));
        assertThrows(ApiException.class,() -> service.save(settings("UTC",List.of(a,overlap))));
        assertThrows(ApiException.class,() -> service.save(settings("UTC",List.of())));
        verify(mongo,never()).save(any());
    }
    private SettingsRequest settings(String zone,List<WorkingHourRequest> hours) {
        return new SettingsRequest(hours,zone,"hello","received {nextOpenAt}","","emergency",30,48);
    }
    @Test void maintenanceRequiresProcessingPermissionInAdditionToReplyPermission() {
        ChatAccessPolicy access=mock(ChatAccessPolicy.class); User actor=new User(); when(access.reply()).thenReturn(actor);
        var maintenance=mock(SupportMaintenanceRequestService.class);
        var service=new ChatMaintenanceService(access,mock(ChatConversationService.class),mock(ChatMessageRepository.class),mock(StudentRepository.class),maintenance);
        assertThrows(ApiException.class,() -> service.create(new MaintenanceRequest("chat","Title","Description",List.of())));
        verifyNoInteractions(maintenance);
    }
    @Test void maintenanceRejectsAttachmentsFromOtherConversationAndInternalNotes() {
        ChatAccessPolicy access=mock(ChatAccessPolicy.class); User actor=new User(); when(access.reply()).thenReturn(actor);
        when(access.has(actor,PermissionCodes.MAINTENANCE_PROCESS)).thenReturn(true);
        var conversations=mock(ChatConversationService.class); ChatConversation c=new ChatConversation(); c.setId("chat");
        when(conversations.require("chat")).thenReturn(c);
        var messages=mock(ChatMessageRepository.class); ChatMessage m=new ChatMessage(); m.setConversationId("other");
        when(messages.findById("message")).thenReturn(Optional.of(m));
        var maintenance=mock(SupportMaintenanceRequestService.class);
        var service=new ChatMaintenanceService(access,conversations,messages,mock(StudentRepository.class),maintenance);
        var request=new MaintenanceRequest("chat","Title","Description",List.of("message"));
        assertThrows(ApiException.class,() -> service.create(request));
        m.setConversationId("chat"); m.setType(ChatMessageType.NOTE);
        assertThrows(ApiException.class,() -> service.create(request));
        verifyNoInteractions(maintenance);
    }
    @Test void mongoIndexesEnforceStudentAndClientMessageUniqueness() throws Exception {
        assertTrue(ChatConversation.class.getDeclaredField("studentId").getAnnotation(org.springframework.data.mongodb.core.index.Indexed.class).unique());
        var indexes=ChatMessage.class.getAnnotation(org.springframework.data.mongodb.core.index.CompoundIndexes.class).value();
        assertTrue(Arrays.stream(indexes).anyMatch(i -> i.unique() && i.def().contains("conversationId") && i.def().contains("clientMessageId")));
    }
}
