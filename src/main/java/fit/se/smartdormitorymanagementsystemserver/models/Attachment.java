package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.AttachmentKind;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Tệp đính kèm (bảng attachments). */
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

    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "uploaded_by", nullable = true, columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User uploader;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    /** Trước khi lưu lần đầu: sinh id, ghi thời điểm tạo. */
    @PrePersist
    void onCreate() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    /** Id người tải lên (đọc từ quan hệ, không nạp entity). */
    public String uploadedById() {
        return uploader == null ? null : uploader.getId();
    }
}
