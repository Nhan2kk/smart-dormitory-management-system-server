package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityReport;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

/** Truy cập dữ liệu phản ánh điện nước giữa thành viên (PostgreSQL). */
public interface RoomUtilityReportRepository extends JpaRepository<RoomUtilityReport, String> {
  /** Các bản ghi theo bill.id, sắp theo createdAt tăng dần. */
  @EntityGraph(attributePaths = "bill")
  List<RoomUtilityReport> findByBill_IdOrderByCreatedAtAsc(String billId);

  /** Báo cáo của nhiều hóa đơn một lần (dựng một trang danh sách), sắp theo createdAt tăng dần. */
  @EntityGraph(attributePaths = "bill")
  List<RoomUtilityReport> findByBill_IdInOrderByCreatedAtAsc(Collection<String> billIds);

  /** Báo cáo (duy nhất) của một người cho một hóa đơn. */
  @EntityGraph(attributePaths = "bill")
  Optional<RoomUtilityReport> findByBill_IdAndReporter_Id(String billId, String reporterId);

  /** Tất cả báo cáo, mới nhất trước; BQL lọc theo trạng thái ở tầng service. */
  @EntityGraph(attributePaths = "bill")
  List<RoomUtilityReport> findAllByOrderByCreatedAtDesc();
  @Override
  @EntityGraph(attributePaths = "bill")
  Optional<RoomUtilityReport> findById(String id);
}
