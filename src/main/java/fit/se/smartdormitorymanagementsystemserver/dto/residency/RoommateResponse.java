package fit.se.smartdormitorymanagementsystemserver.dto.residency;

/** Sinh viên đang ở cùng phòng với sinh viên hiện tại; chỉ gồm thông tin cơ bản, không có liên hệ cá nhân. */
public record RoommateResponse(
        String studentId,
        String studentCode,
        String fullName,
        String gender,
        String faculty,
        String className,
        String avatarUrl,
        String bedCode,
        boolean me,
        boolean representative) {}
