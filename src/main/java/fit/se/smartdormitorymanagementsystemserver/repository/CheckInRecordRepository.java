package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CheckInRecordRepository extends JpaRepository<CheckInRecord, String> {
    Optional<CheckInRecord> findFirstByStudentIdAndStatusOrderByCreatedAtDesc(
            String studentId, CheckInStatus status);

    Optional<CheckInRecord> findByRegistrationId(String registrationId);
}
