package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body của PUT /management/room-checkout-requests/{id}/force-complete — BQL xác nhận sinh viên đã dọn đi trong
 * thực tế dù còn hoá đơn chưa thanh toán hoặc chưa đến ngày trả phòng dự kiến. Nợ vẫn giữ nguyên trên hệ thống. */
public record RoomCheckoutForceCompleteRequest(
        @NotBlank(message = "reason không được để trống")
                @Size(max = 500, message = "reason tối đa 500 ký tự")
                String reason) {}
