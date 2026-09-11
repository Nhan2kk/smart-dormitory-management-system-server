package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import lombok.Data;

@Data
@Entity
@Table(name = "permission_configurations")
public class PermissionConfiguration {
    @Id
    @Column(length = 50, nullable = false, updatable = false)
    private String id;

    @Column(name = "initialized_at", nullable = false, updatable = false)
    private OffsetDateTime initializedAt = OffsetDateTime.now(ZoneOffset.UTC);
}
