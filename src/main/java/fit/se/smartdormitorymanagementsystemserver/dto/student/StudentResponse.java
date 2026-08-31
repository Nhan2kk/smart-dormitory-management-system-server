package fit.se.smartdormitorymanagementsystemserver.dto.student;

import fit.se.smartdormitorymanagementsystemserver.enums.StudentStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import java.time.LocalDate;
import java.time.OffsetDateTime;

public record StudentResponse(
        String id,
        String studentCode,
        String fullName,
        String gender,
        LocalDate dateOfBirth,
        String cccd,
        String email,
        String phone,
        String address,
        String faculty,
        String course,
        String emergencyContact,
        String roomNumber,
        String residencyStatus,
        LocalDate startDate,
        LocalDate endDate,
        String notes,
        String status,
        OffsetDateTime createdAt) {

    public static StudentResponse from(Student student) {
        return new StudentResponse(
                student.getId(),
                student.getStudentCode(),
                student.getFullName(),
                normalizeGender(student.getGender()),
                student.getBirthDate(),
                student.getCccd(),
                student.getEmail(),
                student.getPhone(),
                student.getAddress(),
                student.getFaculty(),
                student.getCourse(),
                student.getEmergencyContact(),
                student.getRoomNumber(),
                resolveResidencyStatus(student),
                student.getStartDate(),
                student.getEndDate(),
                student.getNotes(),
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

    private static String resolveResidencyStatus(Student student) {
        if (student.getStatus() == StudentStatus.RESERVED) {
            return "pending";
        }
        if (student.getStatus() == StudentStatus.INACTIVE
                || (student.getEndDate() != null && student.getEndDate().isBefore(LocalDate.now()))) {
            return "checked_out";
        }
        if (student.getStatus() == StudentStatus.ACTIVE && student.getRoomNumber() != null) {
            return "resident";
        }
        return "pending";
    }
}
