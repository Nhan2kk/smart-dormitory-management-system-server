package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInType;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Biên bản nhận phòng (bảng check_in_records). */
@Data
@Entity
@Table(name = "check_in_records")
public class CheckInRecord {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registration_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Registration registration;

    /** Id của sinh viên (users.id). Quan hệ tới students.user_id; chưa thêm FK vật lý ở giai đoạn 1. */
    @Column(name = "student_id", length = 36, nullable = false)
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private String legacyStudentId;

    @Column(name = "room_id", length = 36, nullable = false)
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private String legacyRoomId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bed_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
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
    @ManyToOne(fetch = FetchType.LAZY, optional = true)
    @JoinColumn(name = "room_transfer_request_id", nullable = true, columnDefinition = "varchar(40)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private RoomTransferRequest roomTransferRequest;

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
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<CheckInAssetEvaluation> assetEvaluations = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Trước khi lưu lần đầu: sinh id, ghi thời điểm tạo, ghi thời điểm cập nhật. */
    @PrePersist
    void onCreate() {
        syncLegacyLocation();
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        createdAt = now;
        updatedAt = now;
    }

    /** Trước khi cập nhật: ghi thời điểm cập nhật. */
    @PreUpdate
    void onUpdate() {
        syncLegacyLocation();
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    /** Id sinh viên (đọc từ quan hệ, không nạp entity). */
    public String studentId() {
        return getStudent() == null ? null : getStudent().getId();
    }

    /** Id yêu cầu chuyển phòng (đọc từ quan hệ, không nạp entity). */
    public String roomTransferRequestId() {
        return roomTransferRequest == null ? null : roomTransferRequest.getId();
    }
    public Student getStudent() {
        return registration == null ? null : registration.getStudent();
    }

    public Room getRoom() {
        return bed == null ? null : bed.getRoom();
    }

    private void syncLegacyLocation() {
        legacyStudentId = studentId();
        legacyRoomId = getRoom() == null ? null : getRoom().getId();
    }
}
