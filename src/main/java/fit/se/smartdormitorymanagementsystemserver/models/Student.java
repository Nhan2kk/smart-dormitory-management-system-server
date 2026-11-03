package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.enums.DormFinancialStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.StudentStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Sinh viên (bảng students). */
@Data
@EqualsAndHashCode(callSuper = true)
@Entity
@org.hibernate.annotations.BatchSize(size = 50)
@Table(name = "students")
@PrimaryKeyJoinColumn(name = "user_id")
public class Student extends User {
    @Column(name = "student_code", nullable = false, unique = true, length = 30)
    private String studentCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StudentStatus status = StudentStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "dorm_financial_status",
            nullable = false,
            length = 30,
            columnDefinition = "VARCHAR(30) NOT NULL DEFAULT 'CLEARED'")
    private DormFinancialStatus dormFinancialStatus = DormFinancialStatus.CLEARED;

    @Column(length = 150)
    private String faculty;

    @Column(length = 50)
    private String course;

    @Column(name = "education_system", length = 100)
    private String educationSystem;

    @Column(name = "enrollment_date")
    private LocalDate enrollmentDate;

    @Column(name = "education_level", length = 100)
    private String educationLevel;

    @Column(length = 255)
    private String campus;

    @Column(name = "class_name", length = 100)
    private String className;

    @Column(length = 150)
    private String major;

    @Column(length = 150)
    private String specialization;

    @Column(length = 255)
    private String university;

    @Column(name = "course_period", length = 50)
    private String coursePeriod;

    @Column(name = "current_academic_year", length = 50)
    private String currentAcademicYear;

    @Column(name = "place_of_birth", length = 150)
    private String placeOfBirth;

    @Column(length = 100)
    private String nationality;

    @Column(length = 100)
    private String ethnicity;

    @Column(length = 100)
    private String religion;

    @Column(name = "student_type", length = 100)
    private String studentType;

    @Column(name = "policy_category", length = 150)
    private String policyCategory;

    @Column(length = 100)
    private String region;

    @Column(name = "room_number", length = 20)
    private String roomNumber;

    @Column(length = 20)
    private String cccd;

    @Column(name = "document_type", length = 100)
    private String documentType;

    @Column(name = "document_issue_date")
    private LocalDate documentIssueDate;

    @Column(name = "document_issued_by", length = 255)
    private String documentIssuedBy;

    @Column(name = "document_expiry_date")
    private LocalDate documentExpiryDate;

    @Column(name = "contact_address", length = 500)
    private String contactAddress;

    @Column(name = "account_holder", length = 150)
    private String accountHolder;

    @Column(name = "account_number", length = 100)
    private String accountNumber;

    @Column(name = "bank_name", length = 150)
    private String bankName;

    @Column(name = "bank_branch", length = 255)
    private String bankBranch;

    @Column(length = 100)
    private String building;

    private Integer floor;

    @Column(name = "bed_number", length = 20)
    private String bedNumber;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(
            name = "updated_at",
            nullable = false,
            columnDefinition = "TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP")
    private OffsetDateTime updatedAt;

    /** Inverse side of StudentEmergencyContact.student; ownership and writes remain on the child. */
    @OneToMany(mappedBy = "student", fetch = FetchType.LAZY)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<StudentEmergencyContact> emergencyContacts = new ArrayList<>();

    /** Trước khi lưu lần đầu: gán vai trò STUDENT và thời điểm cập nhật. */
    @PrePersist
    void ensureStudentRole() {
        setRole(UserRole.STUDENT);
        if (updatedAt == null) {
            updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
        }
    }

    /** Trước khi cập nhật: ghi thời điểm cập nhật. */
    @PreUpdate
    void updateTimestamp() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
