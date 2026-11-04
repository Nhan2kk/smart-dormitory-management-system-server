package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.PriceSource;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu phòng (PostgreSQL). */
public interface RoomRepository
        extends JpaRepository<Room, String>, JpaSpecificationExecutor<Room> {
    @Override
    @EntityGraph(attributePaths = {"floor", "floor.building"})
    Page<Room> findAll(Specification<Room> specification, Pageable pageable);


    /** Id và mã các phòng cho ô lọc màn hình chọn trưởng phòng. */
    @Query("select item.id,item.code from Room item order by item.code")
    List<Object[]> findRepresentativeFilterOptions();

    /** Áp giá tòa xuống mọi phòng của tòa (ghi đè giá riêng của tầng/phòng). */
    @Modifying(flushAutomatically = true)
    @Query("update Room r set r.price = :price, r.priceSource = :source, r.priceUpdatedAt = :at, r.updatedAt = :at"
            + " where r.floor.id in (select f.id from Floor f where f.building.id = :buildingId)")
    int applyPriceToBuilding(
            @Param("buildingId") String buildingId,
            @Param("price") BigDecimal price,
            @Param("source") PriceSource source,
            @Param("at") OffsetDateTime at);

    /** Áp giá tầng xuống mọi phòng của tầng (ghi đè giá riêng của phòng). */
    @Modifying(flushAutomatically = true)
    @Query("update Room r set r.price = :price, r.priceSource = :source, r.priceUpdatedAt = :at, r.updatedAt = :at"
            + " where r.floor.id = :floorId")
    int applyPriceToFloor(
            @Param("floorId") String floorId,
            @Param("price") BigDecimal price,
            @Param("source") PriceSource source,
            @Param("at") OffsetDateTime at);

    /** Phòng theo id, khóa ghi để chốt/phát hành điện nước không chạy trùng. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Room r where r.id = :id")
    Optional<Room> findUtilityLockedById(@Param("id") String id);

    /** Các bản ghi theo buildingId. */
    @EntityGraph(attributePaths = {"floor", "floor.building"})
    List<Room> findByFloor_Building_Id(String buildingId);

    /** Các bản ghi theo floorId. */
    List<Room> findByFloorId(String floorId);

    /** Đếm bản ghi theo buildingId. */
    long countByFloor_Building_Id(String buildingId);

    /** Đếm bản ghi theo floorId. */
    long countByFloorId(String floorId);

    /** Có bản ghi nào theo code (không phân biệt hoa thường). */
    boolean existsByCodeIgnoreCase(String code);

    /** Có bản ghi nào theo code (không phân biệt hoa thường) và id khác. */
    boolean existsByCodeIgnoreCaseAndIdNot(String code, String id);

    /** Bản ghi theo code (không phân biệt hoa thường). */
    Optional<Room> findByCodeIgnoreCase(String code);
}

