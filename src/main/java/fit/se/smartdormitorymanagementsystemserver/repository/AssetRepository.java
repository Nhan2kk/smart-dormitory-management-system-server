package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.Asset;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Truy cập dữ liệu tài sản trong phòng (PostgreSQL). */
public interface AssetRepository
        extends JpaRepository<Asset, String>, JpaSpecificationExecutor<Asset> {
    /** Có bản ghi nào theo code (không phân biệt hoa thường). */
    boolean existsByCodeIgnoreCase(String code);
    /** Bản ghi theo code (không phân biệt hoa thường). */
    Optional<Asset> findByCodeIgnoreCase(String code);

    /** Có bản ghi nào theo code (không phân biệt hoa thường) và id khác. */
    boolean existsByCodeIgnoreCaseAndIdNot(String code, String id);

    /** Các bản ghi theo room.id. */
    List<Asset> findByRoom_Id(String roomId);
}
