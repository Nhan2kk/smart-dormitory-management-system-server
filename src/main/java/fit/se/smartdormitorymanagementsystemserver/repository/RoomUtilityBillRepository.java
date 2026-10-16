package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomUtilityBillRepository extends JpaRepository<RoomUtilityBill, String> {
  java.util.List<RoomUtilityBill> findByRoomIdOrderByPeriodToDesc(String roomId);

  java.util.List<RoomUtilityBill> findByStatusInOrderByDueAtAsc(
      java.util.Collection<String> statuses);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @org.springframework.data.jpa.repository.Query("select b from RoomUtilityBill b where b.id = :id")
  java.util.Optional<RoomUtilityBill> findLockedById(
      @org.springframework.data.repository.query.Param("id") String id);

  /** Số kỳ hóa đơn của phòng đã quá hạn kể từ mốc (đếm cả kỳ đang xét). */
  long countByRoomIdAndOverdueNotifiedAtAfter(String roomId, java.time.Instant after);
}
