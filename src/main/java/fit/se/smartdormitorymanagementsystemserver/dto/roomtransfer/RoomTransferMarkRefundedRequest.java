package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

import java.util.List;

/** Body của PUT /management/room-transfer-requests/{id}/mark-refunded — bắt buộc >= 1 chứng từ đã
 * hoàn trả (id từ POST /attachments). Tách riêng khỏi RoomTransferProcessRequest (dùng chung với
 * reject) để proofAttachmentIds không lọt vào các luồng khác. */
public record RoomTransferMarkRefundedRequest(String note, List<String> proofAttachmentIds) {}
