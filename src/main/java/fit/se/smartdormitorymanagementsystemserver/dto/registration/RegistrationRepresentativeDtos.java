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

  /** Một đợt trong ô lọc, kèm kỳ lưu trú để lọc đợt theo kỳ đã chọn (null với đợt chưa gắn kỳ). */
  public record CampaignOption(String value, String label, String stayTermId) {}

  /**
   * Giá trị cho ô lọc kỳ lưu trú, đợt đăng ký và phòng. {@code defaultStayTerm}: kỳ chọn sẵn khi mở màn hình (kỳ
   * đang diễn ra, không có thì kỳ đã qua gần nhất; null nếu chưa có kỳ nào). {@code defaultCampaign}: đợt chọn sẵn
   * (đợt đang mở, không có thì đợt đã kết thúc gần nhất; null nếu chưa có đợt nào kết thúc).
   */
  public record FilterOptions(
      List<CampaignOption> campaigns,
      List<Option> rooms,
      List<Option> stayTerms,
      String defaultStayTerm,
      String defaultCampaign,
      List<Option> buildings) {}

  /** Số đơn theo trạng thái (khóa viết thường, vd "pending_payment") với bộ lọc hiện tại, bỏ qua lọc trạng thái. */
  public record Stats(long total, java.util.Map<String, Long> byStatus) {}

  /** Bộ lọc danh sách phòng chọn trưởng phòng. */
  public record Search(
      @Min(0) int page,
      @Min(1) @Max(100) int size,
      String studentName,
      String campaign,
      String room,
      String sortBy,
      String sortDirection,
      /** Id kỳ lưu trú; trống = mọi kỳ. */
      String stayTerm,
      /** Trạng thái đơn viết thường (vd "approved"); trống = mọi trạng thái. */
      String status,
      /** Id tòa; trống = mọi tòa. */
      String building) {}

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
      boolean bedHandoverPending,
      /** Tên kỳ lưu trú của đợt (null với đợt chưa gắn kỳ). */
      String stayTermName) {}
}
