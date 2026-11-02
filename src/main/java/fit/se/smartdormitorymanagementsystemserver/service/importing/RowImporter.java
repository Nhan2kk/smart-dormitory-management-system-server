package fit.se.smartdormitorymanagementsystemserver.service.importing;

import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos.Credential;
import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos.Request;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Nhập một dòng của một loại danh sách. Mỗi dòng chạy trong transaction riêng và gọi lại service nghiệp vụ, nên
 * mọi ràng buộc được kiểm tra lại đúng như khi thao tác trên form; lỗi dòng này không ảnh hưởng dòng khác.
 */
abstract class RowImporter {
    /** Thông tin dùng chung của một lần nhập. */
    record Context(Request request, FacilityLocationIndex locations, List<Credential> credentials) {
        /** Chỉ kiểm tra, không ghi dữ liệu. */
        boolean dryRun() {
            return request.dryRun();
        }

        /** CREATE_ONLY không cho ghi đè bản ghi đã có. */
        void assertMode(boolean exists) {
            if (exists && "CREATE_ONLY".equals(request.mode())) {
                throw ImportRow.invalid("Mã đã tồn tại trong hệ thống", "CODE_EXISTS");
            }
        }
    }

    private final Validator validator;

    /** Bộ nhập dùng validator để kiểm tra DTO. */
    protected RowImporter(Validator validator) {
        this.validator = validator;
    }

    abstract ImportKind kind();

    /** Khóa dùng để phát hiện trùng trong cùng file (mặc định: cột định danh). */
    List<String> uniqueKeys(ImportRow row) {
        return List.of("identity:" + row.required(kind().identityField()).toLowerCase(Locale.ROOT));
    }

    /** @return {@code true} nếu cập nhật bản ghi đã có, {@code false} nếu tạo mới. */
    abstract boolean importRow(ImportRow row, Context context);

    /** Áp bean validation của DTO nghiệp vụ, gom lỗi thành một thông báo kèm cột đầu tiên bị lỗi. */
    protected void validate(Object value) {
        Set<ConstraintViolation<Object>> issues = validator.validate(value);
        if (issues.isEmpty()) return;
        String message = issues.stream()
                .map(issue -> issue.getPropertyPath() + ": " + issue.getMessage())
                .sorted()
                .collect(Collectors.joining("; "));
        String field = issues.stream()
                .map(issue -> issue.getPropertyPath().toString())
                .sorted()
                .findFirst()
                .orElse("");
        throw ImportRow.invalid(message, "INVALID_ROW", field);
    }
}
