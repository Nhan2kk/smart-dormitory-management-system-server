package fit.se.smartdormitorymanagementsystemserver.dto.roomutility;

/**
 * Sự kiện `/user/queue/room-utility-accounts`: trưởng phòng (đại diện điện nước) của phòng vừa thay
 * đổi. Màn hình đang mở chỉ cần tải lại tài khoản điện nước của phòng.
 *
 * @param roomId phòng thay đổi
 * @param action PROPOSED, ACCEPTED, REJECTED, CANCELLED, APPOINTED hoặc CHECK_IN
 * @param representativeId trưởng phòng hiện tại (có thể null)
 * @param proposedRepresentativeId người đang được đề nghị nhận bàn giao (null nếu không có)
 */
public record RoomUtilityAccountEvent(
    String roomId, String action, String representativeId, String proposedRepresentativeId) {}
