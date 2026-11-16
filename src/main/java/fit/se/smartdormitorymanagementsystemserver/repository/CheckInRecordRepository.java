package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInType;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu biên bản nhận phòng (PostgreSQL). */
public interface CheckInRecordRepository extends JpaRepository<CheckInRecord, String> {
    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"registration", "registration.student", "bed", "bed.room", "bed.room.floor", "bed.room.floor.building"})
    java.util.Optional<CheckInRecord> findById(String id);

    /** Bản ghi đầu tiên theo student.id và status, sắp theo createdAt giảm dần. */
    Optional<CheckInRecord> findFirstByRegistration_Student_IdAndStatusOrderByCreatedAtDesc(
            String studentId, CheckInStatus status);

    /** Bản ghi đầu tiên theo student.id và checkInType và status, sắp theo createdAt giảm dần. */
    Optional<CheckInRecord> findFirstByRegistration_Student_IdAndCheckInTypeAndStatusOrderByCreatedAtDesc(
            String studentId, CheckInType type, CheckInStatus status);

    /** Bản ghi đầu tiên theo student.id và checkInType, sắp theo createdAt giảm dần. */
    Optional<CheckInRecord> findFirstByRegistration_Student_IdAndCheckInTypeOrderByCreatedAtDesc(
            String studentId, CheckInType type);

    /** Bản ghi đầu tiên theo student.id và room.id, sắp theo createdAt giảm dần. */
    Optional<CheckInRecord> findFirstByRegistration_Student_IdAndBed_Room_IdOrderByCreatedAtDesc(String studentId, String roomId);

    /** Lần nhận phòng hoàn tất gần nhất của sinh viên vào một phòng (mốc xem số đo điện nước cá nhân). */
    Optional<CheckInRecord> findFirstByRegistration_Student_IdAndBed_Room_IdAndStatusOrderByActualCheckInDateDesc(
            String studentId, String roomId, CheckInStatus status);

    /** Có bản ghi nào theo roomTransferRequestId. */
    boolean existsByRoomTransferRequestId(String roomTransferRequestId);

    /** Bản ghi theo roomTransferRequestId. */
    Optional<CheckInRecord> findByRoomTransferRequestId(String roomTransferRequestId);

    /** Các bản ghi theo roomTransferRequestId thuộc danh sách. */
    List<CheckInRecord> findByRoomTransferRequestIdIn(Collection<String> roomTransferRequestIds);

    /** Có bản ghi nào theo student.id và checkInType và status và lockedAt là null. */
    boolean existsByRegistration_Student_IdAndCheckInTypeAndStatusAndLockedAtIsNull(
            String studentId, CheckInType type, CheckInStatus status);

    /** Các bản ghi theo student.id và status. */
    List<CheckInRecord> findByRegistration_Student_IdAndStatus(String studentId, CheckInStatus status);

    /** Các bản ghi theo status và checkInType và remindedAt là null. */
    List<CheckInRecord> findByStatusAndCheckInTypeAndRemindedAtIsNull(
            CheckInStatus status, CheckInType checkInType);

    /**
     * Các biên bản nhận phòng của một phòng theo trạng thái (dùng để xác định mốc đầu kỳ điện nước). Nạp sẵn
     * registration.student vì nơi gọi đọc {@link CheckInRecord#studentId()} ngoài transaction (open-in-view tắt).
     */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"registration", "registration.student"})
    List<CheckInRecord> findByBed_Room_IdAndStatus(String roomId, CheckInStatus status);
}
