package fit.se.smartdormitorymanagementsystemserver.dto.employee;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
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
            String buildingId,
            String sortBy,
            String sortDirection) {
        public Search {
            page = page == null ? 0 : page;
            size = size == null ? 10 : size;
        }

        /** Bộ lọc mặc định khi client không gửi body (trang đầu, kích thước mặc định). */
        public static Search defaults() {
            return new Search(null, null, null, null, null, null, null, null, null);
        }
    }

    /**
     * Hồ sơ tạo/sửa nhân viên: mã, họ tên, vai trò và phòng ban (tùy chọn, null thì giữ nguyên). Mã nhân viên cũng là
     * tên đăng nhập: chỉ dùng khi tạo mới, để trống thì hệ thống tự sinh; khi sửa thì bỏ qua. Các thông tin khác không lưu.
     */
    public record Request(
            @Size(max = 30)
                    @Pattern(regexp = "^$|^[A-Za-z0-9._-]{3,30}$",
                            message = "Mã nhân viên gồm 3-30 ký tự chữ, số, dấu chấm, gạch ngang hoặc gạch dưới")
                    String employeeCode,
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Pattern(regexp = "ADMIN|EMPLOYEE") String role,
            @Size(max = 100) String department) {}

    /** Trạng thái làm việc mới của nhân viên. */
    public record Status(
            @NotBlank String id,
            @NotBlank @Pattern(regexp = "(?i)ACTIVE|INACTIVE") String status,
            @NotBlank String reason) {}

    /** Tài khoản vừa tạo/đặt lại: tên đăng nhập là mã nhân viên, {@code temporaryPassword} là mật khẩu mặc định. */
    public record Created(EmployeeResponse employee, String temporaryPassword) {}

    /** Số nhân viên theo trạng thái. */
    public record Statistics(long total, long active, long inactive) {}

    /** Tòa nhà nhân viên phụ trách. */
    public record Building(String id, String name) {}

    /** Chi tiết nhân viên kèm quyền. */
    public record Detail(EmployeeResponse employee, Set<String> permissions) {}
}
