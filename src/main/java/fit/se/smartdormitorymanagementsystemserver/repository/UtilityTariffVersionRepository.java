package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffVersion;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UtilityTariffVersionRepository extends JpaRepository<UtilityTariffVersion, String> {
    List<UtilityTariffVersion> findByCommodityOrderByEffectiveFromDesc(String commodity);
}
