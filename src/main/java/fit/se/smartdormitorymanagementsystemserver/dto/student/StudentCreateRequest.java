package fit.se.smartdormitorymanagementsystemserver.dto.student;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Hồ sơ sinh viên mới (thêm thủ công hoặc một dòng trong file nhập).
 * Tài khoản đăng nhập là mã sinh viên, mật khẩu ban đầu cũng là mã sinh viên.
 */
public record StudentCreateRequest(
        @NotBlank(message = "Mã sinh viên không được để trống")
                @Size(max = 30, message = "Mã sinh viên tối đa 30 ký tự")
                @Pattern(regexp = "^[A-Za-z0-9]+$", message = "Mã sinh viên chỉ gồm chữ và số")
                String studentCode,
        @NotBlank(message = "Họ tên không được để trống")
                @Size(max = 150, message = "Họ tên tối đa 150 ký tự")
                String fullName,
        @NotBlank(message = "Giới tính không được để trống")
                @Pattern(regexp = "^(male|female|other)$", message = "Giới tính không hợp lệ")
                String gender,
        @Past(message = "Ngày sinh phải trước hôm nay") LocalDate dateOfBirth,
        @Pattern(regexp = "^(\\d{9}|\\d{12})$", message = "CCCD phải gồm 9 hoặc 12 chữ số") String cccd,
        @Email(message = "Email không hợp lệ") @Size(max = 150, message = "Email tối đa 150 ký tự") String email,
        @Pattern(regexp = "^0\\d{9,10}$", message = "Số điện thoại phải gồm 10–11 số, bắt đầu bằng 0")
                String phone,
        @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự") String address,
        @Size(max = 150, message = "Khoa tối đa 150 ký tự") String faculty,
        @Size(max = 150, message = "Ngành tối đa 150 ký tự") String major,
        @Size(max = 100, message = "Lớp tối đa 100 ký tự") String className,
        @Size(max = 50, message = "Khóa học tối đa 50 ký tự") String course,
        @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự") String notes) {}
