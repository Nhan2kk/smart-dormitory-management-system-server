package fit.se.smartdormitorymanagementsystemserver.dto.employee;

import fit.se.smartdormitorymanagementsystemserver.models.Employee;
import java.time.OffsetDateTime;

public record EmployeeResponse(
        String id,
        String employeeCode,
        String username,
        String fullName,
        String email,
        String phone,
        String position,
        String role,
        String status,
        boolean active,
        OffsetDateTime createdAt) {

    public static EmployeeResponse from(Employee employee) {
        return new EmployeeResponse(
                employee.getId(),
                employee.getEmployeeCode(),
                employee.getUsername(),
                employee.getFullName(),
                employee.getEmail(),
                employee.getPhone(),
                employee.getPosition(),
                employee.getRole().name(),
                employee.getStatus().name().toLowerCase(),
                employee.isActive(),
                employee.getCreatedAt());
    }
}
