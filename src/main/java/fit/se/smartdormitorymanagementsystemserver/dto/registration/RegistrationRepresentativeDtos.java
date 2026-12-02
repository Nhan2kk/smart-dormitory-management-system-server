package fit.se.smartdormitorymanagementsystemserver.dto.registration;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Các DTO của màn hình chọn trưởng phòng. */
public final class RegistrationRepresentativeDtos {
  /** Lớp gom DTO, không tạo đối tượng. */
  private RegistrationRepresentativeDtos() {}

  /** Một giá trị trong ô lọc. */
  public record Option(String value, String label) {}

  /** Giá trị cho ô lọc đợt đăng ký và phòng. */
  public record FilterOptions(List<Option> campaigns, List<Option> rooms) {}

  /** Bộ lọc danh sách phòng chọn trưởng phòng. */
  public record Search(
      @Min(0) int page,
      @Min(1) @Max(100) int size,
      String studentName,
      String campaign,
      String room,
      String sortBy,
      String sortDirection) {}

  /** Một phòng kèm thành viên và trưởng phòng hiện tại. */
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
      LocalDate stayStartDate,
      LocalDate stayEndDate,
      BigDecimal billedMonths,
      BigDecimal totalMonths,
      /** Tới ngày bắt đầu ở nhưng giường còn người cũ. */
      boolean bedHandoverPending) {}
}
