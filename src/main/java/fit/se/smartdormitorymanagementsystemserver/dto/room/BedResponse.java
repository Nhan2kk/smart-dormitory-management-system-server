package fit.se.smartdormitorymanagementsystemserver.dto.room;

import fit.se.smartdormitorymanagementsystemserver.models.Bed;

/** Giường kèm sinh viên đang ở. */
public record BedResponse(String id, String code, String status, String studentId, String studentName) {

    /** Tạo dữ liệu trả về từ Bed. */
    public static BedResponse from(Bed bed, String studentName) {
        return new BedResponse(
                bed.getId(),
                bed.getCode(),
                bed.getStatus().name().toLowerCase(),
                bed.studentId(),
                studentName);
    }
}
