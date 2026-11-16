package fit.se.smartdormitorymanagementsystemserver.dto.roomutility;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.Account;

/**
 * Sự kiện `/user/queue/room-utility-accounts`: trưởng phòng (đại diện điện nước) của phòng vừa thay
 * đổi. Kèm sẵn tài khoản điện nước mới của phòng để màn hình đang mở cập nhật ngay, không gọi lại API.
 *
 * @param roomId phòng thay đổi
 * @param action PROPOSED, ACCEPTED, REJECTED, CANCELLED, APPOINTED hoặc CHECK_IN
 * @param representativeId trưởng phòng hiện tại (có thể null)
 * @param proposedRepresentativeId người đang được đề nghị nhận bàn giao (null nếu không có)
 * @param account tài khoản điện nước của phòng sau thay đổi (cùng dạng với API /detail)
 */
public record RoomUtilityAccountEvent(
    String roomId,
    String action,
    String representativeId,
    String proposedRepresentativeId,
    Account account) {}
