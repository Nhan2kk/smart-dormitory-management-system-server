package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập dữ liệu hồ sơ cư trú (PostgreSQL). */
public interface ResidencyRecordRepository
        extends JpaRepository<ResidencyRecord, String>, JpaSpecificationExecutor<ResidencyRecord> {
    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"student", "bed", "bed.room", "oldBed", "oldBed.room"})
    java.util.Optional<ResidencyRecord> findById(String id);

    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"student", "bed", "bed.room", "oldBed", "oldBed.room"})
    org.springframework.data.domain.Page<ResidencyRecord> findAll(org.springframework.data.jpa.domain.Specification<ResidencyRecord> specification, org.springframework.data.domain.Pageable pageable);

    /** Bản ghi đầu tiên theo student.id, sắp theo effectiveDate giảm dần. */
    Optional<ResidencyRecord> findFirstByStudent_IdOrderByEffectiveDateDesc(String studentId);

    /** Bản ghi đầu tiên theo code bắt đầu bằng, sắp theo code giảm dần. */
    Optional<ResidencyRecord> findTopByCodeStartingWithOrderByCodeDesc(String prefix);

    @Query("""
        SELECT DISTINCT r.student.id FROM ResidencyRecord r
        WHERE LOWER(r.bed.room.code) = LOWER(:roomCode)
        AND r.recordType != fit.se.smartdormitorymanagementsystemserver.enums.ResidencyRecordType.CHECKOUT
        AND r.effectiveDate = (
            SELECT MAX(r2.effectiveDate) FROM ResidencyRecord r2 WHERE r2.student.id = r.student.id
        /** Id sinh viên đang ở phòng (hồ sơ cư trú mới nhất của mỗi sinh viên thuộc phòng và chưa trả phòng). */
        )
    """)
    List<String> findActiveStudentIdsByRoomCode(@Param("roomCode") String roomCode);
}

