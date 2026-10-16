package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityViolation;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomUtilityViolationRepository extends JpaRepository<RoomUtilityViolation, String> {
  List<RoomUtilityViolation> findAllByOrderByCreatedAtDesc();

  List<RoomUtilityViolation> findByRoomIdOrderByCreatedAtDesc(String roomId);

  List<RoomUtilityViolation> findByStudentIdOrderByCreatedAtDesc(String studentId);

  List<RoomUtilityViolation> findByBillId(String billId);
}
