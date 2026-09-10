package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface SupportMaintenanceRequestRepository
        extends JpaRepository<SupportMaintenanceRequest, String>,
                JpaSpecificationExecutor<SupportMaintenanceRequest> {
    Page<SupportMaintenanceRequest> findByStudentId(String studentId, Pageable pageable);
}
