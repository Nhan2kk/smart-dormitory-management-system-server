package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class StudentCohortResolverTests {
    private final StudentCohortResolver resolver = new StudentCohortResolver();

    private static Student student(LocalDate enrollmentDate, String course, String gender) {
        Student student = new Student();
        student.setEnrollmentDate(enrollmentDate);
        student.setCourse(course);
        student.setGender(gender);
        return student;
    }

    @Test
    void academicYearStartsInAugust() {
        assertEquals("2026-2027", StudentCohortResolver.academicYearOf(LocalDate.of(2026, 9, 14)));
        assertEquals("2026-2027", StudentCohortResolver.academicYearOf(LocalDate.of(2026, 8, 1)));
        assertEquals("2025-2026", StudentCohortResolver.academicYearOf(LocalDate.of(2026, 7, 31)));
    }

    @Test
    void cohortComesFromEnrollmentDateThenCourse() {
        assertEquals("2021-2022", resolver.cohortOf(student(LocalDate.of(2021, 9, 14), "2023-2024", "male")));
        assertEquals("2022-2023", resolver.cohortOf(student(null, "2022 - 2023", "male")));
        assertNull(resolver.cohortOf(student(null, "K22", "male")));
    }

    @Test
    void normalizeRequiresConsecutiveYears() {
        assertEquals("2026-2027", StudentCohortResolver.normalize(" 2026 - 2027 "));
        assertNull(StudentCohortResolver.normalize("2026-2028"));
        assertNull(StudentCohortResolver.normalize("ALL"));
    }

    @Test
    void genderAcceptsVietnameseAndEnglish() {
        assertEquals(Gender.MALE, Gender.parse("male"));
        assertEquals(Gender.MALE, Gender.parse("Nam"));
        assertEquals(Gender.FEMALE, Gender.parse("Nữ"));
        assertEquals(Gender.FEMALE, Gender.parse("female"));
        assertNull(Gender.parse("khác"));
        assertNull(Gender.parse(null));
    }
}
