package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BuildingStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BedRepository extends JpaRepository<Bed, String> {
    List<Bed> findByRoomIdOrderByCodeAsc(String roomId);

    long countByRoomIdAndStatus(String roomId, BedStatus status);

    long countByRoomId(String roomId);

    long countByRoomIdIn(List<String> roomIds);

    long countByStatusAndRoomIdIn(BedStatus status, List<String> roomIds);

    @Query("select count(bed) from Bed bed join bed.room room join room.building building "
            + "where building.status = :buildingStatus and room.status <> :excludedRoomStatus")
    long countUsableBeds(
            @Param("buildingStatus") BuildingStatus buildingStatus,
            @Param("excludedRoomStatus") RoomStatus excludedRoomStatus);

    @Query("select count(bed) from Bed bed join bed.room room join room.building building "
            + "where building.status = :buildingStatus and room.status <> :excludedRoomStatus "
            + "and building.id in :buildingIds")
    long countUsableBedsInBuildings(
            @Param("buildingStatus") BuildingStatus buildingStatus,
            @Param("excludedRoomStatus") RoomStatus excludedRoomStatus,
            @Param("buildingIds") List<String> buildingIds);
}
