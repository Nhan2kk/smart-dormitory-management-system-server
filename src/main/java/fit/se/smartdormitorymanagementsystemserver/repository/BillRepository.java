package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.BillSourceType;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu hóa đơn (lệ phí, bồi thường, quyết toán) (PostgreSQL). */
public interface BillRepository extends JpaRepository<Bill, String>, JpaSpecificationExecutor<Bill> {
    /** Các bản ghi theo student.id. */
    Page<Bill> findByStudent_Id(String studentId, Pageable pageable);

    /** Các bản ghi theo student.id. */
    List<Bill> findByStudent_Id(String studentId);

    /** Các bản ghi theo sourceType và sourceId. */
    List<Bill> findBySourceTypeAndSourceId(BillSourceType sourceType, String sourceId);

    /** Hóa đơn theo id, khóa ghi (PESSIMISTIC_WRITE) để cập nhật thanh toán không bị ghi đè. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select bill from Bill bill where bill.id = :id")
    Optional<Bill> findLockedById(@Param("id") String id);
}
