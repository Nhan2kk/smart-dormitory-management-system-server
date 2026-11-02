package fit.se.smartdormitorymanagementsystemserver.dto.employee;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.Set;

/** Request/response của màn quản lý nhân viên. */
public final class EmployeeDtos {
    /** Lớp gom DTO, không tạo đối tượng. */
    private EmployeeDtos() {}

    /** Bộ lọc tìm nhân viên (từ khóa, chức vụ, trạng thái, phân trang). */
    public record Search(
            @Min(0) Integer page,
            @Min(1) @Max(100) Integer size,
            String keyword,
            String status,
            String role,
            String position,
            String buildingId) {
        public Search {
            page = page == null ? 0 : page;
            size = size == null ? 10 : size;
        }

        /** Bộ lọc mặc định khi client không gửi body (trang đầu, kích thước mặc định). */
        public static Search defaults() {
            return new Search(null, null, null, null, null, null, null);
        }
    }

    /** Hồ sơ tạo/sửa nhân viên. Bỏ trống mật khẩu khi tạo thì hệ thống sinh mật khẩu tạm. */
    public record Request(
            @NotBlank @Size(max = 100) String username,
            @NotBlank @Size(max = 150) String fullName,
            @Email @Size(max = 150) String email,
            @Size(max = 20) String phone,
            @Pattern(regexp = "male|female|other") String gender,
            LocalDate birthDate,
            @Size(max = 255) String address,
            @NotBlank @Size(max = 100) String position,
            @Size(max = 100) String department,
            LocalDate hiredDate,
            @NotBlank @Pattern(regexp = "ADMIN|EMPLOYEE") String role,
            @Size(min = 8, max = 72) String password,
            @Size(max = 100) Set<@NotBlank String> buildingIds) {}

    /** Trạng thái làm việc mới của nhân viên. */
    public record Status(
            @NotBlank String id,
            @NotBlank @Pattern(regexp = "(?i)ACTIVE|ON_LEAVE|INACTIVE") String status,
            @NotBlank String reason) {}

    /** {@code temporaryPassword} chỉ trả một lần khi hệ thống tự sinh mật khẩu. */
    public record Created(EmployeeResponse employee, String temporaryPassword) {}

    /** Số nhân viên theo trạng thái. */
    public record Statistics(long total, long active, long onLeave, long inactive) {}

    /** Tòa nhà nhân viên phụ trách. */
    public record Building(String id, String name) {}

    /** Chi tiết nhân viên kèm quyền. */
    public record Detail(EmployeeResponse employee, Set<String> permissions) {}
}
