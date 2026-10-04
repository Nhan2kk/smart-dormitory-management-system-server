package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

import java.util.List;

/** Body của PUT /management/room-checkout-requests/{id}/approve — duyệt + hoàn tiền sau khi đã kiểm tra tài sản
 * (xem RoomCheckoutInspectionRequest). Nếu KTX còn phải hoàn tiền cho sinh viên (refundPayoutAmount &gt; 0), BẮT BUỘC
 * refunded = true kèm &gt;= 1 chứng từ đã hoàn trả (refundProofAttachmentIds). Các field hoàn trả bị bỏ qua khi không có khoản hoàn. */
public record RoomCheckoutApproveRequest(
        String note,
        Boolean refunded,
        /** id từ POST /attachments, tối đa 5, không trùng. */
        List<String> refundProofAttachmentIds,
        /** Tuỳ chọn, tối đa 300 ký tự — mã giao dịch / hình thức hoàn trả. */
        String refundNote) {}
