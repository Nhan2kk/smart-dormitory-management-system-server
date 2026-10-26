package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.StudentEmergencyContact;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentEmergencyContactRepository
        extends JpaRepository<StudentEmergencyContact, String> {
    List<StudentEmergencyContact> findAllByStudent_IdOrderByCreatedAtAsc(String studentId);

    List<StudentEmergencyContact> findAllByStudent_IdInOrderByCreatedAtAsc(java.util.Collection<String> studentIds);
}
