package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.AssetMaintenanceRecord;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu lần bảo trì tài sản (PostgreSQL). */
public interface AssetMaintenanceRecordRepository
        extends JpaRepository<AssetMaintenanceRecord, String> {
    /** Các bản ghi theo assetId, sắp theo maintenanceDate giảm dần. */
    List<AssetMaintenanceRecord> findByAssetIdOrderByMaintenanceDateDesc(String assetId);
}
