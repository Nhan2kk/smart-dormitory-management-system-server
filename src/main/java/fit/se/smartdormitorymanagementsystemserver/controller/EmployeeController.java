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

@RestController
@RequestMapping("/management/employees")
@PreAuthorize("hasRole('ADMIN')")
public class EmployeeController {
    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @ReadRateLimit(key = "employee.getEmployees")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<EmployeeResponse>> getEmployees(
            @Valid @RequestBody(required = false) Search request) {
        return ResponseEntity.ok(employeeService.search(request == null ? Search.defaults() : request));
    }

    @PostMapping("/statistics")
    public Statistics statistics() {
        return employeeService.statistics();
    }

    @PostMapping("/detail")
    public Detail detail(@Valid @RequestBody IdRequest request) {
        return employeeService.detail(request.id());
    }

    @PostMapping("/create")
    public Created create(@Valid @RequestBody Request request) {
        return employeeService.create(request);
    }

    @PostMapping("/update")
    public EmployeeResponse update(@Valid @RequestBody UpdateRequest<Request> request) {
        return employeeService.update(request.id(), request.data());
    }

    @PostMapping("/status")
    public EmployeeResponse status(@Valid @RequestBody Status request) {
        return employeeService.status(request);
    }

    @PostMapping("/reset-password")
    public Created reset(@Valid @RequestBody IdRequest request) {
        return employeeService.resetPassword(request.id());
    }

    @PostMapping("/delete")
    public void delete(@Valid @RequestBody IdRequest request) {
        employeeService.delete(request.id());
    }
}
