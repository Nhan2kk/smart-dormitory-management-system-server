package fit.se.smartdormitorymanagementsystemserver.dto.common;

import fit.se.smartdormitorymanagementsystemserver.models.Attachment;

public record AttachmentSummaryResponse(String id, String name, String size, String kind, String url) {

    public static AttachmentSummaryResponse from(Attachment attachment, String url) {
        return new AttachmentSummaryResponse(
                attachment.getId(),
                attachment.getOriginalName(),
                formatSize(attachment.getSizeBytes()),
                attachment.getKind().name().toLowerCase(),
                url);
    }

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
