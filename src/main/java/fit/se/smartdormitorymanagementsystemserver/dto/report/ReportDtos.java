package fit.se.smartdormitorymanagementsystemserver.dto.report;

import java.time.Instant;
import java.util.List;

/**
 * DTO các màn thống kê phòng ở, công suất phòng, doanh thu và công nợ. Năm học có dạng
 * {@code 2025-2026}; học kỳ là {@code semester_1} (tháng 8–12) hoặc {@code semester_2} (tháng 1–7).
 */
public final class ReportDtos {
  /** Lớp gom DTO, không tạo đối tượng. */
  private ReportDtos() {}

  /** Năm học cần thống kê; bỏ trống là năm học hiện tại. */
  public record AcademicYearRequest(String academicYear) {}

  // ── Thống kê phòng ở ──────────────────────────────────────────────────────────────

  /** Số sinh viên đang ở phòng tại cuối một tháng (hoặc hiện tại với tháng đang diễn ra). */
  public record MonthlyOccupants(int year, int month, long occupants) {}

  /**
   * Tình trạng một phòng ở cuối học kỳ (hoặc hiện tại nếu học kỳ đang diễn ra). Trạng thái:
   * occupied | vacant | maintenance.
   */
  public record RoomRow(
      String id,
      String academicYear,
      String semester,
      String building,
      String floor,
      String room,
      String roomType,
      int capacity,
      long occupants,
      String status,
      List<MonthlyOccupants> monthly) {}

  /** Báo cáo phòng theo năm học. */
  public record RoomsResponse(String academicYear, List<String> academicYears, List<RoomRow> rows) {}

  // ── Công suất phòng ───────────────────────────────────────────────────────────────

  /** Công suất theo tòa nhà và loại phòng tại cuối một tháng. */
  public record OccupancyRow(
      String id,
      String academicYear,
      String semester,
      int year,
      int month,
      String building,
      String roomType,
      long totalRooms,
      long totalBeds,
      long occupiedBeds) {}

  /** Báo cáo tỷ lệ lấp đầy theo năm học. */
  public record OccupancyResponse(
      String academicYear,
      String previousAcademicYear,
      List<String> academicYears,
      List<OccupancyRow> rows,
      List<OccupancyRow> previousRows) {}

  // ── Doanh thu ─────────────────────────────────────────────────────────────────────

  /** Một khoản đã thu, xếp theo tháng thanh toán. Loại: room | utilities | services | penalties. */
  public record RevenueRow(
      String id,
      String academicYear,
      String semester,
      int year,
      int month,
      String building,
      String room,
      String category,
      long amount) {}

  /** Báo cáo doanh thu theo năm học. */
  public record RevenueResponse(
      String academicYear,
      String previousAcademicYear,
      List<String> academicYears,
      List<RevenueRow> rows,
      List<RevenueRow> previousRows) {}

  // ── Công nợ ───────────────────────────────────────────────────────────────────────

  /**
   * Một khoản phải thu, xếp theo tháng phát sinh. Trạng thái: overdue (quá hạn) | reminder (sắp tới
   * hạn) | new (mới phát sinh) | paid (đã thu).
   */
  public record DebtRow(
      String id,
      String academicYear,
      String semester,
      int year,
      int month,
      String studentCode,
      String studentName,
      String building,
      String room,
      String category,
      long amount,
      Instant issuedDate,
      Instant dueDate,
      long overdueDays,
      String status) {}

  /** Báo cáo công nợ theo năm học. */
  public record DebtResponse(String academicYear, List<String> academicYears, List<DebtRow> rows) {}
}
