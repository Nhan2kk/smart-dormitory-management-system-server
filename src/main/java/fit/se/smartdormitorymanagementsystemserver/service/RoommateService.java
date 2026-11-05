package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.residency.RoommateResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityAccount;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityAccountRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Danh sách sinh viên đang ở cùng phòng, dành cho chính sinh viên trong phòng. */
@Service
public class RoommateService {
    private final BedRepository bedRepository;
    private final StudentRepository studentRepository;
    private final RoomUtilityAccountRepository roomUtilityAccountRepository;

    /** Tạo service dùng giường, sinh viên và tài khoản điện nước phòng. */
    public RoommateService(
            BedRepository bedRepository,
            StudentRepository studentRepository,
            RoomUtilityAccountRepository roomUtilityAccountRepository) {
        this.bedRepository = bedRepository;
        this.studentRepository = studentRepository;
        this.roomUtilityAccountRepository = roomUtilityAccountRepository;
    }

    /** Người đang ở các giường của phòng sinh viên đang ở; chưa ở giường nào thì trả danh sách rỗng. */
    @Transactional(readOnly = true)
    public List<RoommateResponse> roommates(String studentId) {
        List<Bed> ownBeds = bedRepository.findByStudent_IdAndStatus(studentId, BedStatus.OCCUPIED);
        if (ownBeds.isEmpty() || ownBeds.get(0).getRoom() == null) {
            return List.of();
        }
        String roomId = ownBeds.get(0).getRoom().getId();
        List<Bed> beds = bedRepository.findByRoom_IdOrderByCodeAsc(roomId).stream()
                .filter(bed -> bed.getStatus() == BedStatus.OCCUPIED && bed.studentId() != null)
                .toList();
        Map<String, Student> students = studentRepository
                .findAllById(beds.stream().map(Bed::studentId).toList()).stream()
                .collect(Collectors.toMap(Student::getId, Function.identity()));
        String representativeId = roomUtilityAccountRepository.findById(roomId)
                .map(RoomUtilityAccount::representativeId)
                .orElse(null);
        return beds.stream()
                .filter(bed -> students.containsKey(bed.studentId()))
                .map(bed -> {
                    Student student = students.get(bed.studentId());
                    return new RoommateResponse(
                            student.getId(),
                            student.getStudentCode(),
                            student.getFullName(),
                            normalizeGender(student.getGender()),
                            student.getFaculty(),
                            student.getClassName(),
                            student.getAvatarUrl(),
                            bed.getCode(),
                            student.getId().equals(studentId),
                            student.getId().equals(representativeId));
                })
                .toList();
    }

    /** Giới tính chuẩn hóa: male, female hoặc other. */
    private static String normalizeGender(String gender) {
        if (gender == null) {
            return "other";
        }
        return switch (gender.trim().toLowerCase(Locale.ROOT)) {
            case "nam", "male" -> "male";
            case "nữ", "nu", "female" -> "female";
            default -> "other";
        };
    }
}
