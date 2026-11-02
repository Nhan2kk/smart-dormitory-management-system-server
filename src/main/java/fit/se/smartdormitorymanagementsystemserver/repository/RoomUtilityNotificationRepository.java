package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityNotification;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu thông báo điện nước chờ gửi (PostgreSQL). */
public interface RoomUtilityNotificationRepository
    extends JpaRepository<RoomUtilityNotification, String> {
  /** 100 bản ghi đầu tiên theo deliveredAt là null, sắp theo createdAt tăng dần. */
  List<RoomUtilityNotification> findTop100ByDeliveredAtIsNullOrderByCreatedAtAsc();

  /** Thông báo điện nước theo id, khóa ghi để chỉ một luồng gửi thông báo. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select n from RoomUtilityNotification n where n.id=:id")
  Optional<RoomUtilityNotification> findLockedById(
      @Param("id") String id);
}
