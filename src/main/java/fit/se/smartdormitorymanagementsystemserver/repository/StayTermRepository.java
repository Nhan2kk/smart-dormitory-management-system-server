package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.StayTermType;
import fit.se.smartdormitorymanagementsystemserver.models.StayTerm;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu kỳ lưu trú. */
public interface StayTermRepository extends JpaRepository<StayTerm, String>, JpaSpecificationExecutor<StayTerm> {
    /** Các kỳ có khoảng ở giao với [start, end] (tính cả hai đầu), bỏ qua kỳ {@code excludeId}. */
    @Query("""
            select term from StayTerm term
            where term.startDate <= :end and term.endDate >= :start
              and (:excludeId is null or term.id <> :excludeId)
            order by term.startDate
            """)
    List<StayTerm> findOverlapping(
            @Param("start") LocalDate start, @Param("end") LocalDate end, @Param("excludeId") String excludeId);

    /** Kỳ theo năm học và loại kỳ. */
    Optional<StayTerm> findByAcademicYearAndTermType(String academicYear, StayTermType termType);

    /** Kỳ đầu tiên bắt đầu sau ngày {@code after}. */
    Optional<StayTerm> findFirstByStartDateAfterOrderByStartDateAsc(LocalDate after);
}
