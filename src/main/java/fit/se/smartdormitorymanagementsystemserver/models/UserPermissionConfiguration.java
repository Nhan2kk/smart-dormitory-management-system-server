package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@Entity
@Table(name = "user_permission_configurations")
public class UserPermissionConfiguration {
    @Id
    @Column(name = "user_id", length = 36, nullable = false, updatable = false)
    private String userId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId
    @JoinColumn(name = "user_id", nullable = false, columnDefinition = "varchar(36)",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "configured_by", nullable = false, columnDefinition = "varchar(36)",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User configuredBy;

    @Column(name = "configured_at", nullable = false)
    private OffsetDateTime configuredAt;

    @PrePersist
    @PreUpdate
    void touch() {
        configuredAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void setUser(User user) {
        this.user = user;
        this.userId = user == null ? null : user.getId();
    }

    public String userId() {
        return userId;
    }

    public String configuredById() {
        return configuredBy == null ? null : configuredBy.getId();
    }
}
