package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BuildingStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu giường (PostgreSQL). */
public interface BedRepository extends JpaRepository<Bed, String> {
    /** Giường theo id, khóa ghi để hai đơn khác đợt không cùng lấy một giường. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select bed from Bed bed where bed.id = :id")
    Optional<Bed> findByIdForUpdate(@Param("id") String id);

    /**
     * Số giường theo trạng thái của từng phòng, tính bằng một truy vấn gộp (không giới hạn số phòng).
     * Mỗi dòng: [roomCode, buildingName, floorName, floorGender, roomType, roomPrice, count].
     */
    @Query("select room.code, building.name, floor.name, floor.gender, room.type, room.price, count(bed) "
            + "from Bed bed join bed.room room join room.floor.building building join room.floor floor "
            + "where bed.status = :status "
            + "group by room.id, room.code, building.name, floor.name, floor.gender, room.type, room.price")
    List<Object[]> countBedsByRoomWithStatus(@Param("status") BedStatus status);

    /** Giường theo trạng thái hoặc thuộc danh sách id, trong phòng và tòa dùng được, kèm phòng/tầng/tòa. */
    @Query("select bed from Bed bed join fetch bed.room room join fetch room.floor floor "
            + "join fetch floor.building building where (bed.status = :status or bed.id in :ids) "
            + "and room.status <> :excludedRoomStatus and building.status = :buildingStatus "
            + "order by building.name, room.code, bed.code")
    List<Bed> findSelectableBeds(
            @Param("status") BedStatus status,
            @Param("ids") Collection<String> ids,
            @Param("excludedRoomStatus") RoomStatus excludedRoomStatus,
            @Param("buildingStatus") BuildingStatus buildingStatus);

    /** Các bản ghi theo student.id và status. */
    List<Bed> findByStudent_IdAndStatus(String studentId, BedStatus status);

    /** Mã sinh viên đang ở KTX (giường có người), không trùng. */
    @Query("select distinct bed.student.id from Bed bed where bed.status = :status and bed.student.id is not null")
    List<String> findStudentIdsByStatus(@Param("status") BedStatus status);

    /** Các bản ghi theo room.id, sắp theo code tăng dần. */
    List<Bed> findByRoom_IdOrderByCodeAsc(String roomId);

    /** Đếm bản ghi theo room.id và status. */
    long countByRoom_IdAndStatus(String roomId, BedStatus status);

    /** Đếm bản ghi theo room.id. */
    long countByRoom_Id(String roomId);

    /** Đếm bản ghi theo room.id thuộc danh sách. */
    long countByRoom_IdIn(List<String> roomIds);

    /** Đếm bản ghi theo status và room.id thuộc danh sách. */
    long countByStatusAndRoom_IdIn(BedStatus status, List<String> roomIds);

    /** Số giường dùng được: thuộc tòa đang hoạt động và phòng không ở trạng thái bị loại trừ. */
    @Query("select count(bed) from Bed bed join bed.room room join room.floor.building building "
            + "where building.status = :buildingStatus and room.status <> :excludedRoomStatus")
    long countUsableBeds(
            @Param("buildingStatus") BuildingStatus buildingStatus,
            @Param("excludedRoomStatus") RoomStatus excludedRoomStatus);

    /** Số giường dùng được trong các tòa cho trước. */
    @Query("select count(bed) from Bed bed join bed.room room join room.floor.building building "
            + "where building.status = :buildingStatus and room.status <> :excludedRoomStatus "
            + "and building.id in :buildingIds")
    long countUsableBedsInBuildings(
            @Param("buildingStatus") BuildingStatus buildingStatus,
            @Param("excludedRoomStatus") RoomStatus excludedRoomStatus,
            @Param("buildingIds") List<String> buildingIds);

    /** Giường còn trống (AVAILABLE) theo từng tầng của các tòa, bỏ phòng bảo trì — dùng cho chỉ tiêu và thống kê
     * đợt đăng ký. Mỗi dòng: [buildingId, floorId, count]. */
    @Query("select room.floor.building.id, room.floor.id, count(bed) from Bed bed join bed.room room "
            + "where bed.status = :status and room.status <> :excludedRoomStatus "
            + "and room.floor.building.id in :buildingIds group by room.floor.building.id, room.floor.id")
    List<Object[]> countBedsByFloorInBuildings(
            @Param("status") BedStatus status,
            @Param("excludedRoomStatus") RoomStatus excludedRoomStatus,
            @Param("buildingIds") Collection<String> buildingIds);

    /** Giường dùng được (giường và phòng không bảo trì) theo tòa, bất kể đang có người hay không — sức chứa của một
     * kỳ lưu trú. Mỗi dòng: [buildingId, count]. */
    @Query("select room.floor.building.id, count(bed) from Bed bed join bed.room room "
            + "where bed.status <> :excludedBedStatus and room.status <> :excludedRoomStatus "
            + "and room.floor.building.id in :buildingIds group by room.floor.building.id")
    List<Object[]> countCapacityByBuilding(
            @Param("excludedBedStatus") BedStatus excludedBedStatus,
            @Param("excludedRoomStatus") RoomStatus excludedRoomStatus,
            @Param("buildingIds") Collection<String> buildingIds);

    // Người đang ở = giường có trạng thái OCCUPIED và đã gán sinh viên (cập nhật khi nhận phòng,
    // chuyển phòng, trả phòng). Dùng để gửi thông báo đúng người đang ở tòa/tầng/phòng.
    /** Id sinh viên đang ở (giường theo trạng thái) trong các tòa cho trước. */
    @Query("select distinct bed.student.id from Bed bed join bed.room room "
            + "where bed.status = :status and bed.student.id is not null and room.floor.building.id in :ids")
    List<String> findStudentIdsInBuildings(
            @Param("status") BedStatus status, @Param("ids") Collection<String> ids);

    /** Id sinh viên đang ở trên các tầng cho trước. */
    @Query("select distinct bed.student.id from Bed bed join bed.room room "
            + "where bed.status = :status and bed.student.id is not null and room.floor.id in :ids")
    List<String> findStudentIdsOnFloors(
            @Param("status") BedStatus status, @Param("ids") Collection<String> ids);

    /** Id sinh viên đang ở trong các phòng cho trước. */
    @Query("select distinct bed.student.id from Bed bed "
            + "where bed.status = :status and bed.student.id is not null and bed.room.id in :ids")
    List<String> findStudentIdsInRooms(
            @Param("status") BedStatus status, @Param("ids") Collection<String> ids);

    /** Người đang ở các phòng theo mã phòng: mỗi phần tử là [mã phòng viết hoa, studentId]. */
    @Query("select upper(bed.room.code), bed.student.id from Bed bed "
            + "where bed.status = :status and bed.student.id is not null and upper(bed.room.code) in :codes")
    List<Object[]> findStudentIdsByRoomCodes(
            @Param("status") BedStatus status, @Param("codes") Collection<String> upperCaseRoomCodes);

    /** Số sinh viên đang ở theo tòa: mỗi phần tử là [buildingId, count]. */
    @Query("select room.floor.building.id, count(distinct bed.student.id) from Bed bed join bed.room room "
            + "where bed.status = :status and bed.student.id is not null group by room.floor.building.id")
    List<Object[]> countStudentsByBuilding(@Param("status") BedStatus status);

    /** Số sinh viên đang ở theo tầng: mỗi phần tử là [floorId, count]. */
    @Query("select room.floor.id, count(distinct bed.student.id) from Bed bed join bed.room room "
            + "where bed.status = :status and bed.student.id is not null group by room.floor.id")
    List<Object[]> countStudentsByFloor(@Param("status") BedStatus status);

    /** Số sinh viên đang ở theo phòng: mỗi phần tử là [roomId, count]. */
    @Query("select bed.room.id, count(distinct bed.student.id) from Bed bed "
            + "where bed.status = :status and bed.student.id is not null group by bed.room.id")
    List<Object[]> countStudentsByRoom(@Param("status") BedStatus status);

    /** Vị trí giường cho luồng chọn giường realtime: [bedId, bedStatus, roomId, floorId, buildingId, floorGender, roomStatus]. */
    @Query("select bed.id, bed.status, room.id, floor.id, room.floor.building.id, floor.gender, room.status "
            + "from Bed bed join bed.room room join room.floor floor where bed.id in :ids")
    List<Object[]> findLocations(@Param("ids") Collection<String> ids);

    /** Giường còn trống theo phòng, bỏ phòng bảo trì: [roomId, floorId, buildingId, floorGender, count]. */
    @Query("select room.id, floor.id, room.floor.building.id, floor.gender, count(bed) from Bed bed "
            + "join bed.room room join room.floor floor "
            + "where bed.status = :status and room.status <> :excludedRoomStatus "
            + "group by room.id, floor.id, room.floor.building.id, floor.gender")
    List<Object[]> countBedsByRoom(
            @Param("status") BedStatus status,
            @Param("excludedRoomStatus") RoomStatus excludedRoomStatus);

    /** Như {@link #countBedsByRoom} nhưng chỉ trong một tòa. */
    @Query("select room.id, floor.id, room.floor.building.id, floor.gender, count(bed) from Bed bed "
            + "join bed.room room join room.floor floor "
            + "where bed.status = :status and room.status <> :excludedRoomStatus and room.floor.building.id = :buildingId "
            + "group by room.id, floor.id, room.floor.building.id, floor.gender")
    List<Object[]> countBedsByRoomInBuilding(
            @Param("status") BedStatus status,
            @Param("excludedRoomStatus") RoomStatus excludedRoomStatus,
            @Param("buildingId") String buildingId);
}
