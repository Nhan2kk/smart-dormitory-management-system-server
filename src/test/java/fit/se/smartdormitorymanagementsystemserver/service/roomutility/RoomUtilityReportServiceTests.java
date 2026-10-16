package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.enums.*;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityReport;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Báo cáo tách trách nhiệm: ai gửi, báo ai, hạn gửi, rút, BQL xét, giấu tên người báo. */
class RoomUtilityReportServiceTests extends RoomUtilityTestBase {
  private static final String CONTENT = "Trưởng phòng đã thu 125.000 đ mỗi người từ ngày 01/11";

  @BeforeEach
  void overdueBill() {
    // Hạn 23:59 10/11, hết ân hạn 23:59 15/11. Hiện tại 12/11: đang trong ân hạn.
    withMilestones(vn("2026-11-10T23:59"), RoomUtilityPolicy.DEFAULT).setStatus("OVERDUE");
    clock.fixAt(vn("2026-11-12T10:00"));
    loginStudent("s2");
  }

  private RoomUtilityReport savedReport() {
    var capture = ArgumentCaptor.forClass(RoomUtilityReport.class);
    verify(reports, atLeastOnce()).save(capture.capture());
    return capture.getValue();
  }

  @Test
  void memberReportsRepresentativeAndTypeIsDerived() {
    var dto = reportService.submit(new ReportInput("bill", "s1", CONTENT));
    var r = savedReport();
    assertEquals("s2", r.getReporterId());
    assertEquals("s1", r.getAccusedStudentId());
    assertEquals(UtilityReportType.REPRESENTATIVE_COLLECTED, r.getType());
    assertEquals(UtilityReportStatus.PENDING, r.getStatus());
    assertTrue(dto.mine());
    assertTrue(sentEvents().stream().anyMatch(id -> id.contains(":STAFF_REPORT:s2:")));
    // Người bị báo được báo nhưng thông báo không nêu tên người báo.
    var toAccused =
        sentEvents().stream().filter(id -> id.contains(":REPORTED:s1:")).findFirst().orElseThrow();
    assertFalse(sent(toAccused.substring(toAccused.indexOf(":REPORTED"))).getContent().contains("s2"));
  }

  @Test
  void representativeMayReportMemberWhoDidNotContribute() {
    loginStudent("s1");
    reportService.submit(new ReportInput("bill", "s2", CONTENT));
    assertEquals(UtilityReportType.MEMBER_NOT_CONTRIBUTED, savedReport().getType());
  }

  @Test
  void cannotReportYourselfOrOutsider() {
    assertThrows(ApiException.class, () -> reportService.submit(new ReportInput("bill", "s2", CONTENT)));
    assertThrows(
        ApiException.class, () -> reportService.submit(new ReportInput("bill", "outsider", CONTENT)));
    loginStudent("outsider");
    assertThrows(ApiException.class, () -> reportService.submit(new ReportInput("bill", "s1", CONTENT)));
    verify(reports, never()).save(any());
  }

  @Test
  void reportWindowIsFromDueUntilGraceEnd() {
    clock.fixAt(vn("2026-11-10T20:00"));
    assertThrows(ApiException.class, () -> reportService.submit(new ReportInput("bill", "s1", CONTENT)));
    clock.fixAt(vn("2026-11-15T23:59"));
    assertThrows(ApiException.class, () -> reportService.submit(new ReportInput("bill", "s1", CONTENT)));
    verify(reports, never()).save(any());
  }

  @Test
  void onlyOneActiveReportPerMemberButMayResubmitAfterWithdrawing() {
    var existing = report("s2", "s1", UtilityReportStatus.PENDING);
    when(reports.findByBillIdAndReporterId("bill", "s2")).thenReturn(Optional.of(existing));
    when(reports.findById(existing.getId())).thenReturn(Optional.of(existing));
    assertThrows(ApiException.class, () -> reportService.submit(new ReportInput("bill", "s1", CONTENT)));

    var withdrawn = reportService.withdraw(existing.getId());
    assertEquals(UtilityReportStatus.WITHDRAWN, withdrawn.status());

    reportService.submit(new ReportInput("bill", "s1", CONTENT));
    assertEquals(existing.getId(), savedReport().getId());
    assertEquals(UtilityReportStatus.PENDING, existing.getStatus());
  }

  @Test
  void onlyReporterMayWithdrawAndOnlyWhilePending() {
    var r = report("s2", "s1", UtilityReportStatus.PENDING);
    when(reports.findById(r.getId())).thenReturn(Optional.of(r));
    loginStudent("s1");
    assertThrows(ApiException.class, () -> reportService.withdraw(r.getId()));
    loginStudent("s2");
    r.setStatus(UtilityReportStatus.ACCEPTED);
    assertThrows(ApiException.class, () -> reportService.withdraw(r.getId()));
  }

  @Test
  void staffReviewNeedsValidDecisionAndPendingReport() {
    var r = report("s2", "s1", UtilityReportStatus.PENDING);
    when(reports.findById(r.getId())).thenReturn(Optional.of(r));
    loginStaff();
    assertThrows(
        ApiException.class,
        () -> reportService.review(new ReportReview(r.getId(), UtilityReportStatus.WITHDRAWN, "Không hợp lệ")));
    var dto = reportService.review(new ReportReview(r.getId(), UtilityReportStatus.REJECTED, "Không có bằng chứng"));
    assertEquals(UtilityReportStatus.REJECTED, dto.status());
    assertEquals("Không có bằng chứng", r.getReviewNote());
    assertEquals("staff", r.getReviewedBy());
    assertTrue(sentEvents().stream().anyMatch(id -> id.contains(":REPORT_REVIEWED:")));
    assertThrows(
        ApiException.class,
        () -> reportService.review(new ReportReview(r.getId(), UtilityReportStatus.ACCEPTED, "Đổi ý")));
  }

  @Test
  void studentCannotReview() {
    var r = report("s2", "s1", UtilityReportStatus.PENDING);
    lenient().when(reports.findById(r.getId())).thenReturn(Optional.of(r));
    assertThrows(
        ApiException.class,
        () -> reportService.review(new ReportReview(r.getId(), UtilityReportStatus.ACCEPTED, "Tự duyệt")));
  }

  @Test
  void accusedSeesReportAboutThemWithoutReporterName() {
    var aboutS1 = report("s2", "s1", UtilityReportStatus.PENDING);
    when(reports.findByBillIdOrderByCreatedAtAsc("bill")).thenReturn(List.of(aboutS1));
    loginStudent("s1");
    var seen = reportService.forBill("bill");
    assertEquals(1, seen.size());
    assertTrue(seen.getFirst().aboutMe());
    assertNull(seen.getFirst().reporterId());
    assertNull(seen.getFirst().reporterName());

    loginStaff();
    assertEquals("s2", reportService.forBill("bill").getFirst().reporterId());
  }
}
