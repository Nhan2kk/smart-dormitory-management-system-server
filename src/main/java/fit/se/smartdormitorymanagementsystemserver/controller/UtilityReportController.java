package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.report.UtilityReportDtos.Request;
import fit.se.smartdormitorymanagementsystemserver.dto.report.UtilityReportDtos.Response;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.UtilityReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Thống kê điện nước cho nhân viên và BQL. Đọc dữ liệu dùng POST (bộ lọc trong body). */
@RestController
@RequestMapping("/management/reports/utilities")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAuthority('bao_cao_dien_nuoc.xem'))")
public class UtilityReportController {
  private final UtilityReportService service;

  /** Các kỳ hóa đơn điện nước của mọi phòng trong năm được chọn. */
  @ReadRateLimit(key = "utilityReport.report")
  @PostMapping
  public Response report(@RequestBody(required = false) Request request) {
    return service.report(request);
  }
}
