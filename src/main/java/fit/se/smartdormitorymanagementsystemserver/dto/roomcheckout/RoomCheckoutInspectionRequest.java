package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferApproveRequest;
import java.util.List;

/** Body của PUT /management/room-checkout-requests/{id}/inspection — BQL kiểm tra tài sản phòng. Tài sản không có trong
 * assetEvaluations mặc định là "ok". `extraCharges`: khoản phát sinh nhập tay không gắn tài sản. */
public record RoomCheckoutInspectionRequest(
        String note,
        List<RoomTransferApproveRequest.AssetInspectionItem> assetEvaluations,
        List<RoomCheckoutExtraChargeItem> extraCharges) {}
