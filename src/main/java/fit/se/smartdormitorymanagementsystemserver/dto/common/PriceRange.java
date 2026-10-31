package fit.se.smartdormitorymanagementsystemserver.dto.common;

import fit.se.smartdormitorymanagementsystemserver.models.Room;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/** Khoảng giá thực tế của các phòng (tòa/tầng không còn lưu giá riêng). */
public record PriceRange(BigDecimal min, BigDecimal max) {
    public static PriceRange of(List<Room> rooms) {
        List<BigDecimal> prices = rooms.stream().map(Room::getPrice).filter(Objects::nonNull).toList();
        return new PriceRange(
                prices.stream().min(BigDecimal::compareTo).orElse(null),
                prices.stream().max(BigDecimal::compareTo).orElse(null));
    }
}
