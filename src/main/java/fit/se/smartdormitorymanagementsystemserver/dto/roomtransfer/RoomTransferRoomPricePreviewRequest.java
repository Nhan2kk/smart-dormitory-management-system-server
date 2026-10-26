package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

import jakarta.validation.constraints.NotBlank;

/** Xem trước chênh lệch giá khi sinh viên chọn phòng muốn chuyển tới (chưa tạo yêu cầu). */
public record RoomTransferRoomPricePreviewRequest(@NotBlank String desiredRoomId) {}
