package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomPriceChangeStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RoomPriceChange;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RoomPriceChangeRepository extends JpaRepository<RoomPriceChange, String> {
    List<RoomPriceChange> findByStatusAndEffectiveFromLessThanEqualOrderByEffectiveFromAscCreatedAtAsc(
            RoomPriceChangeStatus status, LocalDate date);

    List<RoomPriceChange> findByRoomType_IdAndStatusAndEffectiveFromLessThanEqualOrderByEffectiveFromAscCreatedAtAsc(
            String roomTypeId, RoomPriceChangeStatus status, LocalDate date);

    boolean existsByRoomType_Id(String roomTypeId);

    long countByStatus(RoomPriceChangeStatus status);

    /** Số lần áp giá mới hơn (ngày hiệu lực sau, hoặc cùng ngày nhưng tạo sau) một lịch đang xét. */
    @Query("select count(c) from RoomPriceChange c where c.roomType.id = :typeId and c.status = :applied "
            + "and (c.effectiveFrom > :effective or (c.effectiveFrom = :effective and c.createdAt > :created))")
    long countNewerApplied(
            @Param("typeId") String roomTypeId,
            @Param("effective") LocalDate effectiveFrom,
            @Param("created") OffsetDateTime createdAt,
            @Param("applied") RoomPriceChangeStatus applied);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from RoomPriceChange c where c.id = :id")
    Optional<RoomPriceChange> findLocked(@Param("id") String id);
}
