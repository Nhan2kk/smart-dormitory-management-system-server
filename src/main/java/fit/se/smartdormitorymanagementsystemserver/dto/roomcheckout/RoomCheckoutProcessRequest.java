package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

import java.util.List;

public record RoomCheckoutProcessRequest(String note, List<RoomCheckoutExtraChargeItem> extraCharges) {}
