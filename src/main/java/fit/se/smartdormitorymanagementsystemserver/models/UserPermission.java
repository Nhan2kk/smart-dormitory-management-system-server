package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@Entity
@Table(
        name = "user_permissions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_permission",
                columnNames = {"user_id", "permission_code"}))
public class UserPermission {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, columnDefinition = "varchar(36)",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User user;

    @Column(name = "permission_code", nullable = false, length = 100)
    private String permissionCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "granted_by", nullable = false, columnDefinition = "varchar(36)",
            foreignKey = @ForeignKey(ConstraintMode.NO_CONSTRAINT))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User grantedBy;

    @Column(name = "granted_at", nullable = false)
    private OffsetDateTime grantedAt;

    @PrePersist
    void prePersist() {
        if (id == null || id.isBlank()) id = UUID.randomUUID().toString();
        if (grantedAt == null) grantedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public String userId() {
        return user == null ? null : user.getId();
    }

    public String grantedById() {
        return grantedBy == null ? null : grantedBy.getId();
    }
}
