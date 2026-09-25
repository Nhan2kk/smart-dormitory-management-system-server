package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferApproveRequest;
import java.util.List;

/** Body của PUT /management/room-checkout-requests/{id}/approve — BQL duyệt kèm kết quả kiểm tra tài sản phòng.
 * Tài sản không có trong assetEvaluations mặc định là "ok". Nếu có tiền thuê hoàn lại cho sinh viên
 * (đã đóng cả kỳ nhưng ở chưa hết), BẮT BUỘC refunded = true kèm >= 1 chứng từ đã hoàn trả
 * (refundProofAttachmentIds) — việc duyệt đồng thời là xác nhận đã hoàn trả. Các field hoàn trả bị bỏ qua khi
 * không có khoản hoàn. `extraCharges` giữ để tương thích: khoản phát sinh nhập tay không gắn tài sản. */
public record RoomCheckoutApproveRequest(
        String note,
        List<RoomTransferApproveRequest.AssetInspectionItem> assetEvaluations,
        List<RoomCheckoutExtraChargeItem> extraCharges,
        Boolean refunded,
        /** id từ POST /attachments, tối đa 5, không trùng. */
        List<String> refundProofAttachmentIds,
        /** Tuỳ chọn, tối đa 300 ký tự — mã giao dịch / hình thức hoàn trả. */
        String refundNote) {}
