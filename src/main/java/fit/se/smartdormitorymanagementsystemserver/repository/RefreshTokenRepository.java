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

    /** Thu hồi mọi refresh token còn hiệu lực của một tài khoản; trả số token đã thu hồi. */
    @Modifying
    @Query("update RefreshToken token set token.revoked = true where token.user.id = :userId and token.revoked = false")
    int revokeAllByUserId(@Param("userId") String userId);
}
