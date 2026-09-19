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

@RestController
@RequestMapping("/auth")
public class AuthController {
    private final AuthService authService;
    private final PasswordResetService passwordResetService;

    public AuthController(AuthService authService, PasswordResetService passwordResetService) {
        this.authService = authService;
        this.passwordResetService = passwordResetService;
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody AuthLoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody AuthRefreshRequest request) {
        return ResponseEntity.ok(authService.refresh(request));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody AuthLogoutRequest request) {
        authService.logout(request);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/session")
    public ResponseEntity<AuthUserResponse> getSession(Principal principal) {
        return ResponseEntity.ok(authService.getSession(principal.getName()));
    }

    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(
            Principal principal, @Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(principal.getName(), request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/password-reset/request")
    public ResponseEntity<PasswordResetStartResponse> startPasswordReset(
            @Valid @RequestBody PasswordResetStartRequest request) {
        return ResponseEntity.ok(passwordResetService.start(request));
    }

    @PostMapping("/password-reset/confirm")
    public ResponseEntity<Void> confirmPasswordReset(
            @Valid @RequestBody PasswordResetConfirmRequest request) {
        passwordResetService.confirm(request);
        return ResponseEntity.noContent().build();
    }
}
