package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityViolation;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

/** Truy cập dữ liệu lỗi vi phạm đóng tiền điện nước (PostgreSQL). */
public interface RoomUtilityViolationRepository extends JpaRepository<RoomUtilityViolation, String> {
  /** Các bản ghi theo , sắp theo createdAt giảm dần. */
  @EntityGraph(attributePaths = "bill")
  List<RoomUtilityViolation> findAllByOrderByCreatedAtDesc();

  /** Các bản ghi theo room.id, sắp theo createdAt giảm dần. */
  @EntityGraph(attributePaths = "bill")
  List<RoomUtilityViolation> findByBill_Room_IdOrderByCreatedAtDesc(String roomId);

  /** Các bản ghi theo student.id, sắp theo createdAt giảm dần. */
  @EntityGraph(attributePaths = "bill")
  List<RoomUtilityViolation> findByStudent_IdOrderByCreatedAtDesc(String studentId);

  /** Các bản ghi theo bill.id. */
  @EntityGraph(attributePaths = "bill")
  List<RoomUtilityViolation> findByBill_Id(String billId);

  /** Các lỗi của một sinh viên ghi từ mốc {@code after}; dùng để đếm tái phạm. */
  @EntityGraph(attributePaths = "bill")
  List<RoomUtilityViolation> findByStudent_IdAndCreatedAtAfter(String studentId, Instant after);
  @Override
  @EntityGraph(attributePaths = "bill")
  Optional<RoomUtilityViolation> findById(String id);
}
