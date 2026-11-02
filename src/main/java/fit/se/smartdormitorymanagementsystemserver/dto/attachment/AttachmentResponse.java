package fit.se.smartdormitorymanagementsystemserver.dto.attachment;

import fit.se.smartdormitorymanagementsystemserver.models.Attachment;

/** Tệp đã tải lên: tên, kích thước, loại, đường dẫn. */
public record AttachmentResponse(
        String id, String name, String size, String kind, String url, String contentType) {

    /** Tạo dữ liệu trả về từ Attachment. */
    public static AttachmentResponse from(Attachment attachment, String url) {
        return new AttachmentResponse(
                attachment.getId(),
                attachment.getOriginalName(),
                formatSize(attachment.getSizeBytes()),
                attachment.getKind().name().toLowerCase(),
                url,
                attachment.getContentType());
    }

    /** Kích thước tệp dạng dễ đọc (B, KB, MB). */
    private static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024) {
            return String.format("%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        return String.format("%.1f MB", mb);
    }
}
