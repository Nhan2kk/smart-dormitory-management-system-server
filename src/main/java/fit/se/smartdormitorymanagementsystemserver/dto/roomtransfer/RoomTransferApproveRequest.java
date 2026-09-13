package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

import java.math.BigDecimal;
import java.util.List;

/** Body của PUT /management/room-transfer-requests/{id}/approve — BQL duyệt kèm luôn kết quả kiểm
 * tra tài sản phòng cũ. Tài sản nào không có trong assetEvaluations mặc định được coi là "ok"
 * (không hư hao). Nếu phòng mới rẻ hơn phòng cũ (hệ thống tự tính ra khoản cần hoàn trả), truyền
 * refunded = true nếu BQL đã chuẩn bị sẵn và hoàn trả tiền cho sinh viên ngay lúc duyệt — nếu chưa
 * sẵn sàng, bỏ trống/false và xác nhận sau qua PUT .../mark-refunded. */
public record RoomTransferApproveRequest(
        String note, List<AssetInspectionItem> assetEvaluations, Boolean refunded) {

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
