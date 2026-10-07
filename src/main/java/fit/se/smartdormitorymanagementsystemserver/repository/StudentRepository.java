package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.Student;
import java.util.Optional;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudentRepository
        extends JpaRepository<Student, String>, JpaSpecificationExecutor<Student> {
    Optional<Student> findByUsername(String username);

    List<Student> findByBuildingIn(Collection<String> buildings);

    List<Student> findByRoomNumberIn(Collection<String> roomNumbers);

    List<Student> findByBuildingAndFloor(String building, Integer floor);

    /** Mã sinh viên đã có trong hệ thống (so không phân biệt hoa thường) — dùng khi thêm/nhập. */
    @Query("SELECT LOWER(s.studentCode) FROM Student s WHERE LOWER(s.studentCode) IN :codes")
    List<String> findExistingStudentCodes(@Param("codes") Collection<String> lowerCaseCodes);

    /** Số CCCD đã gắn với sinh viên khác. */
    @Query("SELECT s.cccd FROM Student s WHERE s.cccd IN :cccds")
    List<String> findExistingCccds(@Param("cccds") Collection<String> cccds);
}
