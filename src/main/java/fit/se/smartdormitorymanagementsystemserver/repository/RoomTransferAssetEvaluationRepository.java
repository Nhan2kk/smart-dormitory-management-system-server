package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferAssetEvaluation;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu đánh giá tài sản khi chuyển phòng (PostgreSQL). */
public interface RoomTransferAssetEvaluationRepository extends JpaRepository<RoomTransferAssetEvaluation, String> {
    /** Các bản ghi theo roomTransferRequestId. */
    List<RoomTransferAssetEvaluation> findByRoomTransferRequestId(String roomTransferRequestId);
}
