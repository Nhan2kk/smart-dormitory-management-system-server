package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RegulationStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RegulationDocument;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Truy cập dữ liệu văn bản nội quy (PostgreSQL). */
public interface RegulationDocumentRepository
        extends JpaRepository<RegulationDocument, String>, JpaSpecificationExecutor<RegulationDocument> {
    /** Đếm bản ghi theo categoryId. */
    long countByCategoryId(String categoryId);

    /** Đếm văn bản theo danh mục và trạng thái (sinh viên chỉ thấy bản đã công bố). */
    long countByCategoryIdAndStatus(String categoryId, RegulationStatus status);

    /** Đếm văn bản theo trạng thái. */
    long countByStatus(RegulationStatus status);

    /** Văn bản nội quy theo id, nạp sẵn danh mục. */
    @EntityGraph(attributePaths = "category")
    Optional<RegulationDocument> findOneById(String id);
}
