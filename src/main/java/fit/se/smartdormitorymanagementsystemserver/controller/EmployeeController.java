package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageQueryRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.employee.EmployeeResponse;
import fit.se.smartdormitorymanagementsystemserver.service.EmployeeService;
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
            @RequestBody(required = false) PageQueryRequest request) {
        PageQueryRequest paging = request == null ? PageQueryRequest.defaults() : request;
        return ResponseEntity.ok(employeeService.getEmployees(paging.page(), paging.size()));
    }
}
