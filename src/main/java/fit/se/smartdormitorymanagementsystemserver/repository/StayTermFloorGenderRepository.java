package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.StayTermFloorGender;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Truy cập giới tính theo kỳ của tầng. */
public interface StayTermFloorGenderRepository extends JpaRepository<StayTermFloorGender, String> {
    /** Giới tính theo kỳ của mọi tầng trong kỳ. */
    @Query("select o from StayTermFloorGender o join fetch o.floor where o.stayTerm.id = :termId")
    List<StayTermFloorGender> findByTermId(@Param("termId") String termId);

    /** Giới tính theo kỳ của các tầng của một tòa trong kỳ. */
    @Query("select o from StayTermFloorGender o join fetch o.floor f"
            + " where o.stayTerm.id = :termId and f.building.id = :buildingId")
    List<StayTermFloorGender> findByTermIdAndBuildingId(
            @Param("termId") String termId, @Param("buildingId") String buildingId);

    /** Giới tính của tầng trong các kỳ chưa bắt đầu (sau ngày {@code today}). */
    @Query("select o from StayTermFloorGender o join fetch o.stayTerm t"
            + " where o.floor.id = :floorId and t.startDate > :today")
    List<StayTermFloorGender> findUpcomingByFloorId(
            @Param("floorId") String floorId, @Param("today") LocalDate today);

    /** Dòng của kỳ đã bắt đầu (ngày bắt đầu ≤ {@code today}) mà chưa chép sang tầng, theo ngày bắt đầu kỳ. */
    @Query("select o from StayTermFloorGender o join fetch o.floor join fetch o.stayTerm t"
            + " where o.appliedAt is null and t.startDate <= :today order by t.startDate")
    List<StayTermFloorGender> findDueToApply(@Param("today") LocalDate today);

    /** Xóa mọi dòng của kỳ (khi xóa kỳ). */
    @Modifying(flushAutomatically = true)
    @Query("delete from StayTermFloorGender o where o.stayTerm.id = :termId")
    int deleteByTermId(@Param("termId") String termId);

    /** Xóa mọi dòng của tầng (khi xóa tầng). */
    @Modifying(flushAutomatically = true)
    @Query("delete from StayTermFloorGender o where o.floor.id = :floorId")
    int deleteByFloorId(@Param("floorId") String floorId);
}
