package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.AcademicYearRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.DebtResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.OccupancyResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.RevenueResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.RoomsResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.report.FinanceReportService;
import fit.se.smartdormitorymanagementsystemserver.service.report.OccupancyReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Các màn thống kê của nhân viên và BQL theo năm học. Đọc dữ liệu dùng POST (bộ lọc trong body);
 * lọc chi tiết (học kỳ, tháng, tòa nhà…) thực hiện ở giao diện.
 */
@RestController
@RequestMapping("/management/reports")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAuthority('bao_cao.xem'))")
public class ReportController {
  private final OccupancyReportService occupancy;
  private final FinanceReportService finance;

  /** Tình trạng từng phòng theo học kỳ, kèm số người ở từng tháng. */
  @ReadRateLimit(key = "report.rooms")
  @PostMapping("/rooms")
  public RoomsResponse rooms(@RequestBody(required = false) AcademicYearRequest request) {
    return occupancy.rooms(request);
  }

  /** Công suất theo tòa nhà, loại phòng và tháng của năm học và năm học trước. */
  @ReadRateLimit(key = "report.occupancy")
  @PostMapping("/occupancy")
  public OccupancyResponse occupancy(@RequestBody(required = false) AcademicYearRequest request) {
    return occupancy.occupancy(request);
  }

  /** Các khoản đã thu của năm học và năm học trước. */
  @ReadRateLimit(key = "report.revenue")
  @PostMapping("/revenue")
  public RevenueResponse revenue(@RequestBody(required = false) AcademicYearRequest request) {
    return finance.revenue(request);
  }

  /** Các khoản phải thu phát sinh trong năm học. */
  @ReadRateLimit(key = "report.debts")
  @PostMapping("/debts")
  public DebtResponse debts(@RequestBody(required = false) AcademicYearRequest request) {
    return finance.debts(request);
  }
}
