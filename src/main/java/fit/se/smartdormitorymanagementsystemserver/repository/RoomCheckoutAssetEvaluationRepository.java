package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutAssetEvaluation;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomCheckoutAssetEvaluationRepository extends JpaRepository<RoomCheckoutAssetEvaluation, String> {
    List<RoomCheckoutAssetEvaluation> findByRoomCheckoutRequestId(String roomCheckoutRequestId);
}
