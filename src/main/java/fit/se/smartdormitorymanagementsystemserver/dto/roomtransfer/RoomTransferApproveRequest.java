package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

import java.math.BigDecimal;
import java.util.List;

/** Body của PUT /management/room-transfer-requests/{id}/approve — BQL duyệt yêu cầu ĐÃ kiểm tra tài sản phòng cũ
 * (status = inspected, xem RoomTransferInspectionRequest). Nếu phòng mới rẻ hơn phòng cũ (hệ thống tự tính ra khoản
 * cần hoàn trả), BQL BẮT BUỘC truyền refunded = true kèm >= 1 chứng từ đã hoàn trả (refundProofAttachmentIds) — việc
 * duyệt đồng thời là xác nhận đã hoàn trả. Các field hoàn trả bị bỏ qua khi không có khoản hoàn trả. */
public record RoomTransferApproveRequest(
        String note,
        /** Không còn dùng — kết quả kiểm tra tài sản gửi ở bước PUT .../inspection. Giữ field để tương thích, BE bỏ qua. */
        List<AssetInspectionItem> assetEvaluations,
        Boolean refunded,
        /** id từ POST /attachments, tối đa 5, không trùng. */
        List<String> refundProofAttachmentIds,
        /** Tuỳ chọn, tối đa 300 ký tự — mã giao dịch / hình thức hoàn trả. */
        String refundNote) {

    /** Kết quả kiểm tra một tài sản phòng cũ khi duyệt chuyển phòng. */
    public record AssetInspectionItem(
            String assetId,
            /** "ok" hoặc "issue". */
            String status,
            /** Bắt buộc khi status = "issue": damaged | missing | notWorking | abnormal. */
            String issueType,
            String note,
            List<String> evidenceAttachmentIds,
            /** Chi phí đền bù — chỉ tạo hoá đơn khi costResponsibility = "student" và > 0. */
            BigDecimal costAmount,
            /** "student" | "dormitory" | "none". Mặc định "none" nếu bỏ trống. */
            String costResponsibility) {}
}
