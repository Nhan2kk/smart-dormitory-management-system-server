package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomTransferStatus;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Data;

@Data
@Entity
@Table(name = "room_transfer_requests")
public class RoomTransferRequest {
    @Id
    @Column(length = 40, nullable = false, updatable = false)
    private String id;

    @Column(name = "student_id", nullable = false, length = 36)
    private String studentId;

    @Column(name = "student_code", length = 30)
    private String studentCode;

    @Column(name = "student_name", length = 150)
    private String studentName;

    @Column(length = 150)
    private String faculty;

    @Column(name = "class_name", length = 50)
    private String className;

    @Column(length = 20)
    private String phone;

    @Column(length = 150)
    private String email;

    @Column(name = "submitted_at", nullable = false)
    private OffsetDateTime submittedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RoomTransferStatus status = RoomTransferStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_building_id")
    private Building currentBuilding;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_floor_id")
    private Floor currentFloor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_room_id")
    private Room currentRoom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_bed_id")
    private Bed currentBed;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "desired_building_id", nullable = false)
    private Building desiredBuilding;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "desired_floor_id")
    private Floor desiredFloor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "desired_room_id", nullable = false)
    private Room desiredRoom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "desired_bed_id", nullable = false)
    private Bed desiredBed;

    @Column(nullable = false, length = 500)
    private String reason;

    @ElementCollection
    @CollectionTable(
            name = "room_transfer_request_attachments",
            joinColumns = @JoinColumn(name = "request_id"))
    @Column(name = "attachment_id", length = 36)
    private List<String> attachmentIds = new ArrayList<>();

    @Column(name = "processed_note", columnDefinition = "TEXT")
    private String processedNote;

    @Column(name = "processed_by", length = 100)
    private String processedBy;

    @Column(name = "processed_at")
    private OffsetDateTime processedAt;

    @Column(name = "origin_check_in_id", length = 36)
    private String originCheckInId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    void onCreate() {
        if (id == null || id.isBlank()) {
            String prefix = originCheckInId != null ? "YCCP-CI-" : "YCCP-";
            id = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (submittedAt == null) {
            submittedAt = now;
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
