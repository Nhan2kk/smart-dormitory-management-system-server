package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@Entity
@Table(name = "room_utility_handover")
public class RoomUtilityHandover {
  @Id
  @Column(length = 36)
  private String id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "room_id", nullable = false, columnDefinition = "varchar(36)",
          foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Room room;

  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "previous_representative_id", nullable = true, columnDefinition = "varchar(36)",
          foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student previousRepresentative;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "representative_id", nullable = false, columnDefinition = "varchar(36)",
          foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private Student representative;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "actor_id", nullable = false, columnDefinition = "varchar(36)",
          foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
  @ToString.Exclude
  @EqualsAndHashCode.Exclude
  private User actor;

  @Column(nullable = false)
  private String action;

  private Instant createdAt;

    public String roomId() {
        return room == null ? null : room.getId();
    }

    public String previousRepresentativeId() {
        return previousRepresentative == null ? null : previousRepresentative.getId();
    }

    public String representativeId() {
        return representative == null ? null : representative.getId();
    }

    public String actorId() {
        return actor == null ? null : actor.getId();
    }
}
