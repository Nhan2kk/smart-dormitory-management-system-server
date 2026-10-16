package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.service.RoomUtilityService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/management/room-utilities")
@RequiredArgsConstructor
@PreAuthorize(
    "(hasRole('ADMIN') or hasRole('EMPLOYEE')) and (hasRole('ADMIN') or"
        + " hasAuthority('hoa_don.quan_ly') or hasAuthority('iot.quan_ly'))")
public class RoomUtilityManagementController {
  private final RoomUtilityService service;

  @PostMapping("/rooms")
  public List<Account> rooms() {
    return service.roomAccounts();
  }

  @PostMapping("/detail")
  public Account detail(@Valid @RequestBody RoomId r) {
    return service.detail(r.roomId());
  }

  @PostMapping("/assign")
  public Account assign(@Valid @RequestBody Assignment r) {
    return service.assign(r);
  }

  @PostMapping("/confirm-debt")
  public Account confirm(@Valid @RequestBody Confirmation r) {
    return service.confirmDebt(r);
  }

  @PostMapping("/initialize")
  public Account initialize(@Valid @RequestBody Initialize r) {
    return service.initialize(r);
  }

  @PostMapping("/history")
  public List<Handover> history(@Valid @RequestBody RoomId r) {
    return service.history(r.roomId());
  }

  @PostMapping("/preview")
  public Preview preview(@Valid @RequestBody Issue r) {
    return service.preview(r);
  }

  @PostMapping("/issue")
  public Bill issue(@Valid @RequestBody Issue r) {
    return service.issue(r);
  }

  @PostMapping("/search")
  public List<Bill> search(@RequestBody Search r) {
    return service.search(r);
  }

  /** Thu tiền mặt tại văn phòng BQL, kèm số biên lai và chứng từ đã upload qua /attachments. */
  @PostMapping("/cash-payment")
  public Bill cashPayment(@Valid @RequestBody CashPayment r) {
    return service.cashPayment(r);
  }

  @PostMapping("/reports")
  public List<Report> reports(@Valid @RequestBody Id r) {
    return service.reports(r.id());
  }

  @PostMapping("/violations")
  public List<Violation> violations(@RequestBody(required = false) ViolationSearch r) {
    return service.violations(r);
  }
}
