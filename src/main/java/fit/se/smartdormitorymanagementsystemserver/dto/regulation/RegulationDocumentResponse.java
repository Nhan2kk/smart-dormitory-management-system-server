package fit.se.smartdormitorymanagementsystemserver.dto.regulation;

import fit.se.smartdormitorymanagementsystemserver.enums.RegulationStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RegulationDocument;
import java.time.OffsetDateTime;

/** Văn bản nội quy kèm danh mục và trạng thái xử lý. */
public record RegulationDocumentResponse(
        String id,
        String title,
        String categoryId,
        String categoryName,
        String originalFilename,
        String contentType,
        long sizeBytes,
        String checksum,
        String fileUrl,
        String aiDocumentId,
        int aiVersion,
        int chunkCount,
        String aiError,
        RegulationStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {
    /** Tạo dữ liệu trả về từ RegulationDocument. */
    public static RegulationDocumentResponse from(RegulationDocument document) {
        return new RegulationDocumentResponse(
                document.getId(), document.getTitle(), document.getCategory().getId(),
                document.getCategory().getName(), document.getOriginalFilename(),
                document.getContentType(), document.getSizeBytes(), document.getChecksum(),
                document.getCloudinaryUrl(), document.getAiDocumentId(), document.getAiVersion(),
                document.getChunkCount(), document.getAiError(), document.getStatus(),
                document.getCreatedAt(), document.getUpdatedAt());
    }
}
