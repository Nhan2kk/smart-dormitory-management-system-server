package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityScheduleService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Cấu hình lịch chốt, hạn đóng và các mốc xử lý khi chậm đóng điện nước. */
@RestController
@RequestMapping("/management/utility-tariffs/billing-schedule")
@RequiredArgsConstructor
@PreAuthorize(
    "(hasRole('ADMIN') or hasRole('EMPLOYEE')) and (hasRole('ADMIN') or"
        + " hasAnyAuthority('gia_dien_nuoc.xem', 'gia_dien_nuoc.quan_ly'))")
/** API cấu hình lịch chốt điện nước (ngày, giờ chốt, hạn đóng, tự phát hành). */
public class RoomUtilityScheduleController {
  private final RoomUtilityScheduleService service;

  /** Lịch sử các phiên bản cấu hình, mới nhất trước. */
  @ReadRateLimit(key = "roomUtilitySchedule.search")
  @PostMapping("/search")
  public List<Schedule> search() {
    return service.schedules();
  }

  /** Lưu một phiên bản cấu hình mới (có hiệu lực từ thời điểm tương lai). */
  @PreAuthorize("hasRole('ADMIN') or hasAuthority('gia_dien_nuoc.quan_ly')")
  @PostMapping("/configure")
  public Schedule configure(@Valid @RequestBody ScheduleInput r) {
    return service.configure(r);
  }

  /** Tính thử các mốc của cấu hình đang nhập cho một tháng mẫu. */
  @PostMapping("/preview")
  public SchedulePreview preview(@Valid @RequestBody SchedulePreviewInput r) {
    return service.preview(r);
  }
}
