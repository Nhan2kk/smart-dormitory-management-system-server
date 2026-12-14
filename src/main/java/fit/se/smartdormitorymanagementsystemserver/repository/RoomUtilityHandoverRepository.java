package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityHandover;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu bàn giao trưởng phòng (PostgreSQL). */
public interface RoomUtilityHandoverRepository extends JpaRepository<RoomUtilityHandover, String> {
  /** Các bản ghi theo room.id, sắp theo createdAt giảm dần; nạp kèm đại diện và người thực hiện để lấy tên. */
  @EntityGraph(attributePaths = {"representative", "actor"})
  List<RoomUtilityHandover> findByRoom_IdOrderByCreatedAtDesc(String roomId);
}
