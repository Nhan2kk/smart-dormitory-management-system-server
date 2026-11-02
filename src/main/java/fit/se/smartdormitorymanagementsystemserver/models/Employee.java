package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.EmployeeStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Set;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Nhân viên (bảng employees). */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@Table(name = "employees", indexes = @Index(name = "idx_employees_status", columnList = "status"))
@PrimaryKeyJoinColumn(name = "user_id")
public class Employee extends User {
    @Column(name = "employee_code", nullable = false, unique = true, length = 30)
    private String employeeCode;

    @Column(nullable = false, length = 100)
    private String position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EmployeeStatus status = EmployeeStatus.ACTIVE;

    private LocalDate hiredDate;

    @Column(length = 100)
    private String department;

    /** Tòa phụ trách; chỉ dùng để phân công/lọc, không giới hạn quyền truy cập. */
    @ManyToMany
    @JoinTable(
            name = "employee_buildings",
            joinColumns = @JoinColumn(name = "employee_id"),
            inverseJoinColumns = @JoinColumn(name = "building_id"))
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<Building> buildings = new LinkedHashSet<>();

    /** Trước khi lưu: nhân viên mặc định vai trò EMPLOYEE; chỉ cho phép EMPLOYEE hoặc ADMIN. */
    @PrePersist
    void ensureEmployeeRole() {
        if (getRole() == null) {
            setRole(UserRole.EMPLOYEE);
        }
        if (getRole() != UserRole.ADMIN && getRole() != UserRole.EMPLOYEE) {
            throw new IllegalStateException("Employee role must be ADMIN or EMPLOYEE");
        }
    }
}
