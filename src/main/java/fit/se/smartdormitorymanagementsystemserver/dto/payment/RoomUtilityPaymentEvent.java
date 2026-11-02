package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import java.time.Instant;

/**
 * Đẩy qua /user/queue/room-utility-payments tới mọi thành viên của hóa đơn điện nước phòng khi hóa đơn
 * được thanh toán (SePay hoặc tiền mặt).
 */
public record RoomUtilityPaymentEvent(String billId, String roomId, String billStatus, String paymentMethod,
        Instant paidAt, long amount) {}
