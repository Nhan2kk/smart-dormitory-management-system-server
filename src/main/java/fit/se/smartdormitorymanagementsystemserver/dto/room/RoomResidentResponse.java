package fit.se.smartdormitorymanagementsystemserver.dto.room;

import java.time.LocalDate;

/** Sinh viên đang ở một giường (OCCUPIED) của phòng; {@code representative}: là trưởng phòng (đại diện điện nước). */
public record RoomResidentResponse(
        String studentId,
        String studentCode,
        String fullName,
        String gender,
        String phone,
        String email,
        String faculty,
        String className,
        String bedCode,
        LocalDate startDate,
        LocalDate endDate,
        boolean representative) {}
