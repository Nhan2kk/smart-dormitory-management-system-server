package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Cấu hình quyền (bảng permission_configurations). */
@Data
@Entity
@Table(name = "permission_configurations")
public class PermissionConfiguration {
    @Id
    @Column(length = 50, nullable = false, updatable = false)
    private String id;

    @Column(name = "initialized_at", nullable = false, updatable = false)
    private OffsetDateTime initializedAt = OffsetDateTime.now(ZoneOffset.UTC);

    /** Inverse side of RolePermission.configuration; ownership and writes remain on the child. */
    @OneToMany(mappedBy = "configuration", fetch = FetchType.LAZY)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<RolePermission> rolePermissions = new ArrayList<>();

}
