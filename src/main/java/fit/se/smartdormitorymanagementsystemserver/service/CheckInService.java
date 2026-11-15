package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomMeterReader;
import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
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
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInType;
import fit.se.smartdormitorymanagementsystemserver.enums.HandoverAssetStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.HandoverIssueType;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInAssetEvaluation;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceRequest;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInAssetEvaluationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTransferRequestRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Nhận phòng của sinh viên: kiểm tra tài sản, xác nhận và yêu cầu chuyển phòng ngay khi nhận. */
@Service
public class CheckInService {
    private final SnapshotLocationResolver locations;

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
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
    private final RoomMeterReader meters;

    /** Tạo dịch vụ nhận phòng. */
    public CheckInService(SnapshotLocationResolver locations,
            CheckInRecordRepository checkInRecordRepository,
            CheckInAssetEvaluationRepository evaluationRepository,
            CurrentUserService currentUserService,
            AttachmentService attachmentService,
            ResidencyRecordService residencyRecordService,
            SupportMaintenanceRequestService supportMaintenanceRequestService,
            RoomTransferRequestService roomTransferRequestService,
            RoomTransferRequestRepository roomTransferRequestRepository,
            BusinessNotifier notifier,
            RoomUtilityService roomUtilityService,
            RoomMeterReader meters) {
        this.locations = locations;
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
        this.meters = meters;
    }

    /** Biên bản nhận phòng đang chờ của sinh viên kèm ngày được nhận và thao tác được phép. */
    @Transactional(readOnly = true)
    public CheckInRecordResponse getMine() {
        Student student = currentUserService.getCurrentStudent();
        CheckInRecord record = checkInRecordRepository.findFirstByRegistration_Student_IdAndStatusOrderByCreatedAtDesc(student.getId(), CheckInStatus.PENDING)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "Không có biên bản nhận phòng nào đang chờ xử lý"));
        return toResponse(record);
    }

    /** Ghi tình trạng một tài sản (bình thường/có vấn đề, loại vấn đề, ảnh) khi biên bản chưa khóa. */
    @Transactional
    public CheckInRecordResponse updateAssetEvaluation(
            String checkInId, String assetId, AssetEvaluationUpdateRequest requestDto) {
        CheckInRecord record = findOwnedOrThrow(checkInId);
        ensureNotLocked(record);
        ensureStarted(record);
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

    /** Xác nhận nhận phòng: khóa biên bản, tạo yêu cầu sửa chữa cho tài sản có vấn đề, cập nhật cư trú. */
    @Transactional
    public CheckInSubmitResponse submit(String checkInId, CheckInSubmitRequest requestDto) {
        CheckInRecord record = findOwnedOrThrow(checkInId);
        ensureNotLocked(record);
        ensureStarted(record);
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
        // Chốt chỉ số công tơ của phòng lúc ký: người nhận đầu tiên của công tơ mới là 0, người sau là số
        // đồng hồ đang chạy (điện nước tính theo phòng, không theo người).
        meters.at(roomCode(record), now.toInstant()).ifPresent(snapshot -> {
            record.setInitialElectricity(snapshot.electricityKwh());
            record.setInitialWater(snapshot.waterM3());
        });
        record.setHasSignature(true);
        record.setStatus(CheckInStatus.COMPLETED);
        record.setLockedAt(now);
        checkInRecordRepository.save(record);
        // Nhận phòng là mốc đầu kỳ điện nước của phòng (nếu phòng chưa có kỳ đang chạy).
        roomUtilityService.startOnCheckIn(record.getRoom().getId(), record.studentId(), now.toInstant());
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

    /** Tạo yêu cầu chuyển phòng ngay khi nhận phòng (phòng không như cam kết). */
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

    /** Biên bản kèm danh sách tài sản và ảnh. */
    private CheckInRecordResponse toResponse(CheckInRecord record) {
        List<CheckInAssetEvaluation> evaluations = evaluationRepository.findByCheckInRecordId(record.getId());
        List<HandoverAssetResponse> assets = evaluations.stream()
                .map(evaluation -> HandoverAssetResponse.from(
                        evaluation, attachmentService.resolveSummaries(evaluation.getEvidenceAttachmentIds())))
                .toList();
        RoomTransferLocationResponse previousLocation = record.roomTransferRequestId() == null
                ? null
                : roomTransferRequestRepository
                        .findById(record.roomTransferRequestId())
                        .map(request -> RoomTransferLocationResponse.of(
                                locations.building(request.getCurrentLocationSnapshot()),
                                locations.floor(request.getCurrentLocationSnapshot()),
                                request.getCurrentRoom(),
                                request.getCurrentBed()))
                        .orElse(null);
        LocalDate from = availableFrom(record);
        boolean notStarted = from != null && LocalDate.now(VIETNAM_ZONE).isBefore(from);
        boolean handoverPending = from != null && !notStarted && record.getRegistration().getBedHandedOverAt() == null;
        CheckInRecordResponse response = CheckInRecordResponse.from(record, assets, previousLocation)
                .withAvailability(from, !notStarted && !handoverPending, handoverPending);
        // Biên bản chưa ký: hiện chỉ số đang chạy của phòng (sẽ được chốt lại đúng lúc ký).
        if (record.getStatus() == CheckInStatus.PENDING && record.getInitialElectricity() == null) {
            var snapshot = meters.at(roomCode(record), java.time.Instant.now());
            if (snapshot.isPresent())
                response = response.withMeters(snapshot.get().electricityKwh(), snapshot.get().waterM3());
        }
        return response;
    }

    /** Mã phòng của biên bản (null nếu biên bản chưa gắn giường). */
    private static String roomCode(CheckInRecord record) {
        return record.getRoom() == null ? null : record.getRoom().getCode();
    }

    /** Biên bản của sinh viên đang đăng nhập; không thấy thì 404. */
    private CheckInRecord findOwnedOrThrow(String id) {
        Student student = currentUserService.getCurrentStudent();
        CheckInRecord record = checkInRecordRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy biên bản nhận phòng"));
        if (!record.studentId().equals(student.getId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy biên bản nhận phòng");
        }
        return record;
    }

    /** Ngày được bắt đầu nhận phòng của biên bản đơn theo kỳ (= ngày bắt đầu ở); null nếu không giới hạn. */
    static LocalDate availableFrom(CheckInRecord record) {
        Registration registration = record.getRegistration();
        if (record.getCheckInType() != CheckInType.REGISTRATION || registration == null || !registration.hasStayTerm()) {
            return null;
        }
        return registration.getStayStartDate();
    }

    /** Đơn theo kỳ: chỉ cho gửi biên bản từ ngày bắt đầu ở và khi giường đã được bàn giao. */
    private void ensureStarted(CheckInRecord record) {
        LocalDate from = availableFrom(record);
        if (from == null) {
            return;
        }
        if (LocalDate.now(VIETNAM_ZONE).isBefore(from)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Nhận phòng từ ngày " + from.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
                    "CHECK_IN_NOT_STARTED", null);
        }
        if (record.getRegistration().getBedHandedOverAt() == null) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "Giường chưa được bàn giao, vui lòng chờ BQL xử lý", "BED_HANDOVER_PENDING", null);
        }
    }

    /** Báo lỗi 409 nếu biên bản đã khóa. */
    private void ensureNotLocked(CheckInRecord record) {
        if (record.getLockedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "Biên bản nhận phòng đã được khoá");
        }
    }

    /** Tình trạng tài sản từ chuỗi; sai thì 400. */
    private HandoverAssetStatus parseHandoverStatus(String value) {
        try {
            return HandoverAssetStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "status không hợp lệ");
        }
    }

    /** Loại vấn đề của tài sản; bắt buộc khi báo có vấn đề. */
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
