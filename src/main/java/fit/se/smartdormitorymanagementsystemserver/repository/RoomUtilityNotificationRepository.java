package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityNotification;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;

public interface RoomUtilityNotificationRepository
    extends JpaRepository<RoomUtilityNotification, String> {
  java.util.List<RoomUtilityNotification> findTop100ByDeliveredAtIsNullOrderByCreatedAtAsc();

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select n from RoomUtilityNotification n where n.id=:id")
  java.util.Optional<RoomUtilityNotification> findLockedById(
      @org.springframework.data.repository.query.Param("id") String id);
}
