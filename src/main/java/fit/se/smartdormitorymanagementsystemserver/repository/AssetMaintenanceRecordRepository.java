package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.AssetMaintenanceRecord;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetMaintenanceRecordRepository
        extends JpaRepository<AssetMaintenanceRecord, String> {
    List<AssetMaintenanceRecord> findByAssetIdOrderByMaintenanceDateDesc(String assetId);
}
