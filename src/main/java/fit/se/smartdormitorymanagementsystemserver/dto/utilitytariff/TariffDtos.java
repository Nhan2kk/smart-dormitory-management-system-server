package fit.se.smartdormitorymanagementsystemserver.dto.utilitytariff;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Các DTO của biểu giá điện nước. */
public final class TariffDtos {
    /** Lớp gom DTO, không tạo đối tượng. */
    private TariffDtos() {}
    /** Một bậc giá: từ (gồm), đến (không gồm), đơn giá. */
    public record Tier(BigDecimal lowerInclusive, BigDecimal upperExclusive, BigDecimal unitPrice) {}
    /** Bộ lọc biểu giá (loại, trạng thái, ngày hiệu lực, phân trang). */
    public record Search(String commodity, String status, LocalDate at, Integer page, Integer size) {}
    /** Phiên bản biểu giá mới: loại, cách tính, ngày hiệu lực, các bậc. */
    public record Create(String commodity, String pricingMode, LocalDate effectiveFrom, List<Tier> tiers) {}
    /** Tính thử tiền cho một sản lượng. */
    public record Preview(String tariffId, BigDecimal consumption, LocalDate calculationDate,
                          String pricingMode, List<Tier> tiers) {}
    /** Một phiên bản biểu giá. */
    public record Tariff(String id, String commodity, String pricingMode, LocalDate effectiveFrom,
                         LocalDate effectiveTo, String status, long version, List<Tier> tiers,
                         String createdBy, OffsetDateTime createdAt) {}
    /** Kết quả tính tiền: sản lượng, thành tiền, chi tiết từng bậc. */
    public record Calculation(BigDecimal consumption, BigDecimal estimatedCost, String priceStatus,
                              String tariffVersionId, List<Line> lines) {}
    /** Tiền của một bậc giá trong kết quả tính. */
    public record Line(BigDecimal from, BigDecimal to, BigDecimal quantity, BigDecimal unitPrice, BigDecimal amount) {}
}
