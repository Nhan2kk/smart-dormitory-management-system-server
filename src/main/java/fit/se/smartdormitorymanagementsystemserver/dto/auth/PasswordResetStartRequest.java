package fit.se.smartdormitorymanagementsystemserver.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Tài khoản/email cần đặt lại mật khẩu. Có {@code username} (MSSV / mã nhân viên) thì server kiểm tra email đúng là
 * email của tài khoản đó và báo lỗi nếu không khớp; không có thì giữ cách cũ (không tiết lộ email nào tồn tại).
 */
public record PasswordResetStartRequest(
        @NotBlank(message = "Email là bắt buộc")
                @Size(max = 150, message = "Email không hợp lệ")
                String email,
        @Size(max = 100, message = "Tên đăng nhập không hợp lệ") String username) {}
