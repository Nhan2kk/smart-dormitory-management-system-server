package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Data;

@Data
@Entity
@Table(name = "check_in_records")
public class CheckInRecord {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registration_id", nullable = false)
    private Registration registration;

    /** Id của sinh viên (users.id). Không dùng FK ràng buộc cứng, cùng lý do với Bed.studentId. */
    @Column(name = "student_id", nullable = false, length = 36)
    private String studentId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id", nullable = false)
    private Room room;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bed_id", nullable = false)
    private Bed bed;

    @Column(name = "expected_check_in_date", nullable = false)
    private LocalDate expectedCheckInDate;

    @Column(name = "actual_check_in_date")
    private OffsetDateTime actualCheckInDate;

    @Column(name = "stay_start_date", nullable = false)
    private LocalDate stayStartDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CheckInStatus status = CheckInStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "check_in_type", nullable = false, length = 20)
    private CheckInType checkInType = CheckInType.REGISTRATION;

    /** Chỉ có giá trị khi checkInType = ROOM_TRANSFER. Unique: 1 yêu cầu chuyển phòng ↔ tối đa 1 biên bản. */
    @Column(name = "room_transfer_request_id", length = 40)
    private String roomTransferRequestId;

    @Column(name = "initial_electricity")
    private Integer initialElectricity;

    @Column(name = "initial_water")
    private Integer initialWater;

    @Column(name = "deposit_paid", precision = 14, scale = 2)
    private BigDecimal depositPaid;

    @Column(name = "has_signature", nullable = false)
    private boolean hasSignature;

    /** Đã nhắc "chưa nhận phòng sau 7 ngày" (chỉ nhắc một lần). */
    @Column(name = "reminded_at")
    private OffsetDateTime remindedAt;

    @Column(name = "locked_at")
    private OffsetDateTime lockedAt;

    @OneToMany(mappedBy = "checkInRecord", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<CheckInAssetEvaluation> assetEvaluations = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    void onCreate() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
