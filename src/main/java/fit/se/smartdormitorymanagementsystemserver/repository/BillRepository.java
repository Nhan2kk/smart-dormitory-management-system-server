package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.BillSourceType;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface BillRepository extends JpaRepository<Bill, String>, JpaSpecificationExecutor<Bill> {
    Page<Bill> findByStudentId(String studentId, Pageable pageable);

    List<Bill> findByStudentId(String studentId);

    List<Bill> findBySourceTypeAndSourceId(BillSourceType sourceType, String sourceId);
}
