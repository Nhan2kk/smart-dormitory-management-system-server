package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@Entity
@Table(
        name = "role_permissions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_role_permission",
                columnNames = {"role", "permission_code"}))
/** Quyền của vai trò. */
public class RolePermission {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private UserRole role;

    @Column(name = "permission_code", nullable = false, length = 100)
    private String permissionCode;

    /** Người cấp quyền; null khi hệ thống tự khởi tạo bộ quyền mặc định. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "granted_by_user_id", columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User grantedBy;

    /** Original audit value, including SYSTEM for automatically granted defaults. */
    @Column(name = "granted_by", nullable = false, length = 36)
    private String grantedByValue;

    /** Gán người cấp quyền; null nghĩa là hệ thống cấp (lưu giá trị cũ 'SYSTEM'). */
    public void setGrantedBy(User actor) {
        this.grantedBy = actor;
        this.grantedByValue = actor == null ? "SYSTEM" : actor.getId();
    }

    /** Bộ cấu hình RBAC của vai trò mà quyền này thuộc về. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "configuration_id", columnDefinition = "varchar(50)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private PermissionConfiguration configuration;

    @Column(name = "granted_at", nullable = false)
    private OffsetDateTime grantedAt;

    /** Trước khi lưu lần đầu: sinh id, ghi thời điểm cấp quyền. */
    @PrePersist
    void prePersist() {
        if (id == null || id.isBlank()) id = UUID.randomUUID().toString();
        if (grantedByValue == null) grantedByValue = "SYSTEM";
        if (grantedAt == null) grantedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    /** Id người cấp quyền (đọc từ quan hệ, không nạp entity). */
    public String grantedById() {
        return grantedBy == null ? null : grantedBy.getId();
    }

    /** Id cấu hình quyền (đọc từ quan hệ, không nạp entity). */
    public String configurationId() {
        return configuration == null ? null : configuration.getId();
    }
}
