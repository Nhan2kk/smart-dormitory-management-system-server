package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

import java.util.List;

/** Body của PUT /management/room-transfer-requests/{id}/inspection — BQL kiểm tra tài sản phòng cũ. Tài sản không có
 * trong assetEvaluations mặc định là "ok". Chi phí đền bù (costResponsibility = "student") chỉ được lập hoá đơn khi
 * BQL duyệt yêu cầu. */
public record RoomTransferInspectionRequest(
        String note, List<RoomTransferApproveRequest.AssetInspectionItem> assetEvaluations) {}
