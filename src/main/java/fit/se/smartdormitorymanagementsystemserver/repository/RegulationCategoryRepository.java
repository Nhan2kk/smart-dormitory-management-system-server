package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RegulationCategory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegulationCategoryRepository extends JpaRepository<RegulationCategory, String> {
    List<RegulationCategory> findAllByOrderByDisplayOrderAscNameAsc();
    boolean existsByNameIgnoreCase(String name);
}
