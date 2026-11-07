package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.Charge;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.ChargeLine;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Tách tiền điện và tiền nước của hóa đơn từ ảnh chụp giá lúc phát hành ({@code pricingSnapshot}):
 * sản lượng, thành tiền và tiền từng bậc giá của mỗi loại. Hóa đơn không có ảnh chụp (quyết toán cuối
 * phòng) trả về danh sách rỗng.
 */
@Component
@RequiredArgsConstructor
public class RoomUtilityChargeReader {
  /** Mã loại điện. */
  public static final String ELECTRICITY = "ELECTRICITY";

  /** Mã loại nước. */
  public static final String WATER = "WATER";

  private final ObjectMapper mapper;

  /** Tiền điện rồi tiền nước của hóa đơn; loại nào không có trong ảnh chụp thì bỏ qua. */
  public List<Charge> read(String pricingSnapshot) {
    JsonNode snapshot = parse(pricingSnapshot);
    var charges = new ArrayList<Charge>();
    add(charges, ELECTRICITY, "kWh", snapshot.path("electricity"));
    add(charges, WATER, "m³", snapshot.path("water"));
    return charges;
  }

  /** Thêm một loại nếu ảnh chụp có thành tiền của loại đó. */
  private void add(List<Charge> charges, String commodity, String unit, JsonNode node) {
    BigDecimal amount = decimal(node.path("estimatedCost"));
    if (amount == null) return;
    var lines = new ArrayList<ChargeLine>();
    for (JsonNode line : node.path("lines"))
      lines.add(
          new ChargeLine(
              decimal(line.path("from")),
              decimal(line.path("to")),
              decimal(line.path("quantity")),
              decimal(line.path("unitPrice")),
              decimal(line.path("amount"))));
    charges.add(new Charge(commodity, unit, decimal(node.path("consumption")), amount, lines));
  }

  /** Đọc JSON; rỗng hoặc lỗi thì đối tượng rỗng. */
  private JsonNode parse(String snapshot) {
    if (snapshot == null || snapshot.isBlank()) return mapper.createObjectNode();
    try {
      return mapper.readTree(snapshot);
    } catch (RuntimeException e) {
      return mapper.createObjectNode();
    }
  }

  /** Số thập phân từ nút JSON; không có hoặc sai thì null. */
  private static BigDecimal decimal(JsonNode node) {
    if (node == null || node.isMissingNode() || node.isNull()) return null;
    if (node.isNumber()) return node.decimalValue();
    try {
      return new BigDecimal(node.asText());
    } catch (NumberFormatException e) {
      return null;
    }
  }
}
