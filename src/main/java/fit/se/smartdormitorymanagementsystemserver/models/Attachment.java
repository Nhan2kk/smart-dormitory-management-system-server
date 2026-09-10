package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.AttachmentKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.Data;

@Data
@Entity
@Table(name = "attachments")
public class Attachment {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @Column(name = "original_name", nullable = false, length = 255)
    private String originalName;

    @Column(name = "cloudinary_public_id", nullable = false, unique = true, length = 500)
    private String cloudinaryPublicId;

    @Column(name = "cloudinary_url", nullable = false, length = 1000)
    private String cloudinaryUrl;

    /** {@code "image"} hoặc {@code "raw"} — cần lưu lại đúng giá trị Cloudinary đã dùng lúc upload
     * để xoá (destroy) đúng cách sau này. */
    @Column(name = "resource_type", nullable = false, length = 20)
    private String resourceType;

    @Column(name = "content_type", length = 150)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AttachmentKind kind;

    @Column(name = "uploaded_by", length = 36)
    private String uploadedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
