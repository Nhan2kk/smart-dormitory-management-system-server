package fit.se.smartdormitorymanagementsystemserver.dto.chat;

import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.models.chat.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.List;

/** Explicit API contracts; persistence documents never leave the service. */
public final class ChatDtos {
    private ChatDtos() {}
    public record SendRequest(String conversationId, @NotBlank String clientMessageId,
            @Size(max=2000) String content, @Size(max=5) List<@NotBlank String> attachmentIds,
            Boolean confirmOtherAssignee) {
        // Optional flags are boxed: Jackson 3 rejects a missing JSON field for a primitive (FAIL_ON_NULL_FOR_PRIMITIVES).
        public SendRequest { confirmOtherAssignee = Boolean.TRUE.equals(confirmOtherAssignee); }
    }
    public record MessageSearch(String conversationId, Instant before, String beforeId, @Min(1) @Max(100) Integer size) {}
    public record ConversationSearch(String keyword, String buildingId, Boolean noRoomOnly, Boolean myBuildingsOnly,
            ChatConversationStatus status, String scope, Boolean unreadOnly, @Min(0) Integer page, @Min(1) @Max(100) Integer size) {
        public ConversationSearch {
            noRoomOnly = Boolean.TRUE.equals(noRoomOnly);
            myBuildingsOnly = Boolean.TRUE.equals(myBuildingsOnly);
            unreadOnly = Boolean.TRUE.equals(unreadOnly);
        }
    }
    public record AssignRequest(@NotBlank String id, String employeeId, @Size(max=2000) String note) {}
    public record RatingRequest(@Min(1) @Max(5) int rating, @Size(max=1000) String comment) {}
    public record MaintenanceRequest(@NotBlank String id, @NotBlank @Size(max=255) String title,
            @NotBlank @Size(max=2000) String description, @Size(max=20) List<String> attachmentMessageIds) {}
    public record QuickReplyRequest(String id, @NotBlank @Size(max=100) String title,
            @NotBlank @Pattern(regexp="/[a-zA-Z0-9_-]{1,40}") String shortcut,
            @NotBlank @Size(max=2000) String content, Boolean active, Integer sortOrder) {
        public QuickReplyRequest {
            active = active == null || active;
            sortOrder = sortOrder == null ? 0 : sortOrder;
        }
    }
    public record QuickReplySearch(String keyword, Boolean includeInactive) {
        public QuickReplySearch { includeInactive = Boolean.TRUE.equals(includeInactive); }
    }
    public record SettingsRequest(@NotEmpty List<@Valid WorkingHourRequest> workingHours,
            @NotBlank String timezone, @NotBlank @Size(max=2000) String greeting,
            @NotBlank @Size(max=2000) String offHoursMessage, @Size(max=100) String emergencyHotline,
            @NotBlank @Size(max=1000) String emergencyNote, @Min(1) @Max(1440) int slowResponseMinutes,
            @Min(1) @Max(8760) int autoCloseHours) {}
    public record WorkingHourRequest(@Min(1) @Max(7) int dayOfWeek, @NotNull LocalTime start, @NotNull LocalTime end) {}
    public record StatsRequest(@NotNull Instant from, @NotNull Instant to) {}
    public record UnreadResponse(long unreadCount) {}
    public record RequestCreated(String requestId) {}
    public record EmployeeResponse(String id, String name) {}
    public record BuildingResponse(String id, String name) {}
    public record MessageResponse(String id, String conversationId, String senderId, ChatSenderRole senderRole,
            String senderName, ChatMessageType type, String linkedRequestId, String content,
            List<ChatAttachment> attachments, String clientMessageId, Instant createdAt, String senderAvatarUrl) {
        public static MessageResponse from(ChatMessage m) { return from(m, java.util.Map.of()); }
        /** Ảnh đại diện tra lúc trả về (không lưu vào tin), nên đổi ảnh thì tin cũ cũng hiện ảnh mới. */
        public static MessageResponse from(ChatMessage m, java.util.Map<String, String> avatars) {
            return new MessageResponse(m.getId(),m.getConversationId(),m.getSenderId(),m.getSenderRole(),m.getSenderName(),
                    m.getType(),m.getLinkedRequestId(),m.getContent(),m.getAttachments(),m.getClientMessageId(),m.getCreatedAt(),
                    m.getSenderId()==null?null:avatars.get(m.getSenderId()));
        }
    }
    public record MessagePage(List<MessageResponse> items, boolean hasMore) {}
    public record ConversationResponse(String id, String studentId, String studentCode, String studentName,
            String buildingId, String buildingName, String roomCode, String assignedEmployeeId, String assignedEmployeeName,
            ChatConversationStatus status, String lastMessagePreview, Instant lastMessageAt, ChatSenderRole lastSenderRole,
            int unreadByStudent, int unreadByStaff, Instant studentLastReadAt, Instant staffLastReadAt,
            Instant waitingSince, Instant lastStudentMessageAt, Instant lastStaffMessageAt, Instant firstResponseAt,
            Integer rating, String ratingComment, Instant closedAt, ChatCloseReason closeReason, Instant createdAt,
            String studentAvatarUrl, String assignedEmployeeAvatarUrl) {
        public static ConversationResponse from(ChatConversation c) { return from(c, java.util.Map.of()); }
        public static ConversationResponse from(ChatConversation c, java.util.Map<String, String> avatars) {
            return new ConversationResponse(c.getId(),c.getStudentId(),c.getStudentCode(),c.getStudentName(),c.getBuildingId(),
                    c.getBuildingName(),c.getRoomCode(),c.getAssignedEmployeeId(),c.getAssignedEmployeeName(),c.getStatus(),
                    c.getLastMessagePreview(),c.getLastMessageAt(),c.getLastSenderRole(),c.getUnreadByStudent(),c.getUnreadByStaff(),
                    c.getStudentLastReadAt(),c.getStaffLastReadAt(),c.getWaitingSince(),c.getLastStudentMessageAt(),
                    c.getLastStaffMessageAt(),c.getFirstResponseAt(),c.getRating(),c.getRatingComment(),c.getClosedAt(),c.getCloseReason(),c.getCreatedAt(),
                    c.getStudentId()==null?null:avatars.get(c.getStudentId()),
                    c.getAssignedEmployeeId()==null?null:avatars.get(c.getAssignedEmployeeId()));
        }
    }
    public record InfoResponse(String greeting, String emergencyHotline, String emergencyNote, boolean isWorkingHours,
            Instant nextOpenAt, String timezone, List<ChatSettings.WorkingHour> workingHours) {}
    public record SettingsResponse(List<ChatSettings.WorkingHour> workingHours, String timezone, String greeting,
            String offHoursMessage, String emergencyHotline, String emergencyNote, int slowResponseMinutes, int autoCloseHours) {
        public static SettingsResponse from(ChatSettings s) { return new SettingsResponse(s.getWorkingHours(),s.getTimezone(),
                s.getGreeting(),s.getOffHoursMessage(),s.getEmergencyHotline(),s.getEmergencyNote(),s.getSlowResponseMinutes(),s.getAutoCloseHours()); }
    }
    public record QuickReplyResponse(String id, String title, String shortcut, String content, boolean active, int sortOrder) {
        public static QuickReplyResponse from(ChatQuickReply r) { return new QuickReplyResponse(r.getId(),r.getTitle(),r.getShortcut(),r.getContent(),r.isActive(),r.getSortOrder()); }
    }
    public record ContextItem(String id, String title, String status) {}
    public record StudentContext(String studentCode, String studentName, String phone, String roomCode, String buildingName,
            ContextItem registration, Long outstandingAmount, List<ContextItem> maintenanceRequests) {}
    public record ConversationDetail(ConversationResponse conversation, StudentContext student) {}
    public record StatsResponse(long conversations, long closed, long waiting, Double firstResponseMinutes,
            Double resolutionMinutes, Double averageRating, long ratingCount) {}
    /** Tín hiệu đang soạn tin: {@code from} là STUDENT hoặc STAFF. */
    public record TypingEvent(String conversationId, String from, String name) {}
    public record RealtimeEvent(String event, String conversationId, MessageResponse message, ConversationResponse conversation) {}
}
