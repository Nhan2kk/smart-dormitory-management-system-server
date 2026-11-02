package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.IdRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.UpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos.Created;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos.Detail;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos.Request;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos.Search;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos.Statistics;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeDtos.Status;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.EmployeeService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API quản lý nhân viên (chỉ ADMIN). */
@RestController
@RequestMapping("/management/employees")
@PreAuthorize("hasRole('ADMIN')")
public class EmployeeController {
    private final EmployeeService employeeService;

    /** Tạo controller dùng service nhân viên. */
    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    /** Tìm nhân viên theo từ khóa, chức vụ, trạng thái; phân trang. */
    @ReadRateLimit(key = "employee.getEmployees")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<EmployeeResponse>> getEmployees(
            @Valid @RequestBody(required = false) Search request) {
        return ResponseEntity.ok(employeeService.search(request == null ? Search.defaults() : request));
    }

    /** Thống kê số nhân viên theo trạng thái. */
    @PostMapping("/statistics")
    public Statistics statistics() {
        return employeeService.statistics();
    }

    /** Chi tiết một nhân viên. */
    @PostMapping("/detail")
    public Detail detail(@Valid @RequestBody IdRequest request) {
        return employeeService.detail(request.id());
    }

    /** Tạo nhân viên kèm tài khoản; trả mật khẩu tạm để giao cho nhân viên. */
    @PostMapping("/create")
    public Created create(@Valid @RequestBody Request request) {
        return employeeService.create(request);
    }

    /** Cập nhật thông tin nhân viên. */
    @PostMapping("/update")
    public EmployeeResponse update(@Valid @RequestBody UpdateRequest<Request> request) {
        return employeeService.update(request.id(), request.data());
    }

    /** Đổi trạng thái làm việc của nhân viên (khóa tài khoản khi nghỉ). */
    @PostMapping("/status")
    public EmployeeResponse status(@Valid @RequestBody Status request) {
        return employeeService.status(request);
    }

    /** Đặt lại mật khẩu nhân viên; trả mật khẩu tạm mới. */
    @PostMapping("/reset-password")
    public Created reset(@Valid @RequestBody IdRequest request) {
        return employeeService.resetPassword(request.id());
    }

    /** Xóa nhân viên. */
    @PostMapping("/delete")
    public void delete(@Valid @RequestBody IdRequest request) {
        employeeService.delete(request.id());
    }
}
