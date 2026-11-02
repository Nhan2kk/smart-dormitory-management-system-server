package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.UtilityTariffVersion;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu phiên bản biểu giá điện/nước (PostgreSQL). */
public interface UtilityTariffVersionRepository extends JpaRepository<UtilityTariffVersion, String> {
    /** Các bản ghi theo commodity, sắp theo effectiveFrom giảm dần. */
    List<UtilityTariffVersion> findByCommodityOrderByEffectiveFromDesc(String commodity);
}
