package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.CheckInAssetEvaluation;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CheckInAssetEvaluationRepository extends JpaRepository<CheckInAssetEvaluation, String> {
    List<CheckInAssetEvaluation> findByCheckInRecordId(String checkInRecordId);

    Optional<CheckInAssetEvaluation> findByCheckInRecordIdAndAssetId(String checkInRecordId, String assetId);

    long countByCheckInRecordId(String checkInRecordId);
}
