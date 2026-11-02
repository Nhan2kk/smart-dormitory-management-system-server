package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.BillSourceType;
import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BillType;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Hóa đơn (lệ phí, bồi thường, quyết toán) (bảng bills). */
@Data
@Entity
@Table(name = "bills")
public class Bill {
    @Id
    @Column(length = 40, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Student student;

    @Column(name = "student_code", length = 30)
    private String studentCode;

    @Column(name = "student_name", length = 150)
    private String studentName;

    @Enumerated(EnumType.STRING)
    @Column(name = "bill_type", nullable = false, length = 30)
    private BillType billType;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 40)
    private BillSourceType sourceType;

    @Column(name = "source_id", nullable = false, length = 40)
    private String sourceId;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(name = "related_asset", length = 255)
    private String relatedAsset;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(name = "due_date")
    private OffsetDateTime dueDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BillStatus status = BillStatus.PENDING;

    @Column(name = "payment_method", length = 50)
    private String paymentMethod;

    @Column(name = "paid_at")
    private OffsetDateTime paidAt;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Trước khi lưu lần đầu: ghi thời điểm tạo, ghi thời điểm cập nhật. */
    @PrePersist
    void onCreate() {
        if (id == null || id.isBlank()) {
            id = "BILL-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        createdAt = now;
        updatedAt = now;
    }

    /** Trước khi cập nhật: ghi thời điểm cập nhật. */
    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    /** Id sinh viên (đọc từ quan hệ, không nạp entity). */
    public String studentId() {
        return student == null ? null : student.getId();
    }
}
