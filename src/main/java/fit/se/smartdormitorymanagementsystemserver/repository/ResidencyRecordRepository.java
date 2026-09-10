package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ResidencyRecordRepository
        extends JpaRepository<ResidencyRecord, String>, JpaSpecificationExecutor<ResidencyRecord> {
    Optional<ResidencyRecord> findFirstByStudentIdOrderByEffectiveDateDesc(String studentId);

    Optional<ResidencyRecord> findTopByCodeStartingWithOrderByCodeDesc(String prefix);
}
