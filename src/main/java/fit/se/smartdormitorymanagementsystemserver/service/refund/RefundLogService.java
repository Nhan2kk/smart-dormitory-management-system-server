package fit.se.smartdormitorymanagementsystemserver.service.refund;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.refund.RefundLogDtos.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RefundLog;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.RefundLogRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.service.AttachmentService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nhật ký hoàn tiền: ghi một dòng mỗi lần BQL xác nhận đã hoàn tiền cho sinh viên, tra cứu và xem
 * chi tiết cho admin. Dữ liệu sinh viên, tài khoản nhận và người hoàn được chụp lại lúc ghi.
 */
@Service
@Transactional
public class RefundLogService {
    private final EntityReferenceResolver references;
  /** Ngày giờ theo giờ Việt Nam. */
  public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private static final DateTimeFormatter CODE_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

  private final RefundLogRepository logs;
  private final StudentRepository students;
  private final AttachmentService attachments;

  /** Tạo dịch vụ nhật ký hoàn tiền. */
  public RefundLogService(EntityReferenceResolver references,
      RefundLogRepository logs,
      StudentRepository students,
      AttachmentService attachments) {
        this.references = references;
    this.logs = logs;
    this.students = students;
    this.attachments = attachments;
  }

  /** Ghi nhật ký cho một lần hoàn tiền. Mỗi yêu cầu chỉ ghi một lần: đã có thì trả về dòng cũ. */
  public RefundLog record(RefundEntry entry) {
    var existing = logs.findBySourceAndRequestId(entry.source(), entry.requestId());
    if (existing.isPresent()) return existing.get();
    var log = new RefundLog();
    log.setId(UUID.randomUUID().toString());
    log.setRefundCode(newCode(entry.refundedAt()));
    log.setSource(entry.source());
    log.setRequestId(entry.requestId());
    log.setRoomCode(entry.roomCode());
    log.setTargetRoomCode(entry.targetRoomCode());
    log.setStudent(references.student(entry.studentId()));
    Student student = students.findById(entry.studentId()).orElse(null);
    if (student != null) {
      log.setStudentCode(student.getStudentCode());
      log.setStudentName(student.getFullName());
      log.setAccountHolder(student.getAccountHolder());
      log.setAccountNumber(student.getAccountNumber());
      log.setBankName(student.getBankName());
      log.setBankBranch(student.getBankBranch());
    }
    log.setDepositAmount(entry.depositAmount());
    log.setRentAmount(entry.rentAmount());
    log.setPriceDifferenceAmount(entry.priceDifferenceAmount());
    log.setDebtOffsetAmount(entry.debtOffsetAmount());
    log.setAmount(entry.amount() == null ? BigDecimal.ZERO : entry.amount());
    log.setRefundedAt(entry.refundedAt());
    User actor = entry.actor();
    if (actor != null) {
      log.setRefundedBy(references.user(actor.getId()));
      log.setRefundedByUsername(actor.getUsername());
      log.setRefundedByName(actor.getFullName());
    }
    var proofs = entry.proofAttachmentIds() == null ? List.<String>of() : entry.proofAttachmentIds();
    log.setProofAttachmentIds(String.join(",", proofs));
    log.setNote(entry.note() == null || entry.note().isBlank() ? null : entry.note().trim());
    log.setCreatedAt(OffsetDateTime.now(ZoneOffset.UTC));
    return logs.save(log);
  }

  /** Tìm nhật ký theo bộ lọc, mới nhất trước, kèm tổng số lần và tổng tiền đã chi. */
  @Transactional(readOnly = true)
  public SearchResult search(Search req) {
    var keyword =
        req == null || req.keyword() == null ? "" : req.keyword().trim().toLowerCase(Locale.ROOT);
    var items =
        logs.findAllByOrderByRefundedAtDesc().stream()
            .filter(l -> req == null || req.source() == null || l.getSource() == req.source())
            .filter(l -> req == null || req.fromDate() == null || !localDate(l).isBefore(req.fromDate()))
            .filter(l -> req == null || req.toDate() == null || !localDate(l).isAfter(req.toDate()))
            .filter(l -> keyword.isEmpty() || matches(l, keyword))
            .map(RefundLogService::item)
            .toList();
    var total = items.stream().map(Item::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    return new SearchResult(items, items.size(), total);
  }

  /** Chi tiết một lần hoàn tiền kèm tệp minh chứng. */
  @Transactional(readOnly = true)
  public Detail detail(String id) {
    var log =
        logs.findById(id)
            .orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy nhật ký hoàn tiền"));
    return new Detail(item(log), attachments.resolveSummaries(proofIds(log)));
  }

  /** Mã dễ đọc HT-yyyyMMdd-XXXXXX (6 ký tự ngẫu nhiên), không trùng. */
  private String newCode(OffsetDateTime refundedAt) {
    String day = refundedAt.atZoneSameInstant(ZONE).format(CODE_DATE);
    String code;
    do {
      code =
          "HT-"
              + day
              + "-"
              + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
    } while (logs.existsByRefundCode(code));
    return code;
  }

  /** Ngày hoàn tiền theo giờ Việt Nam. */
  private static LocalDate localDate(RefundLog log) {
    return log.getRefundedAt().atZoneSameInstant(ZONE).toLocalDate();
  }

  /** Bản ghi có chứa từ khóa (sinh viên, mã, phòng, ghi chú). */
  private static boolean matches(RefundLog l, String keyword) {
    return Stream.of(
            l.getRefundCode(),
            l.getStudentCode(),
            l.getStudentName(),
            l.getRoomCode(),
            l.getTargetRoomCode(),
            l.getAccountNumber(),
            l.getRefundedByName(),
            l.getRefundedByUsername())
        .filter(Objects::nonNull)
        .anyMatch(v -> v.toLowerCase(Locale.ROOT).contains(keyword));
  }

  /** Id các tệp minh chứng hoàn tiền. */
  private static List<String> proofIds(RefundLog log) {
    if (log.getProofAttachmentIds() == null || log.getProofAttachmentIds().isBlank()) return List.of();
    return Arrays.stream(log.getProofAttachmentIds().split(",")).filter(s -> !s.isBlank()).toList();
  }

  /** Một dòng nhật ký hoàn tiền trả về. */
  private static Item item(RefundLog l) {
    return new Item(
        l.getId(),
        l.getRefundCode(),
        l.getSource(),
        l.getRequestId(),
        l.getRoomCode(),
        l.getTargetRoomCode(),
        l.studentId(),
        l.getStudentCode(),
        l.getStudentName(),
        l.getAccountHolder(),
        l.getAccountNumber(),
        l.getBankName(),
        l.getBankBranch(),
        l.getDepositAmount(),
        l.getRentAmount(),
        l.getPriceDifferenceAmount(),
        l.getDebtOffsetAmount(),
        l.getAmount(),
        l.getRefundedAt(),
        l.getRefundedByUsername(),
        l.getRefundedByName(),
        proofIds(l).size(),
        l.getNote());
  }
}
