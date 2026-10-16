package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityReport;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomUtilityReportRepository extends JpaRepository<RoomUtilityReport, String> {
  List<RoomUtilityReport> findByBillIdOrderByCreatedAtAsc(String billId);

  boolean existsByBillIdAndReporterId(String billId, String reporterId);
}
