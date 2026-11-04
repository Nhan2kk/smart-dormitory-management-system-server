package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.chat.ChatConversation;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.PaymentLedgerSource;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChatStudentContextServiceTest {
    @Test void chatViewDoesNotExposeUnrelatedStudentFinancialRegistrationOrMaintenanceData() {
        var conversations=mock(ChatConversationService.class); var access=mock(ChatAccessPolicy.class);
        var students=mock(StudentRepository.class); var registrations=mock(RegistrationRepository.class);
        var maintenance=mock(SupportMaintenanceRequestRepository.class); var ledger=mock(PaymentLedgerSource.class);
        User staff=new User(); when(access.view()).thenReturn(staff);
        ChatConversation c=new ChatConversation(); c.setStudentId("student"); when(conversations.require("chat")).thenReturn(c);
        Student student=new Student(); student.setPhone("private"); when(students.findById("student")).thenReturn(Optional.of(student));
        var service=new ChatStudentContextService(conversations,access,students,registrations,maintenance,List.of(ledger),new ChatResponseMapper(mock(fit.se.smartdormitorymanagementsystemserver.repository.UserRepository.class)));
        var context=service.context("chat");
        assertNull(context.phone()); assertNull(context.registration()); assertNull(context.outstandingAmount()); assertNull(context.maintenanceRequests());
        verifyNoInteractions(registrations,maintenance,ledger);
        when(access.has(staff,PermissionCodes.STUDENT_READ)).thenReturn(true);
        assertEquals("private",service.context("chat").phone());
    }
}
