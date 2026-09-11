package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceFeedback;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SupportMaintenanceFeedbackRepository extends JpaRepository<SupportMaintenanceFeedback, String> {
    List<SupportMaintenanceFeedback> findByRequest_IdOrderByOccurredAtAsc(String requestId);
}
