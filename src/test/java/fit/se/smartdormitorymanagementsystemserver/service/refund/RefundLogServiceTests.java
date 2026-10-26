package fit.se.smartdormitorymanagementsystemserver.service.refund;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.dto.refund.RefundLogDtos.Search;
import fit.se.smartdormitorymanagementsystemserver.enums.RefundSource;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.service.AttachmentService;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Ghi và tìm kiếm nhật ký hoàn tiền. */
@ExtendWith(MockitoExtension.class)
class RefundLogServiceTests {
  @Mock RefundLogRepository logs;
  @Mock StudentRepository students;
  @Mock AttachmentService attachments;
  RefundLogService service;
  User admin;

  @BeforeEach
  void setup() {
    service = new RefundLogService(EntityReferenceFixtures.resolver(), logs, students, attachments);
    admin = new User();
    admin.setId("admin-id");
    admin.setUsername("admin");
    admin.setFullName("Quản trị viên");
    admin.setRole(UserRole.ADMIN);
    var student = new Student();
    student.setId("s1");
    student.setStudentCode("21012345");
    student.setFullName("Nguyễn Văn A");
    student.setAccountHolder("NGUYEN VAN A");
    student.setAccountNumber("0123456789");
    student.setBankName("Vietcombank");
    lenient().when(students.findById("s1")).thenReturn(Optional.of(student));
    lenient().when(logs.save(any())).thenAnswer(call -> call.getArgument(0));
    lenient().when(logs.findBySourceAndRequestId(any(), any())).thenReturn(Optional.empty());
  }

  private static Room room(String code) {
    var r = new Room();
    r.setCode(code);
    return r;
  }

  private RoomCheckoutRequest checkout() {
    var r = new RoomCheckoutRequest();
    r.setId("checkout-1");
    r.setStudent(EntityReferenceFixtures.reference(Student.class, "s1"));
    r.setRoom(room("A101"));
    r.setDepositRefundAmount(new BigDecimal("1000000"));
    r.setRentRefundAmount(new BigDecimal("1500000"));
    r.setDebtOffsetAmount(new BigDecimal("300000"));
    r.setRefundPayoutAmount(new BigDecimal("2200000"));
    return r;
  }

  @Test
  void checkoutRefundSnapshotsStudentBankActorAndBreakdown() {
    OffsetDateTime at = OffsetDateTime.parse("2026-10-17T03:15:00Z");
    var log =
        service.record(
            RefundEntry.forCheckout(checkout(), List.of("p1", "p2"), " Đã chuyển khoản ", admin, at));
    assertTrue(log.getRefundCode().matches("HT-20261017-[0-9A-F]{6}"));
    assertEquals(RefundSource.ROOM_CHECKOUT, log.getSource());
    assertEquals("A101", log.getRoomCode());
    assertEquals("21012345", log.getStudentCode());
    assertEquals("Nguyễn Văn A", log.getStudentName());
    assertEquals("0123456789", log.getAccountNumber());
    assertEquals("Vietcombank", log.getBankName());
    assertEquals(new BigDecimal("1000000"), log.getDepositAmount());
    assertEquals(new BigDecimal("1500000"), log.getRentAmount());
    assertEquals(new BigDecimal("300000"), log.getDebtOffsetAmount());
    assertEquals(new BigDecimal("2200000"), log.getAmount());
    assertEquals("admin-id", log.refundedById());
    assertEquals("Quản trị viên", log.getRefundedByName());
    assertEquals("p1,p2", log.getProofAttachmentIds());
    assertEquals("Đã chuyển khoản", log.getNote());
  }

  @Test
  void transferRefundRecordsPriceDifferenceAndBothRooms() {
    var r = new RoomTransferRequest();
    r.setId("transfer-1");
    r.setStudent(EntityReferenceFixtures.reference(Student.class, "s1"));
    r.setCurrentRoom(room("A101"));
    r.setDesiredRoom(room("B202"));
    var log =
        service.record(
            RefundEntry.forTransfer(
                r, new BigDecimal("500000"), List.of("p1"), null, admin, OffsetDateTime.now()));
    assertEquals(RefundSource.ROOM_TRANSFER, log.getSource());
    assertEquals("A101", log.getRoomCode());
    assertEquals("B202", log.getTargetRoomCode());
    assertEquals(new BigDecimal("500000"), log.getPriceDifferenceAmount());
    assertEquals(new BigDecimal("500000"), log.getAmount());
    assertNull(log.getDepositAmount());
  }

  @Test
  void oneLogPerRequest() {
    var existing = new RefundLog();
    existing.setRefundCode("HT-20261017-AAAAAA");
    when(logs.findBySourceAndRequestId(RefundSource.ROOM_CHECKOUT, "checkout-1"))
        .thenReturn(Optional.of(existing));
    var log =
        service.record(
            RefundEntry.forCheckout(checkout(), List.of(), null, admin, OffsetDateTime.now()));
    assertSame(existing, log);
    verify(logs, never()).save(any());
  }

  private static RefundLog stored(
      String code, RefundSource source, String refundedAt, String amount, String studentCode) {
    var l = new RefundLog();
    l.setId(code);
    l.setRefundCode(code);
    l.setSource(source);
    l.setRequestId("r-" + code);
    l.setStudent(EntityReferenceFixtures.reference(Student.class, "s"));
    l.setStudentCode(studentCode);
    l.setRefundedAt(OffsetDateTime.parse(refundedAt));
    l.setAmount(new BigDecimal(amount));
    l.setProofAttachmentIds("a,b");
    return l;
  }

  @Test
  void searchFiltersBySourceVietnamDateAndKeywordAndSumsAmount() {
    when(logs.findAllByOrderByRefundedAtDesc())
        .thenReturn(
            List.of(
                // 17/10 00:30 giờ VN (16/10 17:30 UTC) vẫn thuộc ngày 17/10.
                stored("HT-1", RefundSource.ROOM_CHECKOUT, "2026-10-16T17:30:00Z", "2000000", "210001"),
                stored("HT-2", RefundSource.ROOM_TRANSFER, "2026-10-15T03:00:00Z", "500000", "210002"),
                stored("HT-3", RefundSource.ROOM_CHECKOUT, "2026-10-10T03:00:00Z", "700000", "210003")));
    var all = service.search(null);
    assertEquals(3, all.count());
    assertEquals(new BigDecimal("3200000"), all.totalAmount());
    assertEquals(2, all.items().getFirst().proofCount());

    var checkoutsOnly = service.search(new Search(null, RefundSource.ROOM_CHECKOUT, null, null));
    assertEquals(List.of("HT-1", "HT-3"), checkoutsOnly.items().stream().map(i -> i.refundCode()).toList());

    var oct17 =
        service.search(new Search(null, null, LocalDate.parse("2026-10-17"), LocalDate.parse("2026-10-17")));
    assertEquals(List.of("HT-1"), oct17.items().stream().map(i -> i.refundCode()).toList());

    var byStudent = service.search(new Search(" 210002 ", null, null, null));
    assertEquals(new BigDecimal("500000"), byStudent.totalAmount());
  }
}
