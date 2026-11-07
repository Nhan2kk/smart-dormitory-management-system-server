package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.refund.RefundLogDtos.*;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.refund.RefundLogService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Nhật ký hoàn tiền cho admin (cùng quyền với nhật ký hệ thống). Chỉ đọc: dữ liệu được ghi tự động khi
 * BQL xác nhận hoàn tiền ở luồng trả phòng / chuyển phòng. Đọc dữ liệu dùng POST, không dùng GET.
 */
@RestController
@RequestMapping("/management/refund-logs")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('nhat_ky_hoan_tien.xem')")
public class RefundLogController {
  private final RefundLogService service;

  /** Tạo controller dùng service nhật ký hoàn tiền. */
  public RefundLogController(RefundLogService service) {
    this.service = service;
  }

  /** Tìm theo từ khóa, nguồn hoàn tiền, khoảng ngày; kèm tổng số lần và tổng tiền. */
  @ReadRateLimit(key = "refundLog.search")
  @PostMapping("/search")
  public SearchResult search(@RequestBody(required = false) Search request) {
    return service.search(request);
  }

  /** Chi tiết một lần hoàn tiền kèm tệp minh chứng. */
  @PostMapping("/detail")
  public Detail detail(@Valid @RequestBody Id request) {
    return service.detail(request.id());
  }
}
