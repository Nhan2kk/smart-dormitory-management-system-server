package fit.se.smartdormitorymanagementsystemserver.service.payment.ledger;

import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Tra cứu sinh viên và phòng/tòa đang ở cho danh sách khoản thu (một truy vấn cho cả danh sách). */
@Component
public class PaymentStudentDirectory {
    private final StudentRepository students;
    private final RegistrationRepository registrations;

    /** Tra sinh viên và phòng đang ở cho các dòng sổ thu. */
    public PaymentStudentDirectory(StudentRepository students, RegistrationRepository registrations) {
        this.students = students;
        this.registrations = registrations;
    }

    /** Sinh viên theo id (truy vấn một lần). */
    public Map<String, Student> students(Collection<String> ids) {
        if (ids.isEmpty()) return Map.of();
        return students.findAllById(ids).stream()
                .collect(Collectors.toMap(Student::getId, Function.identity(), (first, second) -> first));
    }

    /** Phòng/tòa của sinh viên: ưu tiên đơn đã duyệt mới nhất, không có thì lấy đơn mới nhất. */
    public Map<String, Registration> placements(Collection<String> studentIds) {
        if (studentIds.isEmpty()) return Map.of();
        Map<String, Registration> result = new HashMap<>();
        Map<String, List<Registration>> byStudent = registrations.findByStudent_IdIn(studentIds).stream()
                .collect(Collectors.groupingBy(Registration::studentId));
        Comparator<Registration> newest = Comparator.comparing(Registration::getCreatedAt);
        byStudent.forEach((studentId, list) -> list.stream()
                .filter(registration -> registration.getStatus() == RegistrationStatus.APPROVED)
                .max(newest)
                .or(() -> list.stream().max(newest))
                .ifPresent(registration -> result.put(studentId, registration)));
        return result;
    }
}
