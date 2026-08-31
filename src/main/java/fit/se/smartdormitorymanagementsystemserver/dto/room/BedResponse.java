package fit.se.smartdormitorymanagementsystemserver.dto.room;

import fit.se.smartdormitorymanagementsystemserver.models.Bed;

public record BedResponse(String id, String code, String status, String studentId, String studentName) {

    public static BedResponse from(Bed bed, String studentName) {
        return new BedResponse(
                bed.getId(),
                bed.getCode(),
                bed.getStatus().name().toLowerCase(),
                bed.getStudentId(),
                studentName);
    }
}
