package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilitySchedule;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu lịch chốt điện nước (PostgreSQL). */
public interface RoomUtilityScheduleRepository extends JpaRepository<RoomUtilitySchedule, String> {
  /** Các bản ghi theo effectiveFrom ≤ tham số, sắp theo effectiveFrom giảm dần. */
  List<RoomUtilitySchedule> findByEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
      Instant at);

  /** Các phiên bản đã lưu nhưng chưa tới ngày hiệu lực, sớm nhất trước. */
  List<RoomUtilitySchedule> findByEffectiveFromAfterOrderByEffectiveFromAsc(Instant at);
}
