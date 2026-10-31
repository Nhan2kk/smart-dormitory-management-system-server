package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.Asset;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AssetRepository
        extends JpaRepository<Asset, String>, JpaSpecificationExecutor<Asset> {
    boolean existsByCodeIgnoreCase(String code);
    java.util.Optional<Asset> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, String id);

    List<Asset> findByRoom_Id(String roomId);
}
