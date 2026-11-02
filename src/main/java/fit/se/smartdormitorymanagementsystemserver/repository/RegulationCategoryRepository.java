package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RegulationCategory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu danh mục nội quy (PostgreSQL). */
public interface RegulationCategoryRepository extends JpaRepository<RegulationCategory, String> {
    /** Các bản ghi theo , sắp theo displayOrder tăng dần, name tăng dần. */
    List<RegulationCategory> findAllByOrderByDisplayOrderAscNameAsc();
    /** Có bản ghi nào theo name (không phân biệt hoa thường). */
    boolean existsByNameIgnoreCase(String name);
}
