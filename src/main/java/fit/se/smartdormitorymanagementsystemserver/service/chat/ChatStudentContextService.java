package fit.se.smartdormitorymanagementsystemserver.service.chat;

import fit.se.smartdormitorymanagementsystemserver.dto.chat.ChatDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.PaymentLedgerSource;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ChatStudentContextService {
    private final ChatConversationService conversations;
    private final ChatAccessPolicy access;
    private final StudentRepository students;
    private final RegistrationRepository registrations;
    private final SupportMaintenanceRequestRepository maintenance;
    private final List<PaymentLedgerSource> ledgerSources;
    private final ChatResponseMapper responses;
    @Transactional(readOnly=true)
    public StudentContext context(String conversationId) {
        User actor=access.view(); var c=conversations.require(conversationId);
        var student=students.findById(c.getStudentId()).orElseThrow();
        ContextItem registration=null;
        if(access.has(actor,PermissionCodes.REGISTRATION_READ)) registration=registrations.findFirstByStudent_IdOrderByCreatedAtDesc(c.getStudentId())
                .map(r -> new ContextItem(r.getId(),"Đơn đăng ký KTX",r.getStatus().name())).orElse(null);
        Long outstanding=null;
        if(access.has(actor,PermissionCodes.BILL_READ)) outstanding=ledgerSources.stream().flatMap(s -> s.loadForStudent(c.getStudentId()).stream())
                .filter(e -> e.status()==PaymentLedgerStatus.UNPAID || e.status()==PaymentLedgerStatus.OVERDUE).mapToLong(e -> e.amount()).sum();
        List<ContextItem> requests=null;
        if(access.has(actor,PermissionCodes.MAINTENANCE_READ)) requests=maintenance.findAll((root,q,cb) -> cb.and(
                cb.equal(root.get("student").get("id"),c.getStudentId()),root.get("status").in(SupportMaintenanceStatus.PENDING,SupportMaintenanceStatus.RECEIVED,
                        SupportMaintenanceStatus.REPAIRED,SupportMaintenanceStatus.REOPENED)),PageRequest.of(0,50,Sort.by(Sort.Direction.DESC,"submittedAt")))
                .stream().map(r -> new ContextItem(r.getId(),r.getTitle(),r.getStatus().name())).toList();
        return new StudentContext(c.getStudentCode(),c.getStudentName(),access.has(actor,PermissionCodes.STUDENT_READ)?student.getPhone():null,
                c.getRoomCode(),c.getBuildingName(),registration,outstanding,requests);
    }
    @Transactional(readOnly=true)
    public ConversationDetail detail(String id) {
        access.view(); return new ConversationDetail(responses.conversation(conversations.require(id)),context(id));
    }
}
