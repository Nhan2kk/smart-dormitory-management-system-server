package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomUtilityBillRepository extends JpaRepository<RoomUtilityBill, String> {
  java.util.List<RoomUtilityBill> findByRoom_IdOrderByPeriodToDesc(String roomId);

  java.util.List<RoomUtilityBill> findByStatusInOrderByDueAtAsc(
      java.util.Collection<String> statuses);

  /** Hóa đơn có mốc chốt cuối kỳ trong (from, to], dùng cho thống kê điện nước. */
  java.util.List<RoomUtilityBill> findByPeriodToGreaterThanAndPeriodToLessThanEqualOrderByPeriodToAsc(
      java.time.Instant from, java.time.Instant to);

  @org.springframework.data.jpa.repository.Query("select min(b.periodTo) from RoomUtilityBill b")
  java.util.Optional<java.time.Instant> findEarliestPeriodTo();

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @org.springframework.data.jpa.repository.Query("select b from RoomUtilityBill b where b.id = :id")
  java.util.Optional<RoomUtilityBill> findLockedById(
      @org.springframework.data.repository.query.Param("id") String id);
}
