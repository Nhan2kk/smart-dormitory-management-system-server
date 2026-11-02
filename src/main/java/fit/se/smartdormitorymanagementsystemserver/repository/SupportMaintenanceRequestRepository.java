package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenanceStatus;
import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceRequest;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Truy cập dữ liệu yêu cầu sửa chữa/bảo trì (PostgreSQL). */
public interface SupportMaintenanceRequestRepository
        extends JpaRepository<SupportMaintenanceRequest, String>,
                JpaSpecificationExecutor<SupportMaintenanceRequest> {
    /** Các bản ghi theo student.id. */
    Page<SupportMaintenanceRequest> findByStudent_Id(String studentId, Pageable pageable);

    /** Yêu cầu đã sửa xong nhưng sinh viên chưa phản hồi tới mốc tự xác nhận. */
    List<SupportMaintenanceRequest> findByStatusAndRepairedAtBefore(
            SupportMaintenanceStatus status,
            OffsetDateTime repairedBefore);
}
