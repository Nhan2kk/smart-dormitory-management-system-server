package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.StudentEmergencyContact;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu người liên hệ khẩn cấp của sinh viên (PostgreSQL). */
public interface StudentEmergencyContactRepository
        extends JpaRepository<StudentEmergencyContact, String> {
    /** Các bản ghi theo student.id, sắp theo createdAt tăng dần. */
    List<StudentEmergencyContact> findAllByStudent_IdOrderByCreatedAtAsc(String studentId);

    /** Các bản ghi theo student.id thuộc danh sách, sắp theo createdAt tăng dần. */
    List<StudentEmergencyContact> findAllByStudent_IdInOrderByCreatedAtAsc(Collection<String> studentIds);
}
