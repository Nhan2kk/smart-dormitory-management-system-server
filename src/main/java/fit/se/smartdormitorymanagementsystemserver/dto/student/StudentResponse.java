package fit.se.smartdormitorymanagementsystemserver.dto.student;

import fit.se.smartdormitorymanagementsystemserver.models.Student;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record StudentResponse(
        String id,
        String studentCode,
        String fullName,
        String gender,
        LocalDate dateOfBirth,
        String email,
        String phone,
        String address,
        String faculty,
        String course,
        String roomNumber,
        String status,
        OffsetDateTime createdAt) {

    public static StudentResponse from(Student student) {
        return new StudentResponse(
                student.getId(),
                student.getStudentCode(),
                student.getFullName(),
                normalizeGender(student.getGender()),
                student.getBirthDate(),
                student.getEmail(),
                student.getPhone(),
                student.getAddress(),
                student.getFaculty(),
                student.getCourse(),
                student.getRoomNumber(),
                student.getStatus().name().toLowerCase(),
                student.getCreatedAt());
    }

    private static String normalizeGender(String gender) {
        if (gender == null) {
            return "other";
        }
        return switch (gender.trim().toLowerCase()) {
            case "nam", "male" -> "male";
            case "nữ", "nu", "female" -> "female";
            default -> "other";
        };
    }
}
