package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInType;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CheckInRecordRepository extends JpaRepository<CheckInRecord, String> {
    Optional<CheckInRecord> findFirstByStudent_IdAndStatusOrderByCreatedAtDesc(
            String studentId, CheckInStatus status);

    Optional<CheckInRecord> findFirstByStudent_IdAndCheckInTypeAndStatusOrderByCreatedAtDesc(
            String studentId, CheckInType type, CheckInStatus status);

    Optional<CheckInRecord> findFirstByStudent_IdAndCheckInTypeOrderByCreatedAtDesc(
            String studentId, CheckInType type);

    Optional<CheckInRecord> findFirstByStudent_IdAndRoom_IdOrderByCreatedAtDesc(String studentId, String roomId);

    /** Lần nhận phòng hoàn tất gần nhất của sinh viên vào một phòng (mốc xem số đo điện nước cá nhân). */
    Optional<CheckInRecord> findFirstByStudent_IdAndRoom_IdAndStatusOrderByActualCheckInDateDesc(
            String studentId, String roomId, CheckInStatus status);

    boolean existsByRoomTransferRequestId(String roomTransferRequestId);

    Optional<CheckInRecord> findByRoomTransferRequestId(String roomTransferRequestId);

    List<CheckInRecord> findByRoomTransferRequestIdIn(Collection<String> roomTransferRequestIds);

    boolean existsByStudent_IdAndCheckInTypeAndStatusAndLockedAtIsNull(
            String studentId, CheckInType type, CheckInStatus status);

    List<CheckInRecord> findByStudent_IdAndStatus(String studentId, CheckInStatus status);

    List<CheckInRecord> findByStatusAndCheckInTypeAndRemindedAtIsNull(
            CheckInStatus status, fit.se.smartdormitorymanagementsystemserver.enums.CheckInType checkInType);

    /** Các biên bản nhận phòng của một phòng theo trạng thái (dùng để xác định mốc đầu kỳ điện nước). */
    List<CheckInRecord> findByRoom_IdAndStatus(String roomId, CheckInStatus status);
}
