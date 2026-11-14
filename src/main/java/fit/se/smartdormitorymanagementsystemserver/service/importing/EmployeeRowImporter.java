package fit.se.smartdormitorymanagementsystemserver.service.importing;

import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos;
import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos.Credential;
import fit.se.smartdormitorymanagementsystemserver.models.Employee;
import fit.se.smartdormitorymanagementsystemserver.repository.EmployeeRepository;
import fit.se.smartdormitorymanagementsystemserver.service.EmployeeService;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Nhân viên: mã trống thì tạo mới (tên đăng nhập là mã tự sinh, mật khẩu mặc định), có mã thì cập nhật toàn bộ hồ sơ
 * (ô trống xóa dữ liệu tùy chọn và tòa phụ trách), riêng vai trò trống giữ nguyên.
 */
class EmployeeRowImporter extends RowImporter {
    private final EmployeeRepository employees;
    private final EmployeeService employeeService;
    private final EnumLabelResolver labels;

    /** Bộ nhập dòng nhân viên. */
    EmployeeRowImporter(
            Validator validator, EmployeeRepository employees, EmployeeService employeeService,
            EnumLabelResolver labels) {
        super(validator);
        this.employees = employees;
        this.employeeService = employeeService;
        this.labels = labels;
    }

    /** Loại dữ liệu: nhân viên. */
    @Override
    ImportKind kind() {
        return ImportKind.EMPLOYEES;
    }

    /** Mã (nếu có), email và số điện thoại phải duy nhất trong file; dòng tạo mới không có mã. */
    @Override
    List<String> uniqueKeys(ImportRow row) {
        List<String> keys = new ArrayList<>();
        for (String field : List.of("employeeCode", "email", "phone")) {
            String value = row.text(field).toLowerCase(Locale.ROOT);
            if (!value.isBlank()) keys.add(field + ":" + value);
        }
        return keys;
    }

    /** Nhập một dòng nhân viên: mã trống thì tạo mới, có mã thì cập nhật; trả true nếu là cập nhật. */
    @Override
    boolean importRow(ImportRow row, Context context) {
        String code = row.text("employeeCode");
        Optional<Employee> existing = code.isBlank()
                ? Optional.empty()
                : employees.findByEmployeeCodeIgnoreCase(code).filter(employee -> employee.getDeletedAt() == null);
        if (!code.isBlank() && existing.isEmpty()) {
            throw ImportRow.invalid(
                    "Không tìm thấy mã nhân viên; để trống mã để thêm mới", "EMPLOYEE_NOT_FOUND", "employeeCode");
        }
        context.assertMode(existing.isPresent());

        String role = labels.resolve(
                row.text("role"), existing.map(user -> user.getRole().name()).orElse("EMPLOYEE"), "EMPLOYEE", "ADMIN");
        EmployeeDtos.Request request = new EmployeeDtos.Request(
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
                context.locations().buildingIds(row.text("buildings")));
        validate(request);
        employeeService.validate(request, existing.map(Employee::getId).orElse(null));

        if (!context.dryRun()) {
            if (existing.isPresent()) {
                employeeService.update(existing.get().getId(), request);
            } else {
                EmployeeDtos.Created created = employeeService.create(request);
                context.credentials().add(
                        new Credential(created.employee().username(), created.temporaryPassword()));
            }
        }
        return existing.isPresent();
    }
}
