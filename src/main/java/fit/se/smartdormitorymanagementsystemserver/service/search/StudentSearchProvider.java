package fit.se.smartdormitorymanagementsystemserver.service.search;

import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchGroup;
import fit.se.smartdormitorymanagementsystemserver.dto.search.GlobalSearchItem;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentResponse;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import fit.se.smartdormitorymanagementsystemserver.service.StudentService;
import org.springframework.stereotype.Component;

/** Tìm sinh viên theo mã, họ tên, số điện thoại... (dùng bộ lọc từ khóa của danh sách sinh viên). */
@Component
public class StudentSearchProvider implements GlobalSearchProvider {
    private final StudentService studentService;

    /** Tạo provider dùng service sinh viên. */
    public StudentSearchProvider(StudentService studentService) {
        this.studentService = studentService;
    }

    @Override
    public String type() {
        return "students";
    }

    @Override
    public String permission() {
        return PermissionCodes.STUDENT_READ;
    }

    @Override
    public int order() {
        return 10;
    }

    @Override
    public GlobalSearchGroup search(String keyword, int limit) {
        var page = studentService.getStudents(0, limit, keyword, null, null, null, null, null);
        return new GlobalSearchGroup(type(), page.totalElements(), page.content().stream().map(this::toItem).toList());
    }

    private GlobalSearchItem toItem(StudentResponse student) {
        String room = student.roomNumber() == null ? null : SearchText.join(student.building(), student.roomNumber());
        return new GlobalSearchItem(
                student.id(),
                student.fullName(),
                SearchText.join(student.studentCode(), room, student.phone()),
                student.residencyStatus(),
                null);
    }
}
