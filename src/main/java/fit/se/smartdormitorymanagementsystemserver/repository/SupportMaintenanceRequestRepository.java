package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface SupportMaintenanceRequestRepository
        extends JpaRepository<SupportMaintenanceRequest, String>,
                JpaSpecificationExecutor<SupportMaintenanceRequest> {
    Page<SupportMaintenanceRequest> findByStudent_Id(String studentId, Pageable pageable);

    /** Yêu cầu đã sửa xong nhưng sinh viên chưa phản hồi tới mốc tự xác nhận. */
    java.util.List<SupportMaintenanceRequest> findByStatusAndRepairedAtBefore(
            fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenanceStatus status,
            java.time.OffsetDateTime repairedBefore);
}
