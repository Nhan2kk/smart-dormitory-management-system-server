package fit.se.smartdormitorymanagementsystemserver.dto.common;

import fit.se.smartdormitorymanagementsystemserver.models.Attachment;

/** Thông tin rút gọn của tệp đính kèm. */
public record AttachmentSummaryResponse(String id, String name, String size, String kind, String url) {

    /** Tạo dữ liệu trả về từ Attachment. */
    public static AttachmentSummaryResponse from(Attachment attachment, String url) {
        return new AttachmentSummaryResponse(
                attachment.getId(),
                attachment.getOriginalName(),
                formatSize(attachment.getSizeBytes()),
                attachment.getKind().name().toLowerCase(),
                url);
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
