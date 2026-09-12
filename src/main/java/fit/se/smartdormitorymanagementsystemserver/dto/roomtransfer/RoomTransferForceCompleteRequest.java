package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body của PUT /management/room-transfer-requests/{id}/force-complete — BQL xác nhận sinh viên đã
 * chuyển sang phòng mới trong thực tế dù hoá đơn tất toán chưa thanh toán (hoặc đã quá hạn). Nợ vẫn
 * được giữ nguyên trên hệ thống để cấn trừ ở lần trả phòng cuối kỳ. */
public record RoomTransferForceCompleteRequest(
        @NotBlank(message = "reason không được để trống")
                @Size(max = 500, message = "reason tối đa 500 ký tự")
                String reason) {}
