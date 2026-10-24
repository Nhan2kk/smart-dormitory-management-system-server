package fit.se.smartdormitorymanagementsystemserver.dto.registration;

import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;

public final class RegistrationRepresentativeDtos {
  private RegistrationRepresentativeDtos() {}

  public record Option(String value, String label) {}

  public record FilterOptions(java.util.List<Option> campaigns, java.util.List<Option> rooms) {}

  public record Search(
      @Min(0) int page,
      @Min(1) @Max(100) int size,
      String studentName,
      String campaign,
      String room) {}

  public record Row(
      String id,
      String studentId,
      String studentCode,
      String studentName,
      String campaignCode,
      String campaignName,
      String roomId,
      String roomCode,
      String bedCode,
      String status,
      OffsetDateTime createdAt,
      String representativeId,
      String representativeName,
      boolean currentResident,
      /** Kỳ lưu trú của đơn (null với đơn cũ 6/12 tháng). */
      java.time.LocalDate stayStartDate,
      java.time.LocalDate stayEndDate,
      java.math.BigDecimal billedMonths,
      java.math.BigDecimal totalMonths,
      /** Tới ngày bắt đầu ở nhưng giường còn người cũ. */
      boolean bedHandoverPending) {}
}
