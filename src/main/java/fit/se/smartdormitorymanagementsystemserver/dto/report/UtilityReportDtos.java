package fit.se.smartdormitorymanagementsystemserver.dto.report;

import java.math.BigDecimal;
import java.util.List;

/** DTO thống kê điện nước theo hóa đơn điện nước phòng đã phát hành. */
public final class UtilityReportDtos {
  /** Lớp gom DTO, không tạo đối tượng. */
  private UtilityReportDtos() {}

  /** Năm cần thống kê (giờ Việt Nam). Bỏ trống thì lấy năm hiện tại. */
  public record Request(Integer year) {}

  /**
   * Một hóa đơn điện nước của phòng. Kỳ được xếp vào tháng của mốc chốt cuối kỳ. Chỉ số đầu/cuối có
   * thể null với hóa đơn quyết toán không phát sinh tiêu thụ.
   */
  public record Row(
      String id,
      String roomId,
      int month,
      int year,
      String building,
      String floor,
      String room,
      BigDecimal previousElectricity,
      BigDecimal currentElectricity,
      BigDecimal previousWater,
      BigDecimal currentWater,
      BigDecimal electricityKwh,
      BigDecimal waterM3,
      /** Điện tiêu thụ ở kỳ liền trước của phòng; null khi không có kỳ trước. */
      BigDecimal previousPeriodElectricityKwh,
      BigDecimal electricityCost,
      BigDecimal waterCost,
      BigDecimal serviceFee,
      BigDecimal amount,
      /** paid | unpaid | overdue. */
      String paymentStatus,
      boolean finalSettlement) {}

  /** Báo cáo điện nước theo năm. */
  public record Response(int year, List<Integer> availableYears, List<Row> rows) {}
}
