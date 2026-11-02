package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityReport;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu phản ánh điện nước giữa thành viên (PostgreSQL). */
public interface RoomUtilityReportRepository extends JpaRepository<RoomUtilityReport, String> {
  /** Các bản ghi theo bill.id, sắp theo createdAt tăng dần. */
  List<RoomUtilityReport> findByBill_IdOrderByCreatedAtAsc(String billId);

  /** Báo cáo (duy nhất) của một người cho một hóa đơn. */
  Optional<RoomUtilityReport> findByBill_IdAndReporter_Id(String billId, String reporterId);

  /** Tất cả báo cáo, mới nhất trước; BQL lọc theo trạng thái ở tầng service. */
  List<RoomUtilityReport> findAllByOrderByCreatedAtDesc();
}
