package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** 1 lần sinh viên `confirm` kết quả sửa chữa — append-only, mỗi lần gọi
 * `PUT /support-maintenance-requests/{id}/confirm` tạo 1 bản ghi mới (không ghi đè), để giữ đầy đủ
 * lịch sử qua nhiều lần "chưa sửa chữa xong" (reopened). */
@Data
@Entity
@Table(name = "support_maintenance_feedback_history")
public class SupportMaintenanceFeedback {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private SupportMaintenanceRequest request;

    @Column(nullable = false, length = 20)
    private String result;

    @Column(columnDefinition = "TEXT")
    private String note;

    @ElementCollection
    @CollectionTable(
            name = "support_maintenance_feedback_attachments",
            joinColumns = @JoinColumn(name = "feedback_id"))
    @Column(name = "attachment_id", length = 36)
    private List<String> attachmentIds = new ArrayList<>();

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private OffsetDateTime occurredAt;

    /** Trước khi lưu lần đầu: sinh id. */
    @PrePersist
    void onCreate() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        if (occurredAt == null) {
            occurredAt = OffsetDateTime.now(ZoneOffset.UTC);
        }
    }
}
