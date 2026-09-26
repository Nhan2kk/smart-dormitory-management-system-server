package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RegistrationRepository
        extends JpaRepository<Registration, String>, JpaSpecificationExecutor<Registration> {
    Optional<Registration> findFirstByStudentIdOrderByCreatedAtDesc(String studentId);

    List<Registration> findByStudentIdAndStatusIn(String studentId, List<RegistrationStatus> statuses);

    boolean existsByBedIdAndStatusIn(String bedId, List<RegistrationStatus> statuses);

    boolean existsByCampaignId(String campaignId);

    long countByCampaignIdAndStatusIn(String campaignId, List<RegistrationStatus> statuses);
}
