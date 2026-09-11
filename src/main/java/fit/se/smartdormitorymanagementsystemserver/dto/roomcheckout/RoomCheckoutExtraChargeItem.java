package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

import java.math.BigDecimal;

public record RoomCheckoutExtraChargeItem(String title, String relatedAsset, BigDecimal amount, String note) {}
