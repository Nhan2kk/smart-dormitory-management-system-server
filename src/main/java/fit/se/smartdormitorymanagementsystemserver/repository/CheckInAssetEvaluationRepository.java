package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.CheckInAssetEvaluation;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu đánh giá tài sản khi nhận phòng (PostgreSQL). */
public interface CheckInAssetEvaluationRepository extends JpaRepository<CheckInAssetEvaluation, String> {
    /** Các bản ghi theo checkInRecordId. */
    List<CheckInAssetEvaluation> findByCheckInRecordId(String checkInRecordId);

    /** Bản ghi theo checkInRecordId và assetId. */
    Optional<CheckInAssetEvaluation> findByCheckInRecordIdAndAssetId(String checkInRecordId, String assetId);

    /** Đếm bản ghi theo checkInRecordId. */
    long countByCheckInRecordId(String checkInRecordId);
}
