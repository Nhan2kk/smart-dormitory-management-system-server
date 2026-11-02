package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

import java.math.BigDecimal;

/** Một khoản thu phát sinh khi trả phòng (bồi thường...). */
public record RoomCheckoutExtraChargeItem(String title, String relatedAsset, BigDecimal amount, String note) {}
