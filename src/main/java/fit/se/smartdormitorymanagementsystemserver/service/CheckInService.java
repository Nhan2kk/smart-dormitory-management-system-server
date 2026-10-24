package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.checkin.AssetEvaluationUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.checkin.CheckInRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.checkin.CheckInRoomTransferCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.checkin.CheckInSubmitRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.checkin.CheckInSubmitResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.checkin.GeneratedMaintenanceRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.checkin.HandoverAssetResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferLocationResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.HandoverAssetStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.HandoverIssueType;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInAssetEvaluation;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceRequest;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInAssetEvaluationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTransferRequestRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CheckInService {
    private final CheckInRecordRepository checkInRecordRepository;
    private final CheckInAssetEvaluationRepository evaluationRepository;
    private final CurrentUserService currentUserService;
    private final AttachmentService attachmentService;
    private final ResidencyRecordService residencyRecordService;
    private final SupportMaintenanceRequestService supportMaintenanceRequestService;
    private final RoomTransferRequestService roomTransferRequestService;
    private final RoomTransferRequestRepository roomTransferRequestRepository;
    private final BusinessNotifier notifier;
    private final RoomUtilityService roomUtilityService;

    public CheckInService(
            CheckInRecordRepository checkInRecordRepository,
            CheckInAssetEvaluationRepository evaluationRepository,
            CurrentUserService currentUserService,
            AttachmentService attachmentService,
            ResidencyRecordService residencyRecordService,
            SupportMaintenanceRequestService supportMaintenanceRequestService,
            RoomTransferRequestService roomTransferRequestService,
            RoomTransferRequestRepository roomTransferRequestRepository,
            BusinessNotifier notifier,
            RoomUtilityService roomUtilityService) {
        this.checkInRecordRepository = checkInRecordRepository;
        this.evaluationRepository = evaluationRepository;
        this.currentUserService = currentUserService;
        this.attachmentService = attachmentService;
        this.residencyRecordService = residencyRecordService;
        this.supportMaintenanceRequestService = supportMaintenanceRequestService;
        this.roomTransferRequestService = roomTransferRequestService;
        this.roomTransferRequestRepository = roomTransferRequestRepository;
        this.notifier = notifier;
        this.roomUtilityService = roomUtilityService;
    }

    @Transactional(readOnly = true)
    public CheckInRecordResponse getMine() {
        Student student = currentUserService.getCurrentStudent();
        CheckInRecord record = checkInRecordRepository
                .findFirstByStudentIdAndStatusOrderByCreatedAtDesc(student.getId(), CheckInStatus.PENDING)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "Không có biên bản nhận phòng nào đang chờ xử lý"));
        return toResponse(record);
    }

    @Transactional
    public CheckInRecordResponse updateAssetEvaluation(
            String checkInId, String assetId, AssetEvaluationUpdateRequest requestDto) {
        CheckInRecord record = findOwnedOrThrow(checkInId);
        ensureNotLocked(record);
        CheckInAssetEvaluation evaluation = evaluationRepository
                .findByCheckInRecordIdAndAssetId(checkInId, assetId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tài sản trong biên bản"));

        HandoverAssetStatus status = parseHandoverStatus(requestDto.status());
        evaluation.setStatus(status);
        if (status == HandoverAssetStatus.ISSUE) {
            evaluation.setIssueType(parseIssueType(requestDto.issueType()));
            evaluation.setNote(requestDto.note());
            attachmentService.validateExists(requestDto.evidenceAttachmentIds());
            evaluation.getEvidenceAttachmentIds().clear();
            if (requestDto.evidenceAttachmentIds() != null) {
                evaluation.getEvidenceAttachmentIds().addAll(requestDto.evidenceAttachmentIds());
            }
        } else {
            evaluation.setIssueType(null);
            evaluation.setNote(null);
            evaluation.getEvidenceAttachmentIds().clear();
        }
        evaluationRepository.save(evaluation);
        return toResponse(record);
    }

    @Transactional
    public CheckInSubmitResponse submit(String checkInId, CheckInSubmitRequest requestDto) {
        CheckInRecord record = findOwnedOrThrow(checkInId);
        ensureNotLocked(record);
        if (requestDto.hasSignature() == null || !requestDto.hasSignature()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Vui lòng xác nhận chữ ký điện tử");
        }
        List<CheckInAssetEvaluation> evaluations = evaluationRepository.findByCheckInRecordId(checkInId);
        boolean hasUnchecked = evaluations.stream().anyMatch(e -> e.getStatus() == HandoverAssetStatus.UNCHECKED);
        if (hasUnchecked) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Còn tài sản chưa được kiểm tra");
        }

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        record.setActualCheckInDate(now);
        record.setHasSignature(true);
        record.setStatus(CheckInStatus.COMPLETED);
        record.setLockedAt(now);
        checkInRecordRepository.save(record);
        // Nhận phòng là mốc đầu kỳ điện nước của phòng (nếu phòng chưa có kỳ đang chạy).
        roomUtilityService.startOnCheckIn(record.getRoom().getId(), record.getStudentId(), now.toInstant());
        notifier.staff("CHECKIN", record.getId(), "COMPLETED", "Sinh viên đã nhận phòng",
                "Sinh viên đã hoàn tất biên bản nhận phòng.", NotifyKind.SUCCESS,
                NotificationPriority.NORMAL, "/records");

        Student student = currentUserService.getCurrentStudent();
        notifier.student("CHECKIN", record.getId(), "COMPLETED", student.getId(), "Đã hoàn tất nhận phòng",
                "Biên bản nhận phòng đã được khoá để đối chiếu khi trả phòng.", NotifyKind.SUCCESS,
                NotificationPriority.NORMAL, "/student/residency-record");
        ResidencyRecord residency = residencyRecordService.findCurrent(student.getId()).orElse(null);
        List<GeneratedMaintenanceRequestResponse> generated = new ArrayList<>();
        for (CheckInAssetEvaluation evaluation : evaluations) {
            if (evaluation.getStatus() == HandoverAssetStatus.ISSUE) {
                SupportMaintenanceRequest maintenanceRequest = supportMaintenanceRequestService.createFromCheckIn(
                        student, residency, evaluation.getAsset(), evaluation.getNote());
                generated.add(GeneratedMaintenanceRequestResponse.from(
                        maintenanceRequest, evaluation.getAsset().getId(), evaluation.getAsset().getName()));
            }
        }
        return new CheckInSubmitResponse(now, generated);
    }

    @Transactional
    public RoomTransferRequestResponse createRoomTransferRequest(
            String checkInId, CheckInRoomTransferCreateRequest requestDto) {
        CheckInRecord record = findOwnedOrThrow(checkInId);
        ensureNotLocked(record);
        List<CheckInAssetEvaluation> evaluations = evaluationRepository.findByCheckInRecordId(checkInId);
        boolean hasIssue = evaluations.stream().anyMatch(e -> e.getStatus() == HandoverAssetStatus.ISSUE);
        if (!hasIssue) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Chỉ có thể gửi yêu cầu chuyển phòng khi có tài sản được báo cáo sự cố");
        }
        Student student = currentUserService.getCurrentStudent();
        RoomTransferRequestResponse response = roomTransferRequestService.createFromCheckIn(
                checkInId, student, requestDto);

        // Khoá biên bản để ngăn sinh viên sau đó "nhận phòng" (submit) trên cùng biên bản này —
        // nếu không, các tài sản đã báo sự cố sẽ bị tự sinh yêu cầu bảo trì gửi cho admin dù
        // sinh viên đã chọn chuyển phòng thay vì nhận phòng.
        record.setLockedAt(OffsetDateTime.now(ZoneOffset.UTC));
        checkInRecordRepository.save(record);

        return response;
    }

    private CheckInRecordResponse toResponse(CheckInRecord record) {
        List<CheckInAssetEvaluation> evaluations = evaluationRepository.findByCheckInRecordId(record.getId());
        List<HandoverAssetResponse> assets = evaluations.stream()
                .map(evaluation -> HandoverAssetResponse.from(
                        evaluation, attachmentService.resolveSummaries(evaluation.getEvidenceAttachmentIds())))
                .toList();
        RoomTransferLocationResponse previousLocation = record.getRoomTransferRequestId() == null
                ? null
                : roomTransferRequestRepository
                        .findById(record.getRoomTransferRequestId())
                        .map(request -> RoomTransferLocationResponse.of(
                                request.getCurrentBuilding(),
                                request.getCurrentFloor(),
                                request.getCurrentRoom(),
                                request.getCurrentBed()))
                        .orElse(null);
        return CheckInRecordResponse.from(record, assets, previousLocation);
    }

    private CheckInRecord findOwnedOrThrow(String id) {
        Student student = currentUserService.getCurrentStudent();
        CheckInRecord record = checkInRecordRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy biên bản nhận phòng"));
        if (!record.getStudentId().equals(student.getId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy biên bản nhận phòng");
        }
        return record;
    }

    private void ensureNotLocked(CheckInRecord record) {
        if (record.getLockedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "Biên bản nhận phòng đã được khoá");
        }
    }

    private HandoverAssetStatus parseHandoverStatus(String value) {
        try {
            return HandoverAssetStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "status không hợp lệ");
        }
    }

    private HandoverIssueType parseIssueType(String value) {
        if (value == null || value.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "issueType không được để trống khi báo cáo sự cố");
        }
        try {
            return HandoverIssueType.fromWireValue(value);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "issueType không hợp lệ");
        }
    }
}
