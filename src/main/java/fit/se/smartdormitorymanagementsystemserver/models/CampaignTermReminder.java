package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/** Dấu đã gửi một mốc nhắc của kỳ lưu trú (chống nhắc trùng): kind NEXT_CAMPAIGN với mốc 45/30/14 ngày,
 * TERM_END_NOTICE với mốc 3 ngày. */
@Getter
@Setter
@Entity
@Table(
        name = "campaign_term_reminders",
        uniqueConstraints = @UniqueConstraint(columnNames = {"campaign_id", "kind", "milestone"}))
public class CampaignTermReminder {
    public static final String NEXT_CAMPAIGN = "NEXT_CAMPAIGN";
    public static final String TERM_END_NOTICE = "TERM_END_NOTICE";

    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @Column(name = "campaign_id", nullable = false, length = 36)
    private String campaignId;

    @Column(nullable = false, length = 30, columnDefinition = "varchar(30) default 'NEXT_CAMPAIGN'")
    private String kind = NEXT_CAMPAIGN;

    @Column(nullable = false)
    private int milestone;

    @Column(name = "sent_at", nullable = false)
    private OffsetDateTime sentAt;

    @PrePersist
    void onCreate() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        if (sentAt == null) {
            sentAt = OffsetDateTime.now(ZoneOffset.UTC);
        }
    }
}
