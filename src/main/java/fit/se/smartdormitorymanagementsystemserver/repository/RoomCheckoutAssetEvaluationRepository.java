package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutAssetEvaluation;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu đánh giá tài sản khi trả phòng (PostgreSQL). */
public interface RoomCheckoutAssetEvaluationRepository extends JpaRepository<RoomCheckoutAssetEvaluation, String> {
    /** Các bản ghi theo roomCheckoutRequestId. */
    List<RoomCheckoutAssetEvaluation> findByRoomCheckoutRequestId(String roomCheckoutRequestId);
}
