package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import lombok.Data;

@Data
@Entity
@Table(name = "user_permission_configurations")
public class UserPermissionConfiguration {
    @Id
    @Column(name = "user_id", length = 36, nullable = false, updatable = false)
    private String userId;

    @Column(name = "configured_by", length = 36, nullable = false)
    private String configuredBy;

    @Column(name = "configured_at", nullable = false)
    private OffsetDateTime configuredAt;

    @PrePersist
    @PreUpdate
    void touch() {
        configuredAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
