package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthLoginRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthLogoutRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthRefreshRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthUserResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.ChangePasswordRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.PasswordResetConfirmRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.PasswordResetStartRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.PasswordResetStartResponse;
import fit.se.smartdormitorymanagementsystemserver.service.AuthService;
import fit.se.smartdormitorymanagementsystemserver.service.PasswordResetService;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API xác thực: đăng nhập, làm mới token, đăng xuất, đổi và đặt lại mật khẩu. */
@RestController
@RequestMapping("/auth")
public class AuthController {
    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    /** Tạo controller dùng service xác thực và đặt lại mật khẩu. */
    public AuthController(AuthService authService, PasswordResetService passwordResetService) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
    }

    /** Đăng nhập bằng tên đăng nhập/mật khẩu, trả access token và refresh token. */
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody AuthLoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    /** Cấp access token mới từ refresh token còn hiệu lực. */
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody AuthRefreshRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    /** Đăng xuất: thu hồi refresh token. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody AuthLogoutRequest request) {
        authService.logout(request);
        return ResponseEntity.ok().build();
    }

    /** Thông tin tài khoản đang đăng nhập (vai trò, quyền). */
    @PostMapping("/session")
    public ResponseEntity<AuthUserResponse> getSession(Principal principal) {
        return ResponseEntity.ok(authService.getSession(principal.getName()));
    }

    /** Đổi mật khẩu của tài khoản đang đăng nhập. */
    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(
            Principal principal, @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(principal.getName(), request);
        return ResponseEntity.noContent().build();
    }

    /** Bắt đầu quên mật khẩu: gửi mã xác nhận qua email. */
    @PostMapping("/password-reset/request")
    public ResponseEntity<PasswordResetStartResponse> startPasswordReset(
            @Valid @RequestBody PasswordResetStartRequest request) {
        return ResponseEntity.ok(passwordResetService.start(request));
    }

    /** Xác nhận mã và đặt mật khẩu mới. */
    @PostMapping("/password-reset/confirm")
    public ResponseEntity<Void> confirmPasswordReset(
            @Valid @RequestBody PasswordResetConfirmRequest request) {
        passwordResetService.confirm(request);
        return ResponseEntity.noContent().build();
    }
}
