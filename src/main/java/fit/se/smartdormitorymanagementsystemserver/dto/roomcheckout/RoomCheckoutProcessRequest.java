package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

import java.util.List;

/** Ghi chú và khoản thu phát sinh khi xử lý trả phòng. */
public record RoomCheckoutProcessRequest(String note, List<RoomCheckoutExtraChargeItem> extraCharges) {}
