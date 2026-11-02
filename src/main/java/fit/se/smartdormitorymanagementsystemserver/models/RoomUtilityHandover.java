package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Bàn giao trưởng phòng (bảng room_utility_handover). */
@Data
@Entity
@Table(name = "room_utility_handover")
public class RoomUtilityHandover {
  @Id
  @Column(length = 36)
  private String id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "room_id", nullable = false, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Room room;

  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "previous_representative_id", nullable = true, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student previousRepresentative;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "representative_id", nullable = false, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student representative;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "actor_id", nullable = false, columnDefinition = "varchar(36)")
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private User actor;

  @Column(nullable = false)
  private String action;

  private Instant createdAt;

    /** Id phòng (đọc từ quan hệ, không nạp entity). */
    public String roomId() {
        return room == null ? null : room.getId();
    }

    /** Id trưởng phòng trước đó (đọc từ quan hệ, không nạp entity). */
    public String previousRepresentativeId() {
        return previousRepresentative == null ? null : previousRepresentative.getId();
    }

    /** Id trưởng phòng (đọc từ quan hệ, không nạp entity). */
    public String representativeId() {
        return representative == null ? null : representative.getId();
    }

    /** Id người thực hiện (đọc từ quan hệ, không nạp entity). */
    public String actorId() {
        return actor == null ? null : actor.getId();
    }
}
