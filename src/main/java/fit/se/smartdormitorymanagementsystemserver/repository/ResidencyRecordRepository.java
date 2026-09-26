package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ResidencyRecordRepository
        extends JpaRepository<ResidencyRecord, String>, JpaSpecificationExecutor<ResidencyRecord> {
    Optional<ResidencyRecord> findFirstByStudentIdOrderByEffectiveDateDesc(String studentId);

    Optional<ResidencyRecord> findTopByCodeStartingWithOrderByCodeDesc(String prefix);

    @org.springframework.data.jpa.repository.Query("""
        SELECT DISTINCT r.studentId FROM ResidencyRecord r
        WHERE LOWER(r.room.code) = LOWER(:roomCode)
        AND r.recordType != fit.se.smartdormitorymanagementsystemserver.enums.ResidencyRecordType.CHECKOUT
        AND r.effectiveDate = (
            SELECT MAX(r2.effectiveDate) FROM ResidencyRecord r2 WHERE r2.studentId = r.studentId
        )
    """)
    java.util.List<String> findActiveStudentIdsByRoomCode(@org.springframework.data.repository.query.Param("roomCode") String roomCode);
}

