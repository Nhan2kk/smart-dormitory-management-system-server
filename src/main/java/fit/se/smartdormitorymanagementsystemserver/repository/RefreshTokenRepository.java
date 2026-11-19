package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RefreshToken;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu refresh token đăng nhập (PostgreSQL). */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, String> {
    /** Bản ghi theo tokenHash và revoked = false và expiresAt sau tham số. */
    Optional<RefreshToken> findByTokenHashAndRevokedFalseAndExpiresAtAfter(
            String tokenHash, OffsetDateTime currentTime);

    /** Bản ghi theo tokenHash còn hạn, kể cả đã đổi sang token mới hoặc đã thu hồi. */
    Optional<RefreshToken> findByTokenHashAndExpiresAtAfter(String tokenHash, OffsetDateTime currentTime);

    /** Có token con nào của {@code parentId} đã được dùng để làm mới hoặc đã bị thu hồi. */
    @Query("select count(token) > 0 from RefreshToken token where token.parentId = :parentId"
            + " and (token.rotatedAt is not null or token.revoked = true)")
    boolean existsConsumedChild(@Param("parentId") String parentId);

    /** Thu hồi mọi refresh token còn hiệu lực của một tài khoản; trả số token đã thu hồi. */
    @Modifying
    @Query("update RefreshToken token set token.revoked = true where token.user.id = :userId and token.revoked = false")
    int revokeAllByUserId(@Param("userId") String userId);
}
