package fit.se.smartdormitorymanagementsystemserver.dto.student;

import fit.se.smartdormitorymanagementsystemserver.models.StudentEmergencyContact;

/** Người liên hệ khẩn cấp của sinh viên. */
public record StudentEmergencyContactResponse(
        String id,
        String fullName,
        String relationship,
        String phone,
        String address) {

    /** Tạo dữ liệu trả về từ StudentEmergencyContact. */
    public static StudentEmergencyContactResponse from(StudentEmergencyContact contact) {
        return new StudentEmergencyContactResponse(
                contact.getId(),
                contact.getFullName(),
                contact.getRelationship(),
                contact.getPhone(),
                contact.getAddress());
    }
}
