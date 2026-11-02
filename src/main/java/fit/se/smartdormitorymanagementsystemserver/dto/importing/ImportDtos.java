package fit.se.smartdormitorymanagementsystemserver.dto.importing;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;

/** Request/response nhập danh sách từ file. */
public final class ImportDtos {
    /** Lớp gom DTO, không tạo đối tượng. */
    private ImportDtos() {}

    /** Các dòng FE đã đọc từ file (khóa = tên trường); {@code dryRun} chỉ kiểm tra, không ghi. */
    public record Request(
            @NotBlank @Pattern(regexp = "CREATE_ONLY|UPSERT") String mode,
            boolean dryRun,
            @NotEmpty @Size(max = 1000) List<@NotNull Map<String, Object>> rows) {}

    /** Lỗi của một dòng khi nhập Excel. */
    public record RowError(
            @Min(1) int rowNumber,
            @Size(max = 100) String code,
            @Size(max = 150) String field,
            @Size(max = 2000) String reason) {}

    /** Mật khẩu tự sinh khi nhập nhân viên, chỉ trả một lần. */
    public record Credential(String username, String temporaryPassword) {}

    /** Kết quả nhập Excel: số dòng thành công và danh sách lỗi. */
    public record Result(
            int total,
            int created,
            int updated,
            int skipped,
            boolean dryRun,
            List<RowError> errors,
            List<Credential> credentials) {}

    /** Danh sách lỗi cần xuất ra file Excel. */
    public record ErrorExport(@NotEmpty @Size(max = 1000) List<@Valid RowError> errors) {}
}
