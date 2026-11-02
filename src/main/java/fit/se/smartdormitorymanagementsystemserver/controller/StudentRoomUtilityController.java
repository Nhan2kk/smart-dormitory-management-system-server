package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.payment.BillPaymentQrResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.RoomUtilityService;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityReportService;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityScheduleService;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityViolationService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * API điện nước phòng cho sinh viên. Quy ước: đọc dữ liệu dùng POST, đổi trạng thái dùng PATCH; không
 * dùng GET.
 */
@RestController
@RequestMapping("/student/room-utilities")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
public class StudentRoomUtilityController {
  private final RoomUtilityService service;
  private final RoomUtilityReportService reports;
  private final RoomUtilityViolationService violations;
  private final RoomUtilityScheduleService schedules;

  /** Tài khoản điện nước phòng của sinh viên (đại diện, công nợ, kỳ gần nhất). */
  @PostMapping("/mine")
  public Account mine() {
    return service.mine();
  }

  /** Trạng thái thanh toán hóa đơn điện nước. */
  @PostMapping("/payment-status")
  public PaymentStatus status(@Valid @RequestBody Id r) {
    return service.paymentStatus(r.id());
  }

  /** Hóa đơn điện nước của phòng sinh viên. */
  @ReadRateLimit(key = "studentRoomUtility.search")
  @PostMapping("/search")
  public List<Bill> search(@RequestBody Search r) {
    return service.search(r);
  }

  /** Tài khoản điện nước của phòng sinh viên đang ở. */
  @PostMapping("/detail")
  public Account detail(@Valid @RequestBody RoomId r) {
    return service.detail(r.roomId());
  }

  /** Lịch sử bàn giao người đại diện của phòng. */
  @ReadRateLimit(key = "studentRoomUtility.history")
  @PostMapping("/history")
  public List<Handover> history(@Valid @RequestBody RoomId r) {
    return service.history(r.roomId());
  }

  /** Đề nghị chuyển vai trò đại diện cho bạn cùng phòng. */
  @PostMapping("/propose")
  public Account propose(@Valid @RequestBody Assignment r) {
    return service.propose(r);
  }

  /** Đồng ý nhận vai trò đại diện được đề nghị. */
  @PostMapping("/accept")
  public Account accept(@Valid @RequestBody RoomId r) {
    return service.respond(r.roomId(), true);
  }

  /** Hủy đề nghị bàn giao đại diện đã gửi. */
  @PostMapping("/cancel")
  public Account cancel(@Valid @RequestBody RoomId r) {
    return service.cancelHandover(r.roomId());
  }

  /** Từ chối nhận vai trò đại diện. */
  @PostMapping("/reject")
  public Account reject(@Valid @RequestBody RoomId r) {
    return service.respond(r.roomId(), false);
  }

  /** Tạo mã QR thanh toán hóa đơn điện nước (đại diện, hoặc mọi thành viên khi quá hạn). */
  @PostMapping("/payment")
  public BillPaymentQrResponse payment(@Valid @RequestBody Id r) {
    return service.payment(r.id());
  }

  /** Quy định đóng điện nước đang áp dụng và các mốc ví dụ của kỳ hiện tại. */
  @PostMapping("/policy")
  public PolicyView policy() {
    return schedules.policy();
  }

  /** Báo một người trong phòng (trưởng phòng hoặc thành viên) khi hóa đơn quá hạn, trước hết ân hạn. */
  @PostMapping("/report")
  public Report report(@Valid @RequestBody ReportInput r) {
    return reports.submit(r);
  }

  /** Rút báo cáo khi BQL chưa xét. */
  @PatchMapping("/report/withdraw")
  public Report withdraw(@Valid @RequestBody Id r) {
    return reports.withdraw(r.id());
  }

  /** Báo cáo mình đã gửi và báo cáo về mình của một hóa đơn. */
  @ReadRateLimit(key = "studentRoomUtility.reports")
  @PostMapping("/reports")
  public List<Report> reports(@Valid @RequestBody Id r) {
    return reports.forBill(r.id());
  }

  /** Các lỗi vi phạm nội quy tài chính của chính sinh viên. */
  @ReadRateLimit(key = "studentRoomUtility.violations")
  @PostMapping("/violations")
  public List<Violation> violations() {
    return violations.mine();
  }
}
