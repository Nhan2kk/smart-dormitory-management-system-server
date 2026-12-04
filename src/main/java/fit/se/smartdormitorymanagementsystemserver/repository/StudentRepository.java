package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.Student;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu sinh viên (PostgreSQL). */
public interface StudentRepository
        extends JpaRepository<Student, String>, JpaSpecificationExecutor<Student> {
    /** Bản ghi theo username. */
    Optional<Student> findByUsername(String username);

    /** Sinh viên theo mã sinh viên, không phân biệt hoa thường. */
    Optional<Student> findByStudentCodeIgnoreCase(String studentCode);

    /**
     * Khóa ghi một sinh viên để không tạo hai đơn đăng ký cùng lúc. Dùng SQL gốc vì Hibernate không sinh lệnh khóa cho
     * thực thể kế thừa (Student kế thừa User).
     */
    @Query(value = "select user_id from students where user_id = :id for no key update", nativeQuery = true)
    String lockById(@Param("id") String id);

    /** Các bản ghi theo building thuộc danh sách. */
    List<Student> findByBuildingIn(Collection<String> buildings);

    /** Các bản ghi theo roomNumber thuộc danh sách. */
    List<Student> findByRoomNumberIn(Collection<String> roomNumbers);

    /** Các bản ghi theo building và floor. */
    List<Student> findByBuildingAndFloor(String building, Integer floor);

    /** Mã sinh viên đã có trong hệ thống (so không phân biệt hoa thường) — dùng khi thêm/nhập. */
    @Query("SELECT LOWER(s.studentCode) FROM Student s WHERE LOWER(s.studentCode) IN :codes")
    List<String> findExistingStudentCodes(@Param("codes") Collection<String> lowerCaseCodes);

    /** Số CCCD đã gắn với sinh viên khác. */
    @Query("SELECT s.cccd FROM Student s WHERE s.cccd IN :cccds")
    List<String> findExistingCccds(@Param("cccds") Collection<String> cccds);

    /** Các khoa đang có trong hồ sơ sinh viên (không trùng, bỏ rỗng) — nguồn cho bộ lọc "Khoa". */
    @Query("SELECT DISTINCT TRIM(s.faculty) FROM Student s WHERE s.faculty IS NOT NULL AND TRIM(s.faculty) <> ''")
    List<String> findDistinctFaculties();

    /** Các khóa (niên khóa nhập học) đang có trong hồ sơ sinh viên — nguồn cho bộ lọc "Khóa". */
    @Query("SELECT DISTINCT TRIM(s.course) FROM Student s WHERE s.course IS NOT NULL AND TRIM(s.course) <> ''")
    List<String> findDistinctCourses();
}
