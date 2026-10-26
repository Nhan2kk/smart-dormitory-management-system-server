package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityHandover;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomUtilityHandoverRepository extends JpaRepository<RoomUtilityHandover, String> {
  java.util.List<RoomUtilityHandover> findByRoom_IdOrderByCreatedAtDesc(String roomId);
}
