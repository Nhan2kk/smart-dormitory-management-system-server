package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Data;

@Data
@Entity
@Table(name = "room_utility_account")
public class RoomUtilityAccount {
  @Id
  @Column(length = 36)
  private String roomId;

  @Column(length = 36)
  private String representativeId;

  @Column(length = 36)
  private String proposedRepresentativeId;

  @Column(length = 36)
  private String proposedBy;

  private Instant lastClosedAt;
  private Instant debtConfirmedAt;

  @Column(length = 36)
  private String debtConfirmedBy;

  @Column(columnDefinition = "TEXT")
  private String debtResolution;

  @Version private long version;
}
