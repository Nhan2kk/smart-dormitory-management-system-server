package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomResidentResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sinh viên đang ở phòng: chỉ tính giường OCCUPIED đã gán sinh viên (khớp cột sĩ số của bảng phòng). */
@Service
public class RoomResidentService {
    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;
    private final StudentRepository studentRepository;

    public RoomResidentService(
            RoomRepository roomRepository, BedRepository bedRepository, StudentRepository studentRepository) {
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
        this.studentRepository = studentRepository;
    }

    @Transactional(readOnly = true)
    public List<RoomResidentResponse> residents(String roomId) {
        if (!roomRepository.existsById(roomId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy phòng");
        }
        List<Bed> beds = bedRepository.findByRoomIdOrderByCodeAsc(roomId).stream()
                .filter(bed -> bed.getStatus() == BedStatus.OCCUPIED && bed.getStudentId() != null)
                .toList();
        Map<String, Student> students = studentRepository
                .findAllById(beds.stream().map(Bed::getStudentId).toList()).stream()
                .collect(Collectors.toMap(Student::getId, Function.identity()));
        return beds.stream()
                .filter(bed -> students.containsKey(bed.getStudentId()))
                .map(bed -> toResponse(bed, students.get(bed.getStudentId())))
                .toList();
    }

    private RoomResidentResponse toResponse(Bed bed, Student student) {
        return new RoomResidentResponse(
                student.getId(),
                student.getStudentCode(),
                student.getFullName(),
                normalizeGender(student.getGender()),
                student.getPhone(),
                student.getEmail(),
                student.getFaculty(),
                student.getClassName(),
                bed.getCode(),
                student.getStartDate(),
                student.getEndDate());
    }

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
