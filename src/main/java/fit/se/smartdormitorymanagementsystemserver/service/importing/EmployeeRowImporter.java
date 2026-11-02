package fit.se.smartdormitorymanagementsystemserver.service.importing;

import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos;
import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos.Credential;
import fit.se.smartdormitorymanagementsystemserver.models.Employee;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.service.EmployeeService;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Nhân viên: UPSERT thay toàn bộ hồ sơ (ô trống xóa dữ liệu tùy chọn và tòa phụ trách), riêng vai trò trống giữ
 * nguyên. Mật khẩu chỉ dùng khi tạo mới; mật khẩu tự sinh được trả một lần trong kết quả cho ADMIN.
 */
class EmployeeRowImporter extends RowImporter {
    private final UserRepository users;
    private final EmployeeService employeeService;
    private final EnumLabelResolver labels;

    /** Bộ nhập dòng nhân viên. */
    EmployeeRowImporter(
            Validator validator, UserRepository users, EmployeeService employeeService, EnumLabelResolver labels) {
        super(validator);
        this.users = users;
        this.employeeService = employeeService;
        this.labels = labels;
    }

    /** Loại dữ liệu: nhân viên. */
    @Override
    ImportKind kind() {
        return ImportKind.EMPLOYEES;
    }

    /** Email/số điện thoại cũng phải duy nhất trong file. */
    @Override
    List<String> uniqueKeys(ImportRow row) {
        List<String> keys = new ArrayList<>(super.uniqueKeys(row));
        for (String field : List.of("email", "phone")) {
            String value = row.text(field).toLowerCase(Locale.ROOT);
            if (!value.isBlank()) keys.add(field + ":" + value);
        }
        return keys;
    }

    /** Nhập một dòng nhân viên: tạo mới hoặc cập nhật theo tên đăng nhập; trả true nếu là tạo mới. */
    @Override
    boolean importRow(ImportRow row, Context context) {
        String username = row.required("username");
        Optional<User> existing = users.findByUsername(username.toLowerCase(Locale.ROOT));
        context.assertMode(existing.isPresent());
        boolean ownedByOther = existing.isPresent()
                && (!(existing.get() instanceof Employee) || existing.get().getDeletedAt() != null);
        if (ownedByOther) {
            throw ImportRow.invalid("Tên đăng nhập đã được sử dụng bởi hồ sơ khác/đã xóa", "USERNAME_EXISTS");
        }

        String role = labels.resolve(
                row.text("role"), existing.map(user -> user.getRole().name()).orElse("EMPLOYEE"), "EMPLOYEE", "ADMIN");
        EmployeeDtos.Request request = new EmployeeDtos.Request(
                username,
                row.required("fullName"),
                row.optional("email"),
                row.optional("phone"),
                labels.gender(row.text("gender")),
                row.date("birthDate"),
                row.text("address"),
                row.required("position"),
                row.text("department"),
                row.date("hiredDate"),
                role,
                row.optional("password"),
                context.locations().buildingIds(row.text("buildings")));
        validate(request);
        employeeService.validate(request, existing.map(User::getId).orElse(null), existing.isEmpty());

        if (!context.dryRun()) {
            if (existing.isPresent()) {
                employeeService.update(existing.get().getId(), request);
            } else {
                EmployeeDtos.Created created = employeeService.create(request);
                if (created.temporaryPassword() != null) {
                    context.credentials().add(
                            new Credential(created.employee().username(), created.temporaryPassword()));
                }
            }
        }
        return existing.isPresent();
    }
}
