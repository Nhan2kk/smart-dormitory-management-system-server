package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BedRepository extends JpaRepository<Bed, String> {
    List<Bed> findByRoomIdOrderByCodeAsc(String roomId);

    long countByRoomIdAndStatus(String roomId, BedStatus status);

    long countByRoomId(String roomId);

    long countByRoomIdIn(List<String> roomIds);

    long countByStatusAndRoomIdIn(BedStatus status, List<String> roomIds);
}
