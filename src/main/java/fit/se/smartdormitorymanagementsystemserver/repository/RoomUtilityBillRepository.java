package fit.se.smartdormitorymanagementsystemserver.repository;

import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu hóa đơn điện nước của phòng (PostgreSQL). */
public interface RoomUtilityBillRepository
    extends JpaRepository<RoomUtilityBill, String>, JpaSpecificationExecutor<RoomUtilityBill> {
  /** Các bản ghi theo room.id, sắp theo periodTo giảm dần. */
  List<RoomUtilityBill> findByRoom_IdOrderByPeriodToDesc(String roomId);

  /** Các bản ghi theo status thuộc danh sách, sắp theo dueAt tăng dần. */
  List<RoomUtilityBill> findByStatusInOrderByDueAtAsc(
      Collection<String> statuses);

  /** Hóa đơn có mốc chốt cuối kỳ trong (from, to], dùng cho thống kê điện nước. */
  List<RoomUtilityBill> findByPeriodToGreaterThanAndPeriodToLessThanEqualOrderByPeriodToAsc(
      Instant from, Instant to);

  /** Mốc chốt sớm nhất trong các hóa đơn điện nước của phòng (đầu kỳ đầu tiên). */
  @Query("select min(b.periodTo) from RoomUtilityBill b")
  Optional<Instant> findEarliestPeriodTo();

  /** Hóa đơn điện nước đã quá hạn (OVERDUE) mà sinh viên là thành viên của kỳ. */
  @Query("select b from RoomUtilityBill b where b.status = 'OVERDUE' and b.memberIds like concat('%', :studentId, '%')")
  List<RoomUtilityBill> findOverdueByMember(@Param("studentId") String studentId);

  /** Hóa đơn điện nước theo id, khóa ghi để thanh toán/đổi trạng thái không bị ghi đè. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select b from RoomUtilityBill b where b.id = :id")
  Optional<RoomUtilityBill> findLockedById(
      @Param("id") String id);
}
