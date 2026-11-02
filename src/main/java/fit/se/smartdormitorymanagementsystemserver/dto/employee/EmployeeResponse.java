package fit.se.smartdormitorymanagementsystemserver.dto.employee;

import fit.se.smartdormitorymanagementsystemserver.models.Employee;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Thông tin nhân viên. */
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
        OffsetDateTime createdAt,
        String gender,
        LocalDate birthDate,
        String address,
        String department,
        LocalDate hiredDate,
        List<EmployeeDtos.Building> buildings,
        OffsetDateTime lastLoginAt) {

    /** Tạo dữ liệu trả về từ Employee. */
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
                employee.getCreatedAt(),
                employee.getGender(),
                employee.getBirthDate(),
                employee.getAddress(),
                employee.getDepartment(),
                employee.getHiredDate(),
                employee.getBuildings().stream()
                        .map(building -> new EmployeeDtos.Building(building.getId(), building.getName()))
                        .toList(),
                employee.getLastLoginAt());
    }
}
