package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInType;
import fit.se.smartdormitorymanagementsystemserver.enums.HandoverAssetStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Asset;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInAssetEvaluation;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import fit.se.smartdormitorymanagementsystemserver.repository.AssetRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInAssetEvaluationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Tạo biên bản nhận phòng (CheckInRecord) cho cả 2 luồng vào phòng: đăng ký mới và chuyển phòng.
 * Tách khỏi CheckInService để RoomTransferRequestService gọi được mà không tạo vòng phụ thuộc bean
 * (CheckInService đã inject RoomTransferRequestService). Chỉ phụ thuộc repository. */
@Component
public class CheckInRecordFactory {
    private static final Logger log = LoggerFactory.getLogger(CheckInRecordFactory.class);

    private final CheckInRecordRepository checkInRecordRepository;
    private final CheckInAssetEvaluationRepository evaluationRepository;
    private final AssetRepository assetRepository;
    private final RegistrationRepository registrationRepository;

    public CheckInRecordFactory(
            CheckInRecordRepository checkInRecordRepository,
            CheckInAssetEvaluationRepository evaluationRepository,
            AssetRepository assetRepository,
            RegistrationRepository registrationRepository) {
        this.checkInRecordRepository = checkInRecordRepository;
        this.evaluationRepository = evaluationRepository;
        this.assetRepository = assetRepository;
        this.registrationRepository = registrationRepository;
    }

    @Transactional
    public CheckInRecord createForApprovedRegistration(Registration registration) {
        CheckInRecord record = new CheckInRecord();
        record.setCheckInType(CheckInType.REGISTRATION);
        record.setRegistration(registration);
        record.setStudentId(registration.getStudentId());
        record.setRoom(registration.getRoom());
        record.setBed(registration.getBed());
        record.setExpectedCheckInDate(LocalDate.now().plusDays(1));
        record.setStayStartDate(LocalDate.now());
        record.setStatus(CheckInStatus.PENDING);
        record.setHasSignature(false);
        return saveWithEvaluations(record);
    }

    /** Biên bản nhận phòng mới sau khi chuyển phòng hoàn tất. Idempotent theo yêu cầu chuyển phòng.
     * Trả về null (không làm hỏng việc chuyển phòng — giường đã đổi) nếu không xác định được đăng ký gốc. */
    @Transactional
    public CheckInRecord createForRoomTransfer(RoomTransferRequest request) {
        return checkInRecordRepository
                .findByRoomTransferRequestId(request.getId())
                .orElseGet(() -> buildForRoomTransfer(request));
    }

    private CheckInRecord buildForRoomTransfer(RoomTransferRequest request) {
        Registration registration = findBaseRegistration(request.getStudentId());
        if (registration == null) {
            log.warn(
                    "Không tạo biên bản nhận phòng sau chuyển phòng {}: sinh viên {} không có đăng ký gốc",
                    request.getId(),
                    request.getStudentId());
            return null;
        }
        LocalDate today = LocalDate.now();
        CheckInRecord record = new CheckInRecord();
        record.setCheckInType(CheckInType.ROOM_TRANSFER);
        record.setRoomTransferRequestId(request.getId());
        record.setRegistration(registration);
        record.setStudentId(request.getStudentId());
        record.setRoom(request.getDesiredRoom());
        record.setBed(request.getDesiredBed());
        record.setExpectedCheckInDate(today);
        record.setStayStartDate(today);
        record.setStatus(CheckInStatus.PENDING);
        record.setHasSignature(false);
        return saveWithEvaluations(record);
    }

    private Registration findBaseRegistration(String studentId) {
        return checkInRecordRepository
                .findFirstByStudentIdAndCheckInTypeOrderByCreatedAtDesc(studentId, CheckInType.REGISTRATION)
                .map(CheckInRecord::getRegistration)
                .or(() -> registrationRepository.findFirstByStudentIdOrderByCreatedAtDesc(studentId))
                .orElse(null);
    }

    private CheckInRecord saveWithEvaluations(CheckInRecord record) {
        CheckInRecord saved = checkInRecordRepository.save(record);
        List<Asset> assets = assetRepository.findByRoomId(saved.getRoom().getId());
        for (Asset asset : assets) {
            CheckInAssetEvaluation evaluation = new CheckInAssetEvaluation();
            evaluation.setCheckInRecord(saved);
            evaluation.setAsset(asset);
            evaluation.setStatus(HandoverAssetStatus.UNCHECKED);
            evaluationRepository.save(evaluation);
        }
        return saved;
    }
}
