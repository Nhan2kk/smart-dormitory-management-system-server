package fit.se.smartdormitorymanagementsystemserver.dto.common;

import fit.se.smartdormitorymanagementsystemserver.models.Student;

/** Thông tin sinh viên nhận hoàn tiền: định danh + tài khoản ngân hàng để BQL chuyển khoản (FE có nút copy số tài khoản).
 * Các trường tài khoản null nếu sinh viên chưa cập nhật. */
public record RefundRecipientResponse(
        String studentId,
        String studentCode,
        String fullName,
        String faculty,
        String className,
        String phone,
        String email,
        String accountHolder,
        String accountNumber,
        String bankName,
        String bankBranch) {

    /** Thông tin nhận hoàn tiền từ hồ sơ sinh viên. */
    public static RefundRecipientResponse from(Student student) {
        return new RefundRecipientResponse(
                student.getId(),
                student.getStudentCode(),
                student.getFullName(),
                student.getFaculty(),
                student.getCourse(),
                student.getPhone(),
                student.getEmail(),
                student.getAccountHolder(),
                student.getAccountNumber(),
                student.getBankName(),
                student.getBankBranch());
    }
}
