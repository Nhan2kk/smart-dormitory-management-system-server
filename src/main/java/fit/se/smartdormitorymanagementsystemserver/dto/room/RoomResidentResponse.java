package fit.se.smartdormitorymanagementsystemserver.dto.room;

import java.time.LocalDate;

/** Sinh viên đang ở một giường (OCCUPIED) của phòng. */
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
        LocalDate endDate) {}
