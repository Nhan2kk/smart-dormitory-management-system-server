package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Tài khoản điện nước của phòng (bảng room_utility_account). */
@Data
@Entity
@Table(name = "room_utility_account")
public class RoomUtilityAccount {
  @Id
  @Column(length = 36)
  private String roomId;

  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @MapsId
  @JoinColumn(name = "room_id", nullable = false, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Room room;

  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "representative_id", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student representative;

  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "proposed_representative_id", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student proposedRepresentative;

  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "proposed_by", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private User proposedBy;

  private Instant lastClosedAt;
  private Instant debtConfirmedAt;

  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "debt_confirmed_by", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private User debtConfirmedBy;

  @Column(columnDefinition = "TEXT")
  private String debtResolution;

  /** Null until first persist lets Spring Data identify a new account with an assigned shared ID. */
  @Version
  @Column(nullable = false)
  private Long version;

    /** Gán phòng và đồng bộ khóa chính (id phòng) của tài khoản điện nước. */
    public void setRoom(Room room) {
        this.room = room;
        this.roomId = room == null ? null : room.getId();
    }

    /** Id phòng (đọc từ quan hệ, không nạp entity). */
    public String roomId() {
        return roomId;
    }

    /** Id trưởng phòng (đọc từ quan hệ, không nạp entity). */
    public String representativeId() {
        return representative == null ? null : representative.getId();
    }

    /** Id người được đề nghị làm trưởng phòng (đọc từ quan hệ, không nạp entity). */
    public String proposedRepresentativeId() {
        return proposedRepresentative == null ? null : proposedRepresentative.getId();
    }

    /** Id người đề nghị (đọc từ quan hệ, không nạp entity). */
    public String proposedById() {
        return proposedBy == null ? null : proposedBy.getId();
    }

    /** Id người xác nhận công nợ (đọc từ quan hệ, không nạp entity). */
    public String debtConfirmedById() {
        return debtConfirmedBy == null ? null : debtConfirmedBy.getId();
    }
}
