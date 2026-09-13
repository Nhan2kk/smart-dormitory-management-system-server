package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

import java.math.BigDecimal;

/** Xem trước chênh lệch tiền phòng của 1 yêu cầu chuyển phòng đang `pending` — tính tạm bằng đúng
 * công thức dùng lúc duyệt (RoomTransferRequestService.calculatePriceDifference), KHÔNG lưu vào
 * DB, KHÔNG tạo Bill. Chỉ dùng để hiển thị ước tính trước khi BQL duyệt. */
public record RoomTransferPricePreviewResponse(
        /** Số tiền sinh viên dự kiến phải nộp thêm — null nếu phòng mới không đắt hơn phòng cũ. */
        BigDecimal priceDifferenceAmount,
        /** Số tiền KTX dự kiến phải hoàn trả — null nếu phòng mới không rẻ hơn phòng cũ. */
        BigDecimal refundAmount) {}
