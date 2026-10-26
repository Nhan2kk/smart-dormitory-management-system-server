package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityViolation;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomUtilityViolationRepository extends JpaRepository<RoomUtilityViolation, String> {
  List<RoomUtilityViolation> findAllByOrderByCreatedAtDesc();

  List<RoomUtilityViolation> findByRoom_IdOrderByCreatedAtDesc(String roomId);

  List<RoomUtilityViolation> findByStudent_IdOrderByCreatedAtDesc(String studentId);

  List<RoomUtilityViolation> findByBill_Id(String billId);

  /** Các lỗi của một sinh viên ghi từ mốc {@code after}; dùng để đếm tái phạm. */
  List<RoomUtilityViolation> findByStudent_IdAndCreatedAtAfter(String studentId, Instant after);
}
