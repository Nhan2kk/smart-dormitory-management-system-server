package fit.se.smartdormitorymanagementsystemserver.models.chat;

import fit.se.smartdormitorymanagementsystemserver.enums.*;
import java.time.Instant;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.*;
import org.springframework.data.mongodb.core.mapping.Document;

@Data
@Document("chat_conversations")
@CompoundIndexes({
    @CompoundIndex(name="chat_building_inbox", def="{'buildingId':1,'status':1,'lastMessageAt':-1}"),
    @CompoundIndex(name="chat_assignee", def="{'assignedEmployeeId':1,'lastMessageAt':-1}"),
    @CompoundIndex(name="chat_unread", def="{'status':1,'unreadByStaff':1}"),
    @CompoundIndex(name="chat_waiting", def="{'status':1,'waitingSince':1}")
})
public class ChatConversation {
    @Id private String id;
    @Indexed(unique=true) private String studentId;
    private String studentCode, studentName, buildingId, buildingName, roomCode;
    private String assignedEmployeeId, assignedEmployeeName;
    private ChatConversationStatus status = ChatConversationStatus.OPEN;
    private String lastMessagePreview = "";
    private Instant lastMessageAt;
    private ChatSenderRole lastSenderRole;
    private int unreadByStudent, unreadByStaff;
    private Instant studentLastReadAt, staffLastReadAt, waitingSince;
    private Instant lastStudentMessageAt, lastStaffMessageAt, firstResponseAt, offHoursNoticeSentAt;
    private Integer rating;
    private String ratingComment;
    private Instant closedAt;
    private String closedById;
    private ChatCloseReason closeReason;
    private Instant createdAt, updatedAt, sessionStartedAt;
}
