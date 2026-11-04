package fit.se.smartdormitorymanagementsystemserver.dto.student;

import fit.se.smartdormitorymanagementsystemserver.enums.StudentStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.StudentEmergencyContact;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Hồ sơ sinh viên kèm phòng, trạng thái cư trú và người liên hệ khẩn cấp. */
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
        String educationSystem,
        LocalDate enrollmentDate,
        String educationLevel,
        String campus,
        String className,
        String major,
        String specialization,
        String university,
        String coursePeriod,
        String currentAcademicYear,
        String placeOfBirth,
        String nationality,
        String ethnicity,
        String religion,
        String studentType,
        String policyCategory,
        String region,
        String documentType,
        LocalDate documentIssueDate,
        String documentIssuedBy,
        LocalDate documentExpiryDate,
        String contactAddress,
        String accountHolder,
        String accountNumber,
        String bankName,
        String bankBranch,
        String building,
        Integer floor,
        String roomNumber,
        String bedNumber,
        String residencyStatus,
        LocalDate startDate,
        LocalDate endDate,
        String notes,
        String status,
        /** "cleared" | "unsettled" — unsettled = đã rời KTX nhưng chưa hoàn tất thủ tục tiền (còn công nợ). */
        String dormFinancialStatus,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        List<StudentEmergencyContactResponse> emergencyContacts,
        String avatarUrl) {

    /** Hồ sơ sinh viên không kèm người liên hệ khẩn cấp. */
    public static StudentResponse from(Student student) {
        return from(student, List.of());
    }

    /** Hồ sơ sinh viên kèm người liên hệ khẩn cấp; trạng thái cư trú suy ra từ trạng thái sinh viên. */
    public static StudentResponse from(
            Student student, List<StudentEmergencyContact> emergencyContacts) {
        return from(student, emergencyContacts, null);
    }

    /**
     * @param residencyStatus trạng thái lưu trú đã tính bởi StudentResidencyResolver (xét cả đăng ký, nhận phòng,
     *     trả phòng); null → suy gần đúng chỉ từ hồ sơ sinh viên.
     */
    public static StudentResponse from(
            Student student, List<StudentEmergencyContact> emergencyContacts, String residencyStatus) {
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
                student.getEducationSystem(),
                student.getEnrollmentDate(),
                student.getEducationLevel(),
                student.getCampus(),
                student.getClassName(),
                student.getMajor(),
                student.getSpecialization(),
                student.getUniversity(),
                student.getCoursePeriod(),
                student.getCurrentAcademicYear(),
                student.getPlaceOfBirth(),
                student.getNationality(),
                student.getEthnicity(),
                student.getReligion(),
                student.getStudentType(),
                student.getPolicyCategory(),
                student.getRegion(),
                student.getDocumentType(),
                student.getDocumentIssueDate(),
                student.getDocumentIssuedBy(),
                student.getDocumentExpiryDate(),
                student.getContactAddress(),
                student.getAccountHolder(),
                student.getAccountNumber(),
                student.getBankName(),
                student.getBankBranch(),
                student.getBuilding(),
                student.getFloor(),
                student.getRoomNumber(),
                student.getBedNumber(),
                residencyStatus != null ? residencyStatus : resolveResidencyStatus(student),
                student.getStartDate(),
                student.getEndDate(),
                student.getNotes(),
                student.getStatus().name().toLowerCase(),
                student.getDormFinancialStatus().name().toLowerCase(),
                student.getCreatedAt(),
                student.getUpdatedAt(),
                emergencyContacts.stream()
                        .map(StudentEmergencyContactResponse::from)
                        .toList(),
                student.getAvatarUrl());
    }

    /** Chuẩn hóa giới tính về male/female. */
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

    /** Trạng thái cư trú hiển thị từ trạng thái sinh viên. */
    private static String resolveResidencyStatus(Student student) {
        if (student.getStatus() == StudentStatus.INACTIVE
                || (student.getEndDate() != null && student.getEndDate().isBefore(LocalDate.now()))) {
            return "checked_out";
        }
        if (student.getStatus() == StudentStatus.ACTIVE && student.getRoomNumber() != null) {
            return "resident";
        }
        return "not_registered";
    }
}
