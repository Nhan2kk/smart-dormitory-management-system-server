package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferAssetEvaluation;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomTransferAssetEvaluationRepository extends JpaRepository<RoomTransferAssetEvaluation, String> {
    List<RoomTransferAssetEvaluation> findByRoomTransferRequestId(String roomTransferRequestId);
}
