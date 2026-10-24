package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

import fit.se.smartdormitorymanagementsystemserver.dto.common.RefundRecipientResponse;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Xem trước khoản tiền thuê KTX phải hoàn khi duyệt trả phòng (yêu cầu còn `pending`) — cùng công thức lúc duyệt,
 * KHÔNG lưu, KHÔNG tạo Bill. Chỉ dành cho BQL để biết có cần chứng từ hoàn trả trước khi duyệt.
 * Tiền hoàn được cấn trừ vào nợ hiện tại của sinh viên; đền bù tài sản BQL nhập lúc duyệt sẽ cộng thêm vào nợ (làm
 * giảm `refundPayoutAmount`), nên `refundPayoutAmount` ở đây là mức TỐI ĐA — chỉ cần chứng từ khi nó còn > 0. */
public record RoomCheckoutRefundPreviewResponse(
        /** Số tiền thuê KTX phải hoàn cho sinh viên — null nếu không có khoản hoàn (>0). */
        BigDecimal refundAmount,
        /** Giá thuê 1 tháng của phòng đang ở — null nếu không có dữ liệu. */
        BigDecimal monthlyRentPrice,
        /** Số tháng đã ở (tính đến hết ngày trả phòng dự kiến), có thể lẻ nửa tháng. null nếu không có dữ liệu. */
        BigDecimal usedMonths,
        /** Số tháng còn lại được hoàn tiền, có thể lẻ nửa tháng. null nếu không có dữ liệu. */
        BigDecimal remainingMonths,
        /** Tổng số tháng của kỳ đăng ký (6 hoặc 12). null nếu không có dữ liệu. */
        BigDecimal totalMonths,
        LocalDate expectedCheckoutDate,
        /** Tổng hoá đơn sinh viên còn nợ (pending/failed) tại thời điểm xem (chưa gồm đền bù BQL sẽ nhập lúc duyệt). */
        BigDecimal outstandingDebt,
        /** Phần tiền hoàn được cấn trừ vào nợ = min(refundAmount, outstandingDebt). null nếu 0. */
        BigDecimal debtOffsetAmount,
        /** Phần KTX phải chi trả sinh viên sau cấn trừ = max(0, refundAmount - outstandingDebt) — cần chứng từ khi > 0.
         * null nếu 0. */
        BigDecimal refundPayoutAmount,
        /** Nợ sinh viên còn phải nộp sau cấn trừ = max(0, outstandingDebt - refundAmount). null nếu 0. */
        BigDecimal remainingDebtAfterOffset,
        /** Sinh viên nhận hoàn tiền + tài khoản ngân hàng để hiển thị trong modal hoàn tiền (có nút copy số tài khoản). */
        RefundRecipientResponse recipient) {}
