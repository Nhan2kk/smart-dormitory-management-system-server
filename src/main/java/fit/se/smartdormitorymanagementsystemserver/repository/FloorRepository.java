package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.PriceSource;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu tầng (PostgreSQL). */
public interface FloorRepository
        extends JpaRepository<Floor, String>, JpaSpecificationExecutor<Floor> {
    /** Các bản ghi theo buildingId. */
    List<Floor> findByBuildingId(String buildingId);

    /** Còn tầng chưa phân khu nam/nữ. */
    boolean existsByGenderIsNull();

    /** Đếm bản ghi theo buildingId. */
    long countByBuildingId(String buildingId);

    /** Áp giá tòa xuống mọi tầng của tòa (ghi đè giá riêng của tầng). */
    @Modifying(flushAutomatically = true)
    @Query("update Floor f set f.baseRoomPrice = :price, f.priceSource = :source, f.priceUpdatedAt = :at,"
            + " f.updatedAt = :at where f.building.id = :buildingId")
    int applyPriceToBuilding(
            @Param("buildingId") String buildingId,
            @Param("price") BigDecimal price,
            @Param("source") PriceSource source,
            @Param("at") OffsetDateTime at);
}
