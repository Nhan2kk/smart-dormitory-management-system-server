package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInType;
import fit.se.smartdormitorymanagementsystemserver.enums.HandoverAssetStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Asset;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInAssetEvaluation;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignAudience;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import fit.se.smartdormitorymanagementsystemserver.repository.AssetRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInAssetEvaluationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignAudienceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Tạo biên bản nhận phòng (CheckInRecord) cho cả 2 luồng vào phòng: đăng ký mới và chuyển phòng.
 * Tách khỏi CheckInService để RoomTransferRequestService gọi được mà không tạo vòng phụ thuộc bean
 * (CheckInService đã inject RoomTransferRequestService). Chỉ phụ thuộc repository. */
@Component
public class CheckInRecordFactory {
    private final EntityReferenceResolver references;
    private static final Logger log = LoggerFactory.getLogger(CheckInRecordFactory.class);

    private final CheckInRecordRepository checkInRecordRepository;
    private final CheckInAssetEvaluationRepository evaluationRepository;
    private final AssetRepository assetRepository;
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final RegistrationRepository registrationRepository;
    private final RegistrationCampaignAudienceRepository audienceRepository;

    /** Tạo bộ lập biên bản nhận phòng. */
    public CheckInRecordFactory(EntityReferenceResolver references,
            CheckInRecordRepository checkInRecordRepository,
            CheckInAssetEvaluationRepository evaluationRepository,
            AssetRepository assetRepository,
            RegistrationRepository registrationRepository,
            RegistrationCampaignAudienceRepository audienceRepository) {
        this.references = references;
        this.checkInRecordRepository = checkInRecordRepository;
        this.evaluationRepository = evaluationRepository;
        this.assetRepository = assetRepository;
        this.registrationRepository = registrationRepository;
        this.audienceRepository = audienceRepository;
    }

    /** Lập biên bản nhận phòng cho đơn đăng ký vừa duyệt kèm danh sách tài sản của phòng. */
    @Transactional
    public CheckInRecord createForApprovedRegistration(Registration registration) {
        CheckInRecord record = new CheckInRecord();
        record.setCheckInType(CheckInType.REGISTRATION);
        record.setRegistration(registration);
        record.setStudent(registration.getStudent());
        record.setRoom(registration.getRoom());
        record.setBed(registration.getBed());
        if (registration.hasStayTerm()) {
            // Đơn theo kỳ lưu trú: nhận phòng từ ngày bắt đầu ở, không có hạn chót, không còn nhánh hôm nay/ngày mai.
            record.setExpectedCheckInDate(registration.getStayStartDate());
            record.setStayStartDate(registration.getStayStartDate());
            record.setStatus(CheckInStatus.PENDING);
            record.setHasSignature(false);
            return saveWithEvaluations(record);
        }
        // Đơn cũ: theo khung nhận phòng của khóa (nếu có): chưa tới ngày nhận phòng thì hẹn đúng ngày bắt đầu.
        LocalDate today = LocalDate.now(VIETNAM_ZONE);
        LocalDate checkInStart = checkInStartOf(registration);
        boolean later = checkInStart != null && checkInStart.isAfter(today);
        record.setExpectedCheckInDate(later ? checkInStart : today.plusDays(1));
        record.setStayStartDate(later ? checkInStart : today);
        record.setStatus(CheckInStatus.PENDING);
        record.setHasSignature(false);
        return saveWithEvaluations(record);
    }

    /** Ngày bắt đầu được nhận phòng theo kỳ ở của đợt đăng ký. */
    private LocalDate checkInStartOf(Registration registration) {
        if (registration.getCampaign() == null) {
            return null;
        }
        return audienceRepository.findByCampaign_IdOrderByRegistrationStartAsc(registration.getCampaign().getId())
                .stream()
                .filter(audience -> audience.getAudienceCode().equals(registration.getCohort())
                        || (registration.getCohort() == null && "ALL".equals(audience.getAudienceCode())))
                .map(RegistrationCampaignAudience::getCheckInStart)
                .filter(Objects::nonNull)
                .map(start -> start.atZoneSameInstant(VIETNAM_ZONE).toLocalDate())
                .findFirst()
                .orElse(null);
    }

    /** Biên bản nhận phòng mới sau khi chuyển phòng hoàn tất. Idempotent theo yêu cầu chuyển phòng.
     * Trả về null (không làm hỏng việc chuyển phòng — giường đã đổi) nếu không xác định được đăng ký gốc. */
    @Transactional
    public CheckInRecord createForRoomTransfer(RoomTransferRequest request) {
        return checkInRecordRepository
                .findByRoomTransferRequestId(request.getId())
                .orElseGet(() -> buildForRoomTransfer(request));
    }

    /** Biên bản nhận phòng mới khi chuyển phòng (giữ thông tin đăng ký gốc). */
    private CheckInRecord buildForRoomTransfer(RoomTransferRequest request) {
        Registration registration = findBaseRegistration(request.studentId());
        if (registration == null) {
            log.warn(
                    "Không tạo biên bản nhận phòng sau chuyển phòng {}: sinh viên {} không có đăng ký gốc",
                    request.getId(),
                    request.studentId());
            return null;
        }
        LocalDate today = LocalDate.now(VIETNAM_ZONE);
        CheckInRecord record = new CheckInRecord();
        record.setCheckInType(CheckInType.ROOM_TRANSFER);
        record.setRoomTransferRequest(references.roomTransferRequest(request.getId()));
        record.setRegistration(registration);
        record.setStudent(request.getStudent());
        record.setRoom(request.getDesiredRoom());
        record.setBed(request.getDesiredBed());
        record.setExpectedCheckInDate(today);
        record.setStayStartDate(today);
        record.setStatus(CheckInStatus.PENDING);
        record.setHasSignature(false);
        return saveWithEvaluations(record);
    }

    /** Đơn đăng ký gốc của sinh viên (từ biên bản nhận phòng đăng ký gần nhất). */
    private Registration findBaseRegistration(String studentId) {
        return checkInRecordRepository
                .findFirstByStudent_IdAndCheckInTypeOrderByCreatedAtDesc(studentId, CheckInType.REGISTRATION)
                .map(CheckInRecord::getRegistration)
                .or(() -> registrationRepository.findFirstByStudent_IdOrderByCreatedAtDesc(studentId))
                .orElse(null);
    }

    /** Lưu biên bản và tạo mục đánh giá cho từng tài sản của phòng. */
    private CheckInRecord saveWithEvaluations(CheckInRecord record) {
        CheckInRecord saved = checkInRecordRepository.save(record);
        List<Asset> assets = assetRepository.findByRoom_Id(saved.getRoom().getId());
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
