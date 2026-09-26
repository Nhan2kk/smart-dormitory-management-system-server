package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegistrationCampaignRepository
        extends JpaRepository<RegistrationCampaign, String>, JpaSpecificationExecutor<RegistrationCampaign> {
    Optional<RegistrationCampaign> findByCode(String code);

    boolean existsByCode(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select campaign from RegistrationCampaign campaign where campaign.id = :id")
    Optional<RegistrationCampaign> findByIdForUpdate(@Param("id") String id);
}
