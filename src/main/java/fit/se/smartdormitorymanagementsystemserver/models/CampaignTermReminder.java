package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/** Dấu đã gửi một mốc nhắc của kỳ lưu trú (chống nhắc trùng): kind NEXT_CAMPAIGN với mốc 45/30/14 ngày,
 * TERM_END_NOTICE với mốc 3 ngày. */
@Getter
@Setter
@Entity
@Table(
        name = "campaign_term_reminders",
        uniqueConstraints = @UniqueConstraint(columnNames = {"campaign_id", "kind", "milestone"}))
/** Lần nhắc sắp hết kỳ ở của đợt đăng ký. */
public class CampaignTermReminder {
    public static final String NEXT_CAMPAIGN = "NEXT_CAMPAIGN";
    public static final String TERM_END_NOTICE = "TERM_END_NOTICE";

    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "campaign_id", nullable = false, columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private RegistrationCampaign campaign;

    @Column(nullable = false, length = 30, columnDefinition = "varchar(30) default 'NEXT_CAMPAIGN'")
    private String kind = NEXT_CAMPAIGN;

    @Column(nullable = false)
    private int milestone;

    @Column(name = "sent_at", nullable = false)
    private OffsetDateTime sentAt;

    /** Trước khi lưu lần đầu: sinh id. */
    @PrePersist
    void onCreate() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        if (sentAt == null) {
            sentAt = OffsetDateTime.now(ZoneOffset.UTC);
        }
    }

    /** Id đợt đăng ký (đọc từ quan hệ, không nạp entity). */
    public String campaignId() {
        return campaign == null ? null : campaign.getId();
    }
}
