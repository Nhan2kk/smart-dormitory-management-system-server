package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInType;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CheckInRecordRepository extends JpaRepository<CheckInRecord, String> {
    Optional<CheckInRecord> findFirstByStudentIdAndStatusOrderByCreatedAtDesc(
            String studentId, CheckInStatus status);

    Optional<CheckInRecord> findFirstByStudentIdAndCheckInTypeAndStatusOrderByCreatedAtDesc(
            String studentId, CheckInType type, CheckInStatus status);

    Optional<CheckInRecord> findFirstByStudentIdAndCheckInTypeOrderByCreatedAtDesc(
            String studentId, CheckInType type);

    Optional<CheckInRecord> findFirstByStudentIdAndRoomIdOrderByCreatedAtDesc(String studentId, String roomId);

    boolean existsByRoomTransferRequestId(String roomTransferRequestId);

    Optional<CheckInRecord> findByRoomTransferRequestId(String roomTransferRequestId);

    List<CheckInRecord> findByRoomTransferRequestIdIn(Collection<String> roomTransferRequestIds);

    boolean existsByStudentIdAndCheckInTypeAndStatusAndLockedAtIsNull(
            String studentId, CheckInType type, CheckInStatus status);

    List<CheckInRecord> findByStudentIdAndStatus(String studentId, CheckInStatus status);

    List<CheckInRecord> findByStatusAndCheckInTypeAndRemindedAtIsNull(
            CheckInStatus status, fit.se.smartdormitorymanagementsystemserver.enums.CheckInType checkInType);

    /** Các biên bản nhận phòng của một phòng theo trạng thái (dùng để xác định mốc đầu kỳ điện nước). */
    List<CheckInRecord> findByRoomIdAndStatus(String roomId, CheckInStatus status);
}
