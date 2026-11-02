package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Xác định khóa (năm học nhập học, vd "2026-2027") và giới tính của sinh viên để đối chiếu với cấu hình đợt
 * đăng ký. Năm học bắt đầu từ tháng 8: nhập học 09/2026 → khóa "2026-2027"; trong năm học 2026-2027 khóa này
 * là năm nhất.
 */
@Component
public class StudentCohortResolver {
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int ACADEMIC_YEAR_START_MONTH = 8;
    private static final Pattern ACADEMIC_YEAR = Pattern.compile("(\\d{4})\\s*-\\s*(\\d{4})");

    /** Khóa theo năm nhập học; fallback trường `course` dạng "2021-2022". null nếu hồ sơ thiếu dữ liệu. */
    public String cohortOf(Student student) {
        if (student.getEnrollmentDate() != null) {
            return academicYearOf(student.getEnrollmentDate());
        }
        return normalize(student.getCourse());
    }

    /** Giới tính của sinh viên. */
    public Gender genderOf(Student student) {
        return Gender.parse(student.getGender());
    }

    /** Năm học hiện tại theo giờ Việt Nam, vd "2026-2027". */
    public String currentAcademicYear() {
        return academicYearOf(LocalDate.now(VIETNAM_ZONE));
    }

    /** Sinh viên năm thứ mấy trong năm học hiện tại (1 = năm nhất); null nếu không xác định được khóa. */
    public Integer yearOfStudy(String cohort) {
        Integer start = startYear(cohort);
        Integer current = startYear(currentAcademicYear());
        return start == null || current == null ? null : Math.max(1, current - start + 1);
    }

    /** Năm học chứa ngày cho trước, vd "2026-2027". */
    public static String academicYearOf(LocalDate date) {
        int start = date.getMonthValue() >= ACADEMIC_YEAR_START_MONTH ? date.getYear() : date.getYear() - 1;
        return start + "-" + (start + 1);
    }

    /** Chuẩn hoá "2026 - 2027" → "2026-2027"; null nếu không đúng dạng 2 năm liên tiếp. */
    public static String normalize(String value) {
        Integer start = startYear(value);
        return start == null ? null : start + "-" + (start + 1);
    }

    /** Năm bắt đầu của chuỗi năm học; sai định dạng thì null. */
    public static Integer startYear(String value) {
        if (value == null) {
            return null;
        }
        Matcher matcher = ACADEMIC_YEAR.matcher(value.trim());
        if (!matcher.matches()) {
            return null;
        }
        int start = Integer.parseInt(matcher.group(1));
        return Integer.parseInt(matcher.group(2)) == start + 1 ? start : null;
    }
}
