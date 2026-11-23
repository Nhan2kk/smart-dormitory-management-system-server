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
 * Nhân viên: nhận mã, họ tên, vai trò và phòng ban. Mã đã có thì cập nhật họ tên, vai trò, phòng ban (vai trò trống
 * giữ nguyên); mã chưa có thì tạo mới với đúng mã đó; mã trống thì tạo mới với mã tự sinh. Tên đăng nhập là mã nhân
 * viên, mật khẩu mặc định.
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

    /** Mã nhân viên (nếu có) phải duy nhất trong file; dòng tạo mới không có mã. */
    @Override
    List<String> uniqueKeys(ImportRow row) {
        List<String> keys = new ArrayList<>();
        for (String field : List.of("employeeCode")) {
            String value = row.text(field).toLowerCase(Locale.ROOT);
            if (!value.isBlank()) keys.add(field + ":" + value);
        }
        return keys;
    }

    /** Nhập một dòng nhân viên: mã đã có thì cập nhật, ngược lại tạo mới; trả true nếu là cập nhật. */
    @Override
    boolean importRow(ImportRow row, Context context) {
        String code = row.text("employeeCode");
        Optional<Employee> existing = code.isBlank()
                ? Optional.empty()
                : employees.findByEmployeeCodeIgnoreCase(code).filter(employee -> employee.getDeletedAt() == null);
        context.assertMode(existing.isPresent());

        String role = labels.resolve(
                row.text("role"), existing.map(user -> user.getRole().name()).orElse("EMPLOYEE"), "EMPLOYEE", "ADMIN");
        EmployeeDtos.Request request =
                new EmployeeDtos.Request(code, row.required("fullName"), role, row.text("department"));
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
