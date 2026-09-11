package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthLoginRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthLogoutRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthRefreshRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.auth.AuthUserResponse;
import fit.se.smartdormitorymanagementsystemserver.service.AuthService;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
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

    @GetMapping("/session")
    public ResponseEntity<AuthUserResponse> getSession(Principal principal) {
        return ResponseEntity.ok(authService.getSession(principal.getName()));
    }
}
