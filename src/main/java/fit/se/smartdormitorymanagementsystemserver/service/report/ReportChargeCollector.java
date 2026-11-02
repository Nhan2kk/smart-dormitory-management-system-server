package fit.se.smartdormitorymanagementsystemserver.service.report;

import fit.se.smartdormitorymanagementsystemserver.enums.PaymentLedgerStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityBillRepository;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.PaymentLedgerEntry;
import fit.se.smartdormitorymanagementsystemserver.service.payment.ledger.PaymentLedgerSource;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityDirectory;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Gom mọi khoản thu của hệ thống về {@link ReportCharge}: các nguồn của sổ thanh toán (phí đăng ký,
 * hoá đơn phát sinh) và hoá đơn điện nước phòng (người đứng tên là trưởng phòng của kỳ).
 */
@Component
public class ReportChargeCollector {
  private final List<PaymentLedgerSource> ledgerSources;
  private final RoomUtilityBillRepository utilityBills;
  private final RoomRepository rooms;
  private final RoomUtilityDirectory directory;

  /** Tạo bộ gom khoản thu từ sổ thu và hóa đơn điện nước. */
  public ReportChargeCollector(
      List<PaymentLedgerSource> ledgerSources,
      RoomUtilityBillRepository utilityBills,
      RoomRepository rooms,
      RoomUtilityDirectory directory) {
    this.ledgerSources = ledgerSources;
    this.utilityBills = utilityBills;
    this.rooms = rooms;
    this.directory = directory;
  }

  /** Mọi khoản thu (lệ phí, hóa đơn, điện nước) dạng thống nhất cho báo cáo. */
  public List<ReportCharge> collect() {
    List<ReportCharge> charges = new ArrayList<>();
    ledgerSources.stream()
        .flatMap(source -> source.load().stream())
        .map(ReportChargeCollector::fromLedger)
        .forEach(charges::add);
    charges.addAll(fromUtilityBills());
    return charges;
  }

  /** Khoản thu từ một dòng sổ thu. */
  private static ReportCharge fromLedger(PaymentLedgerEntry entry) {
    return new ReportCharge(
        entry.sourceType() + "-" + entry.id(),
        categoryOf(entry.chargeType()),
        entry.studentCode(),
        entry.studentName(),
        entry.building(),
        entry.room(),
        entry.amount(),
        instant(entry.createdAt()),
        instant(entry.dueDate()),
        null,
        entry.status(),
        instant(entry.paidAt()));
  }

  /** Khoản thu từ các hóa đơn điện nước. */
  private List<ReportCharge> fromUtilityBills() {
    List<RoomUtilityBill> bills = utilityBills.findAll();
    if (bills.isEmpty()) return List.of();
    Map<String, Room> roomById =
        rooms.findAllById(bills.stream().map(RoomUtilityBill::roomId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Room::getId, Function.identity()));
    Map<String, String> names = new HashMap<>();
    Map<String, String> codes = new HashMap<>();
    return bills.stream()
        .filter(b -> b.getAmount() != null && b.getAmount().signum() > 0)
        .map(
            b -> {
              String payer = b.representativeId();
              Room room = roomById.get(b.roomId());
              return new ReportCharge(
                  "UTILITY-" + b.getId(),
                  "utilities",
                  payer == null ? null : codes.computeIfAbsent(payer, directory::studentCode),
                  payer == null ? null : names.computeIfAbsent(payer, directory::name),
                  room == null ? "" : OccupancyReportService.buildingOf(room),
                  b.getRoomCode(),
                  b.getAmount().longValue(),
                  b.getIssuedAt(),
                  b.getDueAt(),
                  b.getDueSoonAt(),
                  utilityStatus(b),
                  b.getPaidAt());
            })
        .toList();
  }

  /** Trạng thái thu của hóa đơn điện nước. */
  private static PaymentLedgerStatus utilityStatus(RoomUtilityBill bill) {
    if (!bill.isUnpaid()) return PaymentLedgerStatus.PAID;
    return RoomUtilityBill.STATUS_OVERDUE.equals(bill.getStatus())
        ? PaymentLedgerStatus.OVERDUE
        : PaymentLedgerStatus.UNPAID;
  }

  /** Phí đăng ký là tiền phòng; chi phí sửa chữa là dịch vụ; quyết toán trả/chuyển phòng là phí phạt. */
  private static String categoryOf(String chargeType) {
    if (chargeType == null) return "services";
    return switch (chargeType) {
      case "registration" -> "room";
      case "checkoutSettlement", "roomTransferSettlement" -> "penalties";
      default -> "services";
    };
  }

  /** Thời điểm; null thì null. */
  private static Instant instant(OffsetDateTime value) {
    return value == null ? null : value.toInstant();
  }
}
