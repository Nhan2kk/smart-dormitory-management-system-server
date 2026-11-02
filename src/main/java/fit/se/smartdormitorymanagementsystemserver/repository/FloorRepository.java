package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Truy cập dữ liệu tầng (PostgreSQL). */
public interface FloorRepository
        extends JpaRepository<Floor, String>, JpaSpecificationExecutor<Floor> {
    /** Các bản ghi theo buildingId. */
    List<Floor> findByBuildingId(String buildingId);

    /** Đếm bản ghi theo buildingId. */
    long countByBuildingId(String buildingId);
}
