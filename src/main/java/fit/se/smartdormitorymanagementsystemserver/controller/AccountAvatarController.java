package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.auth.AvatarResponse;
import fit.se.smartdormitorymanagementsystemserver.service.AvatarService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Ảnh đại diện của chính tài khoản đang đăng nhập (sinh viên, nhân viên, quản trị viên). */
@RestController
@RequestMapping("/auth/avatar")
@PreAuthorize("isAuthenticated()")
public class AccountAvatarController {
    private final AvatarService avatarService;

    /** Tạo controller dùng service ảnh đại diện. */
    public AccountAvatarController(AvatarService avatarService) {
        this.avatarService = avatarService;
    }

    /** Đổi ảnh đại diện (multipart, field {@code file}). */
    @PostMapping
    public ResponseEntity<AvatarResponse> change(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(avatarService.change(file));
    }

    /** Gỡ ảnh đại diện. */
    @PostMapping("/remove")
    public ResponseEntity<AvatarResponse> remove() {
        return ResponseEntity.ok(avatarService.remove());
    }
}
