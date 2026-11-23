package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.AuthClient;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Refresh token đăng nhập (bảng refresh_tokens). */
@Data
@Entity
@Table(name = "refresh_tokens", indexes = @Index(name = "idx_refresh_tokens_parent_id", columnList = "parent_id"))
public class RefreshToken {
    @Id
    @Column(length = 36, nullable = false, updatable = false)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User user;

    @Column(name = "token_hash", nullable = false, unique = true, length = 128)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private OffsetDateTime expiresAt;

    /** Bị thu hồi hẳn (đăng xuất, đổi/đặt lại mật khẩu); khác với đã đổi sang token mới. */
    @Column(nullable = false)
    private boolean revoked = false;

    /** Token cũ hơn đã đổi ra token này (null nếu cấp khi đăng nhập). */
    @Column(name = "parent_id", length = 36)
    private String parentId;

    /**
     * Lần đầu đem token này đi làm mới. Token đã đổi vẫn dùng lại được chừng nào chưa token con nào được dùng
     * hay thu hồi: máy mất phản hồi làm mới (mất mạng, tắt tab) hoặc hai lượt làm mới chạy cùng lúc không bị đăng xuất.
     */
    @Column(name = "rotated_at")
    private OffsetDateTime rotatedAt;

    /** Phiên mobile mà token thuộc về (giữ nguyên qua các lần làm mới); null với web. */
    @Column(name = "session_id", length = 36)
    private String sessionId;

    /** Ứng dụng đã đăng nhập; token làm mới giữ nguyên để giữ đúng thời hạn web / mobile. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "VARCHAR(20) NOT NULL DEFAULT 'WEB'")
    private AuthClient client = AuthClient.WEB;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    /** Trước khi lưu lần đầu: sinh id, ghi thời điểm tạo. */
    @PrePersist
    void prePersist() {
        if (id == null || id.isBlank()) {
            id = UUID.randomUUID().toString();
        }
        if (createdAt == null) {
            createdAt = OffsetDateTime.now(ZoneOffset.UTC);
        }
    }
}
