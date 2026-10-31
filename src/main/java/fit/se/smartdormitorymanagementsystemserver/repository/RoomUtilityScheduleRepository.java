package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilitySchedule;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomUtilityScheduleRepository extends JpaRepository<RoomUtilitySchedule, String> {
  java.util.List<RoomUtilitySchedule> findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
      java.time.Instant at);

  /** Các phiên bản đã lưu nhưng chưa tới ngày hiệu lực, sớm nhất trước. */
  java.util.List<RoomUtilitySchedule> findByEffectiveFromAfterOrderByEffectiveFromAsc(java.time.Instant at);
}
