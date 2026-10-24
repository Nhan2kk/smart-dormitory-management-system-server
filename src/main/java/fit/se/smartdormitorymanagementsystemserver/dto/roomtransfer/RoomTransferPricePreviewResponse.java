package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

import fit.se.smartdormitorymanagementsystemserver.dto.common.RefundRecipientResponse;
import java.math.BigDecimal;

/** Xem trước chênh lệch tiền phòng khi chuyển phòng — tính tạm bằng đúng công thức dùng lúc duyệt
 * (RoomTransferRequestService.calculatePriceDifference), KHÔNG lưu vào DB, KHÔNG tạo Bill. Ngoài số
 * tiền còn trả thêm các thành phần của công thức để FE giải thích cho sinh viên
 * (vd "chênh 200.000đ/tháng x 6 tháng còn lại"). */
public record RoomTransferPricePreviewResponse(
        /** Số tiền sinh viên dự kiến phải nộp thêm — null nếu phòng mới không đắt hơn phòng cũ. */
        BigDecimal priceDifferenceAmount,
        /** Số tiền KTX dự kiến phải hoàn trả — null nếu phòng mới không rẻ hơn phòng cũ. */
        BigDecimal refundAmount,
        /** Giá thuê 1 tháng của phòng hiện tại — null nếu không xác định được phòng. */
        BigDecimal currentRoomPrice,
        /** Giá thuê 1 tháng của phòng muốn chuyển đến — null nếu không xác định được phòng. */
        BigDecimal desiredRoomPrice,
        /** Chênh lệch giá 1 tháng, có dấu: desiredRoomPrice - currentRoomPrice (dương = phòng mới đắt hơn). */
        BigDecimal monthlyDifference,
        /** Số tháng còn lại của kỳ đăng ký (hệ số nhân của monthlyDifference), có thể lẻ nửa tháng (vd 5.5:
         * phần lẻ <= 15 ngày tính 0.5 tháng, > 15 ngày tính 1 tháng). null nếu không có dữ liệu để prorate
         * (không có hồ sơ đăng ký) — khi đó số tiền là 0. 0 nghĩa là đã hết kỳ. */
        BigDecimal remainingMonths,
        /** Tổng số tháng của kỳ đăng ký (6 hoặc 12). null nếu không có dữ liệu để prorate. */
        BigDecimal totalMonths,
        /** Sinh viên nhận hoàn tiền + tài khoản ngân hàng (modal hoàn tiền khi phòng mới rẻ hơn). */
        RefundRecipientResponse recipient) {}
