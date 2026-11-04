package fit.se.smartdormitorymanagementsystemserver.models.chat;

/** Only populated from the server's validated upload record. */
public record ChatAttachment(String id, String url, String publicId, String fileName, String contentType, long size) {}
