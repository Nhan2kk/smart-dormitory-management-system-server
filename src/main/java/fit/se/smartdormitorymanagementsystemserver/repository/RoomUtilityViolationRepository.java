package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityViolation;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu lỗi vi phạm đóng tiền điện nước (PostgreSQL). */
public interface RoomUtilityViolationRepository extends JpaRepository<RoomUtilityViolation, String> {
  /** Các bản ghi theo , sắp theo createdAt giảm dần. */
  List<RoomUtilityViolation> findAllByOrderByCreatedAtDesc();

  /** Các bản ghi theo room.id, sắp theo createdAt giảm dần. */
  List<RoomUtilityViolation> findByRoom_IdOrderByCreatedAtDesc(String roomId);

  /** Các bản ghi theo student.id, sắp theo createdAt giảm dần. */
  List<RoomUtilityViolation> findByStudent_IdOrderByCreatedAtDesc(String studentId);

  /** Các bản ghi theo bill.id. */
  List<RoomUtilityViolation> findByBill_Id(String billId);

  /** Các lỗi của một sinh viên ghi từ mốc {@code after}; dùng để đếm tái phạm. */
  List<RoomUtilityViolation> findByStudent_IdAndCreatedAtAfter(String studentId, Instant after);
}
