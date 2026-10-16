package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.payment.BillPaymentQrResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.service.RoomUtilityService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/student/room-utilities")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STUDENT')")
public class StudentRoomUtilityController {
  private final RoomUtilityService service;

  @PostMapping("/mine")
  public Account mine() {
    return service.mine();
  }

  @PostMapping("/payment-status")
  public PaymentStatus status(@Valid @RequestBody Id r) {
    return service.paymentStatus(r.id());
  }

  @PostMapping("/search")
  public List<Bill> search(@RequestBody Search r) {
    return service.search(r);
  }

  @PostMapping("/detail")
  public Account detail(@Valid @RequestBody RoomId r) {
    return service.detail(r.roomId());
  }

  @PostMapping("/history")
  public List<Handover> history(@Valid @RequestBody RoomId r) {
    return service.history(r.roomId());
  }

  @PostMapping("/propose")
  public Account propose(@Valid @RequestBody Assignment r) {
    return service.propose(r);
  }

  @PostMapping("/accept")
  public Account accept(@Valid @RequestBody RoomId r) {
    return service.respond(r.roomId(), true);
  }

  @PostMapping("/cancel")
  public Account cancel(@Valid @RequestBody RoomId r) {
    return service.cancelHandover(r.roomId());
  }

  @PostMapping("/reject")
  public Account reject(@Valid @RequestBody RoomId r) {
    return service.respond(r.roomId(), false);
  }

  @PostMapping("/payment")
  public BillPaymentQrResponse payment(@Valid @RequestBody Id r) {
    return service.payment(r.id());
  }

  /** Báo trưởng phòng đã thu tiền nhưng chưa đóng (khi hóa đơn đã quá hạn, trước mốc ghi lỗi). */
  @PostMapping("/report")
  public Report report(@Valid @RequestBody ReportInput r) {
    return service.report(r);
  }

  @PostMapping("/reports")
  public List<Report> reports(@Valid @RequestBody Id r) {
    return service.reports(r.id());
  }

  /** Các lỗi vi phạm nội quy tài chính của chính sinh viên. */
  @PostMapping("/violations")
  public List<Violation> violations() {
    return service.myViolations();
  }
}
