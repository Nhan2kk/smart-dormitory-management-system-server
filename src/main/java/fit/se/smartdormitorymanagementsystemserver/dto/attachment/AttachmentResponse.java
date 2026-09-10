package fit.se.smartdormitorymanagementsystemserver.dto.attachment;

import fit.se.smartdormitorymanagementsystemserver.models.Attachment;

public record AttachmentResponse(
        String id, String name, String size, String kind, String url, String contentType) {

    public static AttachmentResponse from(Attachment attachment, String url) {
        return new AttachmentResponse(
                attachment.getId(),
                attachment.getOriginalName(),
                formatSize(attachment.getSizeBytes()),
                attachment.getKind().name().toLowerCase(),
                url,
                attachment.getContentType());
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
