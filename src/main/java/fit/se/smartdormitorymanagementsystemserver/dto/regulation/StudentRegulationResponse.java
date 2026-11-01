package fit.se.smartdormitorymanagementsystemserver.dto.regulation;

import java.time.OffsetDateTime;

/** Văn bản nội quy đã công bố dành cho sinh viên: chỉ các trường cần để xem, không có thông tin xử lý AI. */
public record StudentRegulationResponse(
        String id,
        String title,
        String categoryName,
        String fileUrl,
        String contentType,
        OffsetDateTime updatedAt) {
    public static StudentRegulationResponse from(RegulationDocumentResponse document) {
        return new StudentRegulationResponse(
                document.id(),
                document.title(),
                document.categoryName(),
                document.fileUrl(),
                document.contentType(),
                document.updatedAt());
    }
}
