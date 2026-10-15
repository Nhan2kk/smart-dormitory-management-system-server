package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;

@Data
@Entity
@Table(name = "room_utility_handover")
public class RoomUtilityHandover {
  @Id
  @Column(length = 36)
  private String id;

  @Column(nullable = false, length = 36)
  private String roomId;

  @Column(length = 36)
  private String previousRepresentativeId;

  @Column(nullable = false, length = 36)
  private String representativeId;

  @Column(nullable = false, length = 36)
  private String actorId;

  @Column(nullable = false)
  private String action;

  private Instant createdAt;
}
