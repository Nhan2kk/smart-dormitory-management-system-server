package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetMaintenanceRecordRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.RefundRecipientResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutAcceptRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutApproveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutAssetEvaluationResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutExtraChargeItem;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutForceCompleteRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutInspectionRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRefundPreviewResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.AssetChecklistItemResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferApproveRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CostResponsibility;
import fit.se.smartdormitorymanagementsystemserver.enums.HandoverAssetStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.HandoverIssueType;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutRequestType;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomTransferStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Asset;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutAssetEvaluation;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.AssetRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomCheckoutAssetEvaluationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomCheckoutRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTransferRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.service.refund.RefundEntry;
import fit.se.smartdormitorymanagementsystemserver.service.stayterm.StayTermFilterService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Luồng trả phòng: PENDING → (BQL tiếp nhận, chốt ngày kiểm tra) INSPECTION_SCHEDULED → (kiểm tra tài sản, tính tiền thuê
 * hoàn lại, cấn trừ nợ) INSPECTED hoặc AWAITING_SETTLEMENT (sinh viên còn hoá đơn phải nộp, chặn duyệt) → APPROVED (hoàn
 * tiền + duyệt). Giường được giữ đến HẾT ngày trả phòng dự kiến; sau đó hệ thống mới giải phóng giường, đặt sinh viên
 * INACTIVE và ghi hồ sơ lưu trú (vacatedAt) — kể cả khi còn chờ tất toán (khi đó đánh dấu chưa hoàn tất công nợ).
 * Mọi hành động đều ghi audit log (category ROOM_CHECKOUT) và gửi thông báo. Không dùng tiền cọc. */
@Service
public class RoomCheckoutRequestService {
    private final SnapshotLocationResolver locations;

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final RoomCheckoutRequestRepository requestRepository;
    private final RoomCheckoutAssetEvaluationRepository assetEvaluationRepository;
    private final RoomTransferRequestRepository roomTransferRequestRepository;
    private final CurrentUserService currentUserService;
    private final ResidencyRecordService residencyRecordService;
    private final AttachmentService attachmentService;
    private final BedRepository bedRepository;
    private final StudentRepository studentRepository;
    private final CheckInRecordRepository checkInRecordRepository;
    private final StayBasisResolver stayBasisResolver;
    private final AssetRepository assetRepository;
    private final AssetService assetService;
    private final BillService billService;
    private final AssetChecklistBuilder assetChecklistBuilder;
    private final RefundProofSupport refundProofSupport;
    private final BusinessNotifier notifier;
    private final RegistrationRepository registrationRepository;
    private final DormSettlementService dormSettlementService;
    private final RefundRecordingSupport refundRecordingSupport;
    private final AuditLogService auditLogService;
    private final StayTermFilterService stayTermFilter;

    @Autowired
    private RoomUtilityService roomUtilities;

    @Autowired
    private DepartureCheckService departureChecks;

    /** Tạo dịch vụ yêu cầu trả phòng. */
    public RoomCheckoutRequestService(SnapshotLocationResolver locations,
            RoomCheckoutRequestRepository requestRepository,
            RoomCheckoutAssetEvaluationRepository assetEvaluationRepository,
            RoomTransferRequestRepository roomTransferRequestRepository,
            CurrentUserService currentUserService,
            ResidencyRecordService residencyRecordService,
            AttachmentService attachmentService,
            BedRepository bedRepository,
            StudentRepository studentRepository,
            CheckInRecordRepository checkInRecordRepository,
            AssetRepository assetRepository,
            AssetService assetService,
            BillService billService,
            AssetChecklistBuilder assetChecklistBuilder,
            RefundProofSupport refundProofSupport,
            BusinessNotifier notifier,
            RegistrationRepository registrationRepository,
            DormSettlementService dormSettlementService,
            RefundRecordingSupport refundRecordingSupport,
            AuditLogService auditLogService,
            StayBasisResolver stayBasisResolver,
            StayTermFilterService stayTermFilter) {
        this.locations = locations;
        this.stayTermFilter = stayTermFilter;
        this.stayBasisResolver = stayBasisResolver;
        this.requestRepository = requestRepository;
        this.assetEvaluationRepository = assetEvaluationRepository;
        this.roomTransferRequestRepository = roomTransferRequestRepository;
        this.currentUserService = currentUserService;
        this.residencyRecordService = residencyRecordService;
        this.attachmentService = attachmentService;
        this.bedRepository = bedRepository;
        this.studentRepository = studentRepository;
        this.checkInRecordRepository = checkInRecordRepository;
        this.assetRepository = assetRepository;
        this.assetService = assetService;
        this.billService = billService;
        this.assetChecklistBuilder = assetChecklistBuilder;
        this.refundProofSupport = refundProofSupport;
        this.notifier = notifier;
        this.registrationRepository = registrationRepository;
        this.dormSettlementService = dormSettlementService;
        this.refundRecordingSupport = refundRecordingSupport;
        this.auditLogService = auditLogService;
    }

    /** Sinh viên tạo yêu cầu trả phòng (kiểm tra cư trú, yêu cầu trùng, ngày trả); thông báo BQL. */
    @Transactional
    public RoomCheckoutRequestResponse create(RoomCheckoutRequestCreateRequest requestDto) {
        Student student = currentUserService.getCurrentStudent();
        attachmentService.validateExists(requestDto.attachmentIds());
        if (!requestDto.expectedCheckoutDate().isAfter(today())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ngày trả phòng dự kiến phải từ ngày mai");
        }
        validateInspectionDate(requestDto.preferredInspectionDate(), requestDto.expectedCheckoutDate());
        if (requestRepository.existsByStudent_IdAndStatus(student.getId(), RoomCheckoutStatus.PENDING)) {
            throw new ApiException(HttpStatus.CONFLICT, "Bạn đã có 1 yêu cầu trả phòng đang chờ duyệt");
        }
        if (requestRepository.existsActiveByStudent_Id(student.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "Bạn đang có 1 yêu cầu trả phòng chưa hoàn tất");
        }
        if (roomTransferRequestRepository.existsByStudent_IdAndStatusIn(
                        student.getId(), RoomTransferStatus.AWAITING_PROCESSING)
                || roomTransferRequestRepository.existsByStudent_IdAndStatus(
                        student.getId(), RoomTransferStatus.AWAITING_SETTLEMENT)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Bạn đang có yêu cầu chuyển phòng chưa hoàn tất, vui lòng hoàn tất trước khi trả phòng");
        }
        ResidencyRecord current = residencyRecordService
                .findCurrent(student.getId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST, "Sinh viên chưa có nơi ở hiện tại để yêu cầu trả phòng"));

        departureChecks.requireReady(student.getId(), current.getRoom().getId());

        RoomCheckoutRequest request = new RoomCheckoutRequest();
        applyStudentSnapshot(request, student);
        request.setBuilding(locations.building(current.getLocationSnapshot()));
        request.setFloor(locations.floor(current.getLocationSnapshot()));

        request.setBed(current.getBed());
        request.setExpectedCheckoutDate(requestDto.expectedCheckoutDate());
        request.setPreferredInspectionDate(requestDto.preferredInspectionDate());
        request.setReason(requestDto.reason().trim());
        request.setStudentNote(requestDto.studentNote());
        if (requestDto.attachmentIds() != null) {
            request.getAttachmentIds().addAll(requestDto.attachmentIds());
        }
        RoomCheckoutRequest saved = requestRepository.save(request);
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("expectedCheckoutDate", saved.getExpectedCheckoutDate().toString());
        metadata.put("preferredInspectionDate", saved.getPreferredInspectionDate().toString());
        metadata.put("reason", saved.getReason());
        audit(currentUserService.getCurrentUser(), saved, "TAO_YEU_CAU_TRA_PHONG", "Sinh viên gửi yêu cầu trả phòng",
                null, Map.of("status", "pending"), metadata);
        notifyStaffKind(saved, "SUBMITTED", "Yêu cầu trả phòng mới",
                "Sinh viên " + saved.getStudentCode() + " gửi yêu cầu trả phòng, dự kiến trả ngày "
                        + saved.getExpectedCheckoutDate() + ", đề xuất kiểm tra ngày "
                        + saved.getPreferredInspectionDate() + ".",
                NotifyKind.INFO);
        notifyStudent(saved, "SUBMITTED", "Đã gửi yêu cầu trả phòng",
                "BQL sẽ tiếp nhận và xác nhận ngày kiểm tra phòng với bạn.", NotifyKind.INFO);
        return toResponse(saved);
    }

    /** Loại yêu cầu lọc; rỗng hoặc all thì không lọc, sai thì 400. */
    private static RoomCheckoutRequestType parseRequestType(String value) {
        if (value == null || value.isBlank() || value.equalsIgnoreCase("all")) {
            return null;
        }
        try {
            return RoomCheckoutRequestType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Loại yêu cầu trả phòng không hợp lệ");
        }
    }

    /**
     * Tác vụ hệ thống (−14 ngày): tạo yêu cầu trả phòng loại Hết kỳ cho sinh viên đang ở của đợt. Ngày trả phòng dự
     * kiến = ngày kết thúc kỳ, ngày đề xuất kiểm tra = ngày kết thúc kỳ − 1 (không kiểm tra ngày như sinh viên tự
     * gửi). Bỏ qua sinh viên đã có yêu cầu trả phòng chưa hoàn tất. @return yêu cầu vừa tạo, null nếu bỏ qua.
     */
    @Transactional
    public RoomCheckoutRequest createTermEnd(Student student, LocalDate stayEndDate) {
        if (requestRepository.existsActiveByStudent_Id(student.getId())
                || requestRepository.existsByStudent_IdAndStatus(student.getId(), RoomCheckoutStatus.PENDING)) {
            return null;
        }
        ResidencyRecord current = residencyRecordService.findCurrent(student.getId()).orElse(null);
        if (current == null || current.getBed() == null) {
            return null;
        }
        RoomCheckoutRequest request = new RoomCheckoutRequest();
        applyStudentSnapshot(request, student);
        request.setRequestType(RoomCheckoutRequestType.TERM_END);
        request.setBuilding(locations.building(current.getLocationSnapshot()));
        request.setFloor(locations.floor(current.getLocationSnapshot()));

        request.setBed(current.getBed());
        request.setExpectedCheckoutDate(stayEndDate);
        LocalDate inspection = stayEndDate.minusDays(1);
        request.setPreferredInspectionDate(inspection.isBefore(today()) ? today() : inspection);
        request.setReason("Hết kỳ lưu trú");
        RoomCheckoutRequest saved = requestRepository.save(request);
        auditActorOrSystem(null, saved, "TAO_YEU_CAU_TRA_PHONG_HET_KY", "Hệ thống tạo yêu cầu trả phòng do hết kỳ",
                null, Map.of("status", "pending", "requestType", "term_end"),
                Map.of("expectedCheckoutDate", stayEndDate.toString(),
                        "preferredInspectionDate", saved.getPreferredInspectionDate().toString()));
        String end = stayEndDate.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        String inspect = saved.getPreferredInspectionDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        notifyStudent(saved, "TERM_END_CREATED", "Sắp hết kỳ lưu trú",
                "Kỳ lưu trú của bạn kết thúc ngày " + end + ". Hệ thống đã tạo yêu cầu trả phòng, ngày kiểm tra phòng đề xuất "
                        + inspect + ". Nếu đã đăng ký kỳ sau ở giường khác, vẫn cần trả giường hiện tại.",
                NotifyKind.WARNING);
        notifyStaffKind(saved, "TERM_END_CREATED", "Yêu cầu trả phòng Hết kỳ",
                "Đã tạo yêu cầu trả phòng Hết kỳ cho sinh viên " + saved.getStudentCode() + ", trả ngày " + end
                        + ", đề xuất kiểm tra ngày " + inspect + ".",
                NotifyKind.INFO);
        return saved;
    }

    /** Yêu cầu trả phòng của sinh viên (đã đồng bộ quyết toán). */
    @Transactional
    public PageResponse<RoomCheckoutRequestResponse> getMine(int page, int size) {
        validatePage(page, size);
        String studentId = currentUserService.getCurrentStudent().getId();
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "submittedAt"));
        Page<RoomCheckoutRequest> result = requestRepository.findByStudent_Id(studentId, pageable);
        locations.prefetch(result.getContent().stream().map(RoomCheckoutRequest::getLocationSnapshot).toList());
        return PageResponse.from(result.map(this::syncSettlement).map(this::toResponse));
    }

    /** Chi tiết yêu cầu; sinh viên chỉ xem yêu cầu của mình. */
    @Transactional
    public RoomCheckoutRequestResponse getById(String id) {
        RoomCheckoutRequest request = findOrThrow(id);
        var user = currentUserService.getCurrentUser();
        currentUserService.requireOwnerOrStaff(user, request.studentId(), "Không tìm thấy yêu cầu");
        return toResponse(syncSettlement(request));
    }

    /** Tìm yêu cầu theo từ khóa, trạng thái, tòa, phòng; không lọc loại. */
    @Transactional
    public PageResponse<RoomCheckoutRequestResponse> search(
            int page, int size, String keyword, String status, String buildingId, String roomId) {
        return search(page, size, keyword, status, buildingId, roomId, null, null, null, null);
    }

    /**
     * {@code requestType}: normal | term_end | all/null. {@code stayTermId}: kỳ lưu trú theo ngày gửi, bỏ trống =
     * mọi kỳ. Không có {@code sortBy} thì xếp theo mức ưu
     * tiên trạng thái; có thì theo cột bảng (cột trạng thái vẫn theo mức ưu tiên, xuôi hoặc ngược).
     */
    @Transactional
    public PageResponse<RoomCheckoutRequestResponse> search(
            int page,
            int size,
            String keyword,
            String status,
            String buildingId,
            String roomId,
            String requestType,
            String stayTermId,
            String sortBy,
            String sortDirection) {
        currentUserService.requireStaff();
        validatePage(page, size);
        var pageable = PageRequest.of(page, size);
        Specification<RoomCheckoutRequest> specification =
                buildSpecification(normalize(keyword), parseStatus(status), normalize(buildingId), normalize(roomId));
        RoomCheckoutRequestType type = parseRequestType(requestType);
        if (type != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("requestType"), type));
        }
        var term = stayTermFilter.window(stayTermId);
        if (term.isPresent()) {
            specification = specification.and(term.get().containsDateTime("submittedAt"));
        }
        specification = specification.and(order(sortBy, sortDirection));
        var result = requestRepository.findAll(specification, pageable);
        locations.prefetch(result.getContent().stream().map(RoomCheckoutRequest::getLocationSnapshot).toList());
        return PageResponse.from(result.map(this::syncSettlement).map(this::toResponse));
    }

    /** Thứ tự danh sách: mặc định và cột trạng thái theo mức ưu tiên xử lý; cột khác theo trường dữ liệu. */
    private static Specification<RoomCheckoutRequest> order(String sortBy, String sortDirection) {
        RoomCheckoutStatus[] priority = {
            RoomCheckoutStatus.PENDING, RoomCheckoutStatus.INSPECTION_SCHEDULED, RoomCheckoutStatus.INSPECTED,
            RoomCheckoutStatus.AWAITING_SETTLEMENT, RoomCheckoutStatus.APPROVED, RoomCheckoutStatus.EXPIRED,
            RoomCheckoutStatus.REJECTED
        };
        if (sortBy == null || sortBy.isBlank()) return RequestStatusOrder.byPriority(priority);
        if (sortBy.equals("status")) {
            return RequestStatusOrder.byRank("status", RequestStatusOrder.isDescending(sortDirection), priority);
        }
        return RequestStatusOrder.byColumn(sortBy, sortDirection, Map.of(
                "id", "id",
                "student", "studentCode",
                "currentRoom", "bed.room.code",
                "expectedDate", "expectedCheckoutDate",
                "submittedAt", "submittedAt"));
    }

    /** Danh sách tài sản phòng đang ở để BQL kiểm tra tài sản, kèm tình trạng sinh viên đã ghi nhận lúc nhận phòng. */
    @Transactional(readOnly = true)
    public List<AssetChecklistItemResponse> getAssetChecklist(String id) {
        currentUserService.requireStaff();
        RoomCheckoutRequest request = findOrThrow(id);
        return assetChecklistBuilder.build(request.studentId(), request.getRoom().getId());
    }

    /** Xem trước tiền thuê KTX phải hoàn khi kiểm tra tài sản (cùng công thức lúc kiểm tra) — để BQL biết có cần chứng từ hoàn trả. */
    @Transactional(readOnly = true)
    public RoomCheckoutRefundPreviewResponse previewRefund(String id) {
        currentUserService.requireStaff();
        RoomCheckoutRequest request = findOrThrow(id);
        if (request.getStatus() != RoomCheckoutStatus.INSPECTION_SCHEDULED) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "Yêu cầu đã được xử lý — xem số liệu chính thức qua chi tiết yêu cầu");
        }
        RentRefund refund = calculateRentRefund(request);
        BigDecimal outstandingDebt = billService.sumByStatuses(
                billService.findAllForStudent(request.studentId()),
                EnumSet.of(BillStatus.PENDING, BillStatus.FAILED));
        return new RoomCheckoutRefundPreviewResponse(
                positiveOrNull(refund.amount()),
                refund.monthlyPrice(),
                refund.usedMonths(),
                refund.remainingMonths(),
                refund.totalMonths(),
                request.getExpectedCheckoutDate(),
                outstandingDebt,
                positiveOrNull(refund.amount().min(outstandingDebt)),
                positiveOrNull(refund.amount().subtract(outstandingDebt)),
                positiveOrNull(outstandingDebt.subtract(refund.amount())),
                recipientOf(request.studentId()));
    }

    /** Thông tin nhận hoàn trả của sinh viên. */
    private RefundRecipientResponse recipientOf(String studentId) {
        return studentRepository.findById(studentId).map(RefundRecipientResponse::from).orElse(null);
    }

    /** Giá trị dương hoặc null. */
    private static BigDecimal positiveOrNull(BigDecimal value) {
        return value.signum() > 0 ? value : null;
    }

    /** BQL tiếp nhận yêu cầu và chốt ngày kiểm tra phòng (có thể giữ nguyên ngày sinh viên đề xuất). */
    @Transactional
    public RoomCheckoutRequestResponse accept(String id, RoomCheckoutAcceptRequest acceptRequest) {
        currentUserService.requireStaff();
        RoomCheckoutRequest request = findOrThrow(id);
        requireStatus(request, RoomCheckoutStatus.PENDING, "Yêu cầu đã được xử lý trước đó");
        validateInspectionDate(acceptRequest.inspectionDate(), request.getExpectedCheckoutDate());
        User actor = currentUserService.getCurrentUser();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        request.setInspectionDate(acceptRequest.inspectionDate());
        request.setInspectionScheduledBy(actor.getUsername());
        request.setInspectionScheduledAt(now);
        request.setStatus(RoomCheckoutStatus.INSPECTION_SCHEDULED);
        RoomCheckoutRequest saved = requestRepository.save(request);

        boolean changedDate = request.getPreferredInspectionDate() != null
                && !request.getPreferredInspectionDate().equals(acceptRequest.inspectionDate());
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("inspectionDate", acceptRequest.inspectionDate().toString());
        metadata.put("preferredInspectionDate",
                request.getPreferredInspectionDate() != null ? request.getPreferredInspectionDate().toString() : "");
        metadata.put("changedFromPreferred", changedDate);
        metadata.put("note", acceptRequest.note() == null ? "" : acceptRequest.note());
        audit(actor, request, "TIEP_NHAN_YEU_CAU_TRA_PHONG", "BQL tiếp nhận yêu cầu trả phòng và hẹn ngày kiểm tra",
                Map.of("status", "pending"),
                Map.of("status", "inspection_scheduled", "inspectionDate", acceptRequest.inspectionDate().toString()),
                metadata);
        notifyStudent(saved, "INSPECTION_SCHEDULED", "BQL đã hẹn ngày kiểm tra phòng",
                "BQL sẽ kiểm tra phòng của bạn vào ngày "
                        + acceptRequest.inspectionDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                        + ". Vui lòng có mặt để bàn giao phòng.",
                NotifyKind.INFO);
        return toResponse(saved);
    }

    /** BQL kiểm tra tài sản phòng, tính tiền thuê hoàn lại rồi CẤN TRỪ vào nợ của sinh viên (mọi hoá đơn pending/failed,
     * gồm cả hoá đơn đền bù vừa sinh). Còn nợ sau cấn trừ → AWAITING_SETTLEMENT (chặn duyệt đến khi sinh viên trả hết);
     * hết nợ → INSPECTED (chờ hoàn tiền &amp; duyệt). Cấn trừ chỉ áp dụng cho trả phòng, không áp dụng cho các yêu cầu khác.
     * Việc hoàn tiền thực tế nằm ở approve. */
    @Transactional
    public RoomCheckoutRequestResponse inspect(String id, RoomCheckoutInspectionRequest inspectionRequest) {
        currentUserService.requireStaff();
        RoomCheckoutRequest request = findOrThrow(id);
        requireStatus(request, RoomCheckoutStatus.INSPECTION_SCHEDULED,
                "Chỉ kiểm tra tài sản cho yêu cầu đã được tiếp nhận và chưa kiểm tra");
        User actor = currentUserService.getCurrentUser();
        String staffUsername = actor.getUsername();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        // Mọi kiểm tra đầu vào (kể cả tính đền bù) chạy TRƯỚC khi ghi DB để lỗi không để lại dữ liệu rác.
        List<RoomCheckoutExtraChargeItem> extraCharges =
                inspectionRequest != null && inspectionRequest.extraCharges() != null
                        ? inspectionRequest.extraCharges()
                        : List.of();
        BigDecimal extraChargesTotal = BigDecimal.ZERO;
        for (RoomCheckoutExtraChargeItem item : extraCharges) {
            if (item.title() == null || item.title().isBlank() || item.amount() == null || item.amount().signum() <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "extraCharges cần title và amount > 0");
            }
            extraChargesTotal = extraChargesTotal.add(item.amount());
        }
        Inspection inspection = buildInspection(request, inspectionRequest);

        RentRefund refund = calculateRentRefund(request);
        BigDecimal existingDebt = billService.sumByStatuses(
                billService.findAllForStudent(request.studentId()),
                EnumSet.of(BillStatus.PENDING, BillStatus.FAILED));
        BigDecimal totalDebt = existingDebt.add(inspection.compensationTotal()).add(extraChargesTotal);
        BigDecimal debtOffset = refund.amount().min(totalDebt);
        BigDecimal refundPayout = refund.amount().subtract(totalDebt).max(BigDecimal.ZERO);

        // ---- từ đây mới ghi DB
        for (RoomCheckoutAssetEvaluation evaluation : inspection.evaluations()) {
            assetEvaluationRepository.save(evaluation);
            if (evaluation.getStatus() == HandoverAssetStatus.ISSUE) {
                assetService.addMaintenanceRecord(
                        evaluation.getAsset().getId(),
                        new AssetMaintenanceRecordRequest(
                                now.toLocalDate(), evaluation.getNote(), evaluation.getCostAmount(), staffUsername));
            }
        }
        request.setAssetInspectionCompletedAt(now);
        request.setInspectionCompletedBy(staffUsername);
        request.setCompensationAmount(positiveOrNull(inspection.compensationTotal()));
        List<Bill> createdBills = new ArrayList<>();
        if (inspection.compensationTotal().signum() > 0) {
            createdBills.add(billService.createFromCheckoutSettlement(
                    request, "Đền bù tài sản hư hao khi trả phòng", null, inspection.compensationTotal(), staffUsername));
        }
        for (RoomCheckoutExtraChargeItem item : extraCharges) {
            createdBills.add(billService.createFromCheckoutSettlement(
                    request, item.title().trim(), item.relatedAsset(), item.amount(), staffUsername));
        }

        request.setRentRefundAmount(positiveOrNull(refund.amount()));
        request.setMonthlyRentPrice(refund.monthlyPrice());
        request.setUsedMonths(refund.usedMonths());
        request.setRemainingMonths(refund.remainingMonths());
        request.setTotalMonths(refund.totalMonths());
        // Cấn trừ tiền hoàn vào nợ — chỉ ở luồng trả phòng.
        billService.offsetDebtWithCredit(request.studentId(), refund.amount());
        request.setDebtOffsetAmount(positiveOrNull(debtOffset));
        request.setRefundPayoutAmount(positiveOrNull(refundPayout));

        applyProcessing(request, inspectionRequest != null ? inspectionRequest.note() : null);
        refreshTotals(request);

        boolean hasOutstanding = hasOutstandingBills(request);
        request.setSettlementRequired(hasOutstanding);
        request.setStatus(hasOutstanding ? RoomCheckoutStatus.AWAITING_SETTLEMENT : RoomCheckoutStatus.INSPECTED);
        RoomCheckoutRequest saved = requestRepository.save(request);

        auditInspection(actor, saved, inspection, extraChargesTotal, debtOffset, hasOutstanding);
        if (hasOutstanding && !createdBills.isEmpty()) {
            Map<String, Object> billMeta = new HashMap<>();
            billMeta.put("billIds", createdBills.stream().map(Bill::getId).toList());
            billMeta.put("totalAmount",
                    createdBills.stream().map(Bill::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
            audit(actor, saved, "TAO_HOA_DON_TRA_PHONG", "Tạo hoá đơn phát sinh khi trả phòng cho sinh viên",
                    null, Map.of("outstandingDebt", nullToZero(saved.getOutstandingDebt())), billMeta);
        }

        if (hasOutstanding) {
            String owed = nullToZero(saved.getOutstandingDebt()).toPlainString();
            notifier.student("ROOM_CHECKOUT", saved.getId(), "AWAITING_SETTLEMENT", saved.studentId(),
                    "Cần thanh toán khoản phát sinh khi trả phòng",
                    "Sau khi kiểm tra phòng, bạn còn phải thanh toán " + owed
                            + "đ. Vui lòng thanh toán để BQL duyệt yêu cầu trả phòng.",
                    NotifyKind.WARNING, NotificationPriority.IMPORTANT, DormSettlementService.DEBT_PAGE_PATH);
            notifyStaffKind(saved, "AWAITING_SETTLEMENT", "Đã gửi khoản thanh toán cho sinh viên",
                    "Sinh viên " + saved.getStudentCode() + " còn phải thanh toán " + owed + "đ sau kiểm tra phòng.",
                    NotifyKind.INFO);
        } else {
            notifyStudent(saved, "INSPECTED", "Đã kiểm tra phòng xong",
                    "BQL đã kiểm tra phòng xong, yêu cầu của bạn đang chờ hoàn tiền & duyệt.", NotifyKind.INFO);
            notifyStaffKind(saved, "INSPECTED", "Yêu cầu trả phòng sẵn sàng hoàn tiền & duyệt",
                    "Sinh viên " + saved.getStudentCode() + " không còn khoản phải nộp, có thể hoàn tiền & duyệt.",
                    NotifyKind.INFO);
        }
        return toResponse(saved);
    }

    /** BQL hoàn tiền (nếu có) và duyệt yêu cầu đã kiểm tra xong. Chỉ khi INSPECTED — yêu cầu còn chờ tất toán bị chặn.
     * Nếu KTX còn phải chi trả sinh viên thì bắt buộc chứng từ hoàn trả. Giường chỉ được giải phóng sau hết ngày trả phòng
     * dự kiến (xem syncSettlement). */
    @Transactional
    public RoomCheckoutRequestResponse approve(String id, RoomCheckoutApproveRequest processRequest) {
        currentUserService.requireStaff();
        RoomCheckoutRequest request = findOrThrow(id);
        roomUtilities.assertDeparture(request.getRoom().getId(), request.studentId());
        User actor = currentUserService.getCurrentUser();
        if (request.getStatus() == RoomCheckoutStatus.AWAITING_SETTLEMENT) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Sinh viên chưa thanh toán xong, chưa thể duyệt",
                    "SETTLEMENT_NOT_COMPLETED",
                    null);
        }
        requireStatus(request, RoomCheckoutStatus.INSPECTED, "Chỉ duyệt được yêu cầu đã kiểm tra tài sản");
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        BigDecimal refundPayout = nullToZero(request.getRefundPayoutAmount());
        List<String> refundProofIds = List.of();
        if (refundPayout.signum() > 0) {
            boolean refunded = processRequest != null && Boolean.TRUE.equals(processRequest.refunded());
            refundProofIds = processRequest != null ? processRequest.refundProofAttachmentIds() : null;
            if (!refunded || refundProofIds == null || refundProofIds.isEmpty()) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "KTX còn phải hoàn trả " + refundPayout.toPlainString()
                                + "đ — cần đính kèm chứng từ đã hoàn trả để phê duyệt");
            }
            refundProofSupport.validateProofs(refundProofIds);
            refundProofSupport.validateNote(processRequest.refundNote());
        }

        String approveNote = processRequest != null ? processRequest.note() : null;
        if (approveNote != null && !approveNote.isBlank()) {
            request.setProcessedNote(approveNote);
        }
        request.recordProcessing(actor);
        request.setProcessedAt(now);
        if (refundPayout.signum() > 0) {
            request.getRefundProofAttachmentIds().addAll(refundProofIds);
            request.setRefundConfirmed(true);
            request.setRefundConfirmedBy(actor.getUsername());
            request.setRefundConfirmedAt(now);
            request.setProcessedNote(
                    refundProofSupport.appendNote(request.getProcessedNote(), processRequest.refundNote()));
            // Ghi log HOAN_TIEN_TRA_PHONG (category REFUND) + thông báo "Hoàn tiền thành công".
            refundRecordingSupport.record(RefundEntry.forCheckout(
                    request, refundProofIds, processRequest.refundNote(), actor, now));
        }
        refreshTotals(request);
        request.setSettlementRequired(false);
        request.setStatus(RoomCheckoutStatus.APPROVED);
        request.setSettledAt(now);
        if (request.getVacatedAt() == null) {
            vacateIfDue(request, now);
        }
        RoomCheckoutRequest saved = requestRepository.save(request);

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("refundPayoutAmount", refundPayout);
        metadata.put("refunded", refundPayout.signum() > 0);
        audit(actor, saved, "DUYET_YEU_CAU_TRA_PHONG", "BQL duyệt yêu cầu trả phòng",
                Map.of("status", "inspected"), Map.of("status", "approved"), metadata);
        if (refundPayout.signum() <= 0) {
            notifyStudent(saved, "APPROVED", "Yêu cầu trả phòng đã được duyệt",
                    "Yêu cầu đã được duyệt. Giường sẽ được giải phóng sau ngày trả phòng.", NotifyKind.SUCCESS);
            notifyStaffKind(saved, "APPROVED", "Yêu cầu trả phòng đã được duyệt",
                    "Yêu cầu trả phòng của sinh viên " + saved.getStudentCode() + " đã được duyệt.",
                    NotifyKind.SUCCESS);
        }
        return toResponse(saved);
    }

    /** Từ chối yêu cầu đang chờ; thông báo và ghi nhật ký. */
    @Transactional
    public RoomCheckoutRequestResponse reject(String id, RoomCheckoutProcessRequest processRequest) {
        currentUserService.requireStaff();
        RoomCheckoutRequest request = findOrThrow(id);
        requireStatus(request, RoomCheckoutStatus.PENDING, "Yêu cầu đã được xử lý trước đó");
        User actor = currentUserService.getCurrentUser();
        request.setStatus(RoomCheckoutStatus.REJECTED);
        applyProcessing(request, processRequest != null ? processRequest.note() : null);
        audit(actor, request, "TU_CHOI_YEU_CAU_TRA_PHONG", "BQL từ chối yêu cầu trả phòng",
                Map.of("status", "pending"), Map.of("status", "rejected"),
                Map.of("reason", request.getProcessedNote() == null ? "" : request.getProcessedNote()));
        notifyStudent(request, "REJECTED", "Yêu cầu trả phòng bị từ chối",
                "Lý do: " + request.getProcessedNote(), NotifyKind.WARNING);
        return toResponse(requestRepository.save(request));
    }

    /** BQL xác nhận sinh viên đã dọn đi ngoài quy trình: giải phóng giường NGAY dù còn hoá đơn chưa thanh toán hoặc chưa
     * đến ngày trả phòng dự kiến. Nợ vẫn giữ nguyên trên hệ thống. */
    @Transactional
    public RoomCheckoutRequestResponse forceComplete(String id, RoomCheckoutForceCompleteRequest processRequest) {
        currentUserService.requireStaff();
        RoomCheckoutRequest request = findOrThrow(id);
        roomUtilities.assertDeparture(request.getRoom().getId(), request.studentId());
        boolean waitingSettlement = request.getStatus() == RoomCheckoutStatus.AWAITING_SETTLEMENT;
        boolean scheduledToLeave =
                request.getStatus() == RoomCheckoutStatus.APPROVED && request.getVacatedAt() == null;
        if (!waitingSettlement && !scheduledToLeave) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "Chỉ áp dụng cho yêu cầu đang chờ tất toán hoặc đã duyệt nhưng sinh viên chưa rời phòng");
        }
        if (processRequest == null || processRequest.reason() == null || processRequest.reason().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Vui lòng nhập lý do xác nhận hoàn tất ngoài quy trình");
        }
        User actor = currentUserService.getCurrentUser();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        String beforeStatus = request.getStatus().name().toLowerCase();
        request.setStatus(RoomCheckoutStatus.APPROVED);
        if (request.getSettledAt() == null) {
            request.setSettledAt(now);
        }
        request.setForcedCompletionNote(processRequest.reason().trim());
        request.setForcedCompletionBy(actor.getUsername());
        request.setForcedCompletionAt(now);
        refreshTotals(request);
        // Yêu cầu chờ tất toán có thể đã được hệ thống thả giường khi đến hạn — không thả lần nữa.
        if (request.getVacatedAt() == null) {
            vacate(request, now, actor);
        }
        audit(actor, request, "HOAN_TAT_NGOAI_QUY_TRINH", "BQL xác nhận hoàn tất trả phòng ngoài quy trình",
                Map.of("status", beforeStatus), Map.of("status", "approved"),
                Map.of("reason", request.getForcedCompletionNote()));
        notifyStudent(request, "APPROVED", "Yêu cầu trả phòng đã hoàn tất", "Bạn đã hoàn tất trả phòng.", NotifyKind.SUCCESS);
        return toResponse(requestRepository.save(request));
    }

    /** Được gọi sau khi sinh viên thanh toán 1 hoá đơn — nếu sinh viên có yêu cầu trả phòng đang chờ tất toán và đã hết
     * hoá đơn nợ thì chuyển sang INSPECTED (chờ BQL hoàn tiền và duyệt). */
    @Transactional
    public void syncSettlementAfterPayment(BillResponse paidBill) {
        syncSettlementAfterPayment(paidBill, currentUserService.getCurrentStudent().getId(),
                currentUserService.getCurrentUser());
    }

    /** Như trên nhưng không cần người đăng nhập (vd. webhook SePay xác nhận tiền); {@code actor} null là hệ thống. */
    @Transactional
    public void syncSettlementAfterPayment(BillResponse paidBill, String studentId, User actor) {
        for (RoomCheckoutRequest request :
                requestRepository.findByStudent_IdAndStatus(studentId, RoomCheckoutStatus.AWAITING_SETTLEMENT)) {
            if (paidBill != null
                    && "roomCheckoutRequest".equals(paidBill.sourceType())
                    && request.getId().equals(paidBill.sourceId())) {
                Map<String, Object> metadata = new HashMap<>();
                metadata.put("billId", paidBill.id());
                metadata.put("amount", paidBill.amount());
                metadata.put("stillOwing", hasOutstandingBills(request));
                audit(actor, request, "THANH_TOAN_HOA_DON_TRA_PHONG",
                        "Sinh viên thanh toán hoá đơn thuộc yêu cầu trả phòng", null, null, metadata);
            }
            syncSettlement(request);
        }
        // Sinh viên đã rời KTX còn nợ: thanh toán hết thì gỡ trạng thái chưa hoàn tất và cho đăng ký lại.
        dormSettlementService.refreshAfterPayment(studentId);
    }

    /** Job định kỳ: giải phóng giường của các yêu cầu đã qua ngày trả phòng dự kiến (kể cả còn chờ tất toán — khi đó
     * sinh viên bị đánh dấu chưa hoàn tất công nợ) và đóng các yêu cầu quá hạn chưa được xử lý. */
    @Transactional
    public int finalizeDueCheckouts() {
        int finalized = 0;
        for (RoomCheckoutRequest request : requestRepository.findByStatusIn(List.of(
                RoomCheckoutStatus.PENDING,
                RoomCheckoutStatus.INSPECTION_SCHEDULED,
                RoomCheckoutStatus.INSPECTED,
                RoomCheckoutStatus.AWAITING_SETTLEMENT,
                RoomCheckoutStatus.APPROVED))) {
            boolean wasVacated = request.getVacatedAt() != null;
            RoomCheckoutStatus before = request.getStatus();
            syncSettlement(request);
            if ((!wasVacated && request.getVacatedAt() != null) || request.getStatus() != before) {
                finalized++;
            }
        }
        return finalized;
    }

    /** Đồng bộ trạng thái quyết toán của yêu cầu (hết nợ, đến ngày trả phòng) và lưu nếu đổi. */
    private RoomCheckoutRequest syncSettlement(RoomCheckoutRequest request) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        boolean changed = false;
        boolean notProcessedYet = request.getStatus() == RoomCheckoutStatus.PENDING
                || request.getStatus() == RoomCheckoutStatus.INSPECTION_SCHEDULED;
        if (notProcessedYet) {
            // Yêu cầu Hết kỳ không tự hết hạn: BQL vẫn phải kiểm tra (bảng điều khiển cảnh báo).
            if (!isCheckoutDatePassed(request) || request.getRequestType() == RoomCheckoutRequestType.TERM_END) {
                return request;
            }
            expire(request);
            return requestRepository.save(request);
        }
        if (request.getStatus() == RoomCheckoutStatus.AWAITING_SETTLEMENT && !hasOutstandingBills(request)) {
            refreshTotals(request);
            request.setSettlementRequired(false);
            request.setStatus(RoomCheckoutStatus.INSPECTED);
            notifyStudent(request, "SETTLED_PAID", "Đã ghi nhận thanh toán",
                    "Các khoản phát sinh khi trả phòng đã được thanh toán. Yêu cầu đang chờ BQL hoàn tiền và duyệt.",
                    NotifyKind.SUCCESS);
            notifyStaffKind(request, "SETTLED_PAID", "Sinh viên đã thanh toán, có thể hoàn tiền & duyệt",
                    "Sinh viên " + request.getStudentCode() + " đã thanh toán hết khoản phát sinh khi trả phòng.",
                    NotifyKind.SUCCESS);
            changed = true;
        }
        boolean inspectedOrApproved = request.getStatus() == RoomCheckoutStatus.APPROVED
                || request.getStatus() == RoomCheckoutStatus.INSPECTED
                || request.getStatus() == RoomCheckoutStatus.AWAITING_SETTLEMENT;
        if (inspectedOrApproved && request.getVacatedAt() == null && isCheckoutDatePassed(request)
                && roomUtilities.canDepart(request.getRoom().getId(),request.studentId())) {
            vacate(request, now, null);
            changed = true;
        }
        return changed ? requestRepository.save(request) : request;
    }

    /** Yêu cầu chưa được tiếp nhận / kiểm tra mà đã quá ngày trả phòng dự kiến: đóng lại để sinh viên không bị kẹt. */
    private void expire(RoomCheckoutRequest request) {
        String beforeStatus = request.getStatus().name().toLowerCase();
        request.setStatus(RoomCheckoutStatus.EXPIRED);
        auditActorOrSystem(null, request, "HET_HAN_YEU_CAU_TRA_PHONG",
                "Yêu cầu trả phòng quá hạn ngày dự kiến mà chưa được xử lý",
                Map.of("status", beforeStatus), Map.of("status", "expired"),
                Map.of("expectedCheckoutDate", request.getExpectedCheckoutDate().toString()));
        notifyStudent(request, "EXPIRED", "Yêu cầu trả phòng đã hết hạn",
                "Yêu cầu trả phòng của bạn đã quá ngày dự kiến mà chưa được xử lý. Vui lòng tạo yêu cầu mới nếu vẫn muốn trả phòng.",
                NotifyKind.WARNING);
        notifyStaffKind(request, "EXPIRED", "Yêu cầu trả phòng đã hết hạn",
                "Yêu cầu trả phòng của sinh viên " + request.getStudentCode() + " đã quá ngày dự kiến mà chưa được xử lý.",
                NotifyKind.WARNING);
    }

    /** Đến ngày trả phòng thì cho sinh viên rời giường. */
    private void vacateIfDue(RoomCheckoutRequest request, OffsetDateTime now) {
        if (isCheckoutDatePassed(request)) {
            vacate(request, now, null);
        }
    }

    /** Đơn kỳ sau ở giường khác, bắt đầu sau ngày trả phòng (hoặc đã được bàn giao): sinh viên ở tiếp KTX. */
    private static boolean continuesAfter(Registration registration, RoomCheckoutRequest request) {
        if (!registration.hasStayTerm() || registration.getBed().getId().equals(request.getBed().getId())) {
            return false;
        }
        return registration.getStayStartDate().isAfter(request.getExpectedCheckoutDate())
                || registration.getBedHandedOverAt() != null;
    }

    /** Giường được giữ đến HẾT ngày trả phòng dự kiến → chỉ được giải phóng khi hôm nay đã qua ngày đó. */
    private boolean isCheckoutDatePassed(RoomCheckoutRequest request) {
        return today().isAfter(request.getExpectedCheckoutDate());
    }

    /** Sinh viên thật sự rời phòng: giải phóng giường, INACTIVE, ghi hồ sơ lưu trú, đóng biên bản nhận phòng còn treo.
     * `actor` null nghĩa là hệ thống tự thả giường (đến hạn). */
    private void vacate(RoomCheckoutRequest request, OffsetDateTime now, User actor) {
        roomUtilities.assertDeparture(request.getRoom().getId(), request.studentId());
        Bed bed = request.getBed();
        if (request.studentId().equals(bed.studentId())) {
            bed.setStatus(BedStatus.AVAILABLE);
            bed.setStudent(null);
            bedRepository.save(bed);
            roomUtilities.afterDeparture(request.getRoom().getId(),request.studentId());
        }

        // Đăng ký KTX đã duyệt hết hiệu lực khi sinh viên rời đi — nếu không sẽ chặn đăng ký lại. Đơn kỳ sau ở giường
        // khác (gia hạn đổi giường) vẫn còn hiệu lực: sinh viên chỉ trả giường cũ, không rời KTX.
        List<Registration> approvedRegistrations = registrationRepository.findByStudent_IdAndStatusIn(
                request.studentId(), List.of(RegistrationStatus.APPROVED));
        List<Registration> continuing = approvedRegistrations.stream()
                .filter(registration -> continuesAfter(registration, request))
                .toList();
        approvedRegistrations.stream()
                .filter(registration -> !continuing.contains(registration))
                .forEach(registration -> registration.setStatus(RegistrationStatus.COMPLETED));
        registrationRepository.saveAll(approvedRegistrations);
        if (!continuing.isEmpty()) {
            List<CheckInRecord> oldBedCheckIns =
                    checkInRecordRepository.findByRegistration_Student_IdAndStatus(request.studentId(), CheckInStatus.PENDING)
                            .stream()
                            .filter(checkIn -> checkIn.getBed().getId().equals(request.getBed().getId()))
                            .toList();
            oldBedCheckIns.forEach(checkIn -> checkIn.setStatus(CheckInStatus.CANCELLED));
            checkInRecordRepository.saveAll(oldBedCheckIns);
            request.setVacatedAt(now);
            auditActorOrSystem(actor, request, "THA_GIUONG_TRA_PHONG", "Giải phóng giường cũ, sinh viên ở tiếp kỳ sau",
                    null, Map.of("vacatedAt", now.toString()), Map.of("continuingRegistrationId", continuing.get(0).getId()));
            notifyStudent(request, "VACATED", "Đã trả giường cũ",
                    "Giường cũ đã được giải phóng. Bạn nhận phòng ở giường mới theo đơn kỳ sau.", NotifyKind.SUCCESS);
            return;
        }

        boolean[] unsettled = {false};
        studentRepository.findById(request.studentId()).ifPresent(student -> {
            StudentPlacement.endStay(student, request.getExpectedCheckoutDate());
            studentRepository.save(student);
            // Còn công nợ khi rời KTX → ghi "chưa hoàn tất thủ tục tiền" vào hồ sơ; hết nợ thì được đăng ký lại.
            unsettled[0] = dormSettlementService.markUnsettledIfIndebted(student);
        });

        residencyRecordService.recordCheckout(
                request.studentId(),
                request.getId(),
                locations.building(request.getLocationSnapshot()),
                locations.floor(request.getLocationSnapshot()),
                request.getRoom(),
                request.getBed(),
                request.getReason());

        // Sinh viên đã rời KTX — đóng các biên bản nhận phòng còn treo để GET /student/check-in không trả biên bản cũ.
        List<CheckInRecord> pendingCheckIns =
                checkInRecordRepository.findByRegistration_Student_IdAndStatus(request.studentId(), CheckInStatus.PENDING);
        pendingCheckIns.forEach(checkIn -> checkIn.setStatus(CheckInStatus.CANCELLED));
        checkInRecordRepository.saveAll(pendingCheckIns);

        request.setVacatedAt(now);
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("vacatedAt", now.toString());
        metadata.put("dormFinancialStatus", unsettled[0] ? "unsettled" : "cleared");
        auditActorOrSystem(actor, request, "THA_GIUONG_TRA_PHONG", "Giải phóng giường khi sinh viên trả phòng",
                null, Map.of("vacatedAt", now.toString()), metadata);
        if (unsettled[0]) {
            auditActorOrSystem(actor, request, "DANH_DAU_CHUA_HOAN_TAT_CONG_NO",
                    "Đánh dấu sinh viên chưa hoàn tất công nợ khi rời KTX",
                    Map.of("dormFinancialStatus", "cleared"), Map.of("dormFinancialStatus", "unsettled"),
                    Map.of("outstandingDebt", dormSettlementService.outstandingDebt(request.studentId())));
        }
        notifyStudent(request, "VACATED", "Đã hoàn tất trả phòng", "Giường đã được giải phóng và hồ sơ lưu trú đã cập nhật.", NotifyKind.SUCCESS);
    }

    /** Còn hoá đơn (pending/failed) sinh ra TRƯỚC hoặc TẠI lúc duyệt mà sinh viên chưa thanh toán — gồm cả hoá đơn cũ
     * (chi phí sửa chữa, đền bù chuyển phòng...) và hoá đơn đền bù/phát sinh của chính yêu cầu này. Hoá đơn tạo sau lúc
     * duyệt không chặn việc hoàn tất. */
    private void notifyStudent(RoomCheckoutRequest request, String transition, String title,
            String content, NotifyKind kind) {
        notifier.student("ROOM_CHECKOUT", request.getId(), transition, request.studentId(), title,
                content, kind, NotificationPriority.IMPORTANT, "/student/requests?kind=roomCheckout&id=" + request.getId());
    }

    /** Gửi thông báo về yêu cầu trả phòng cho nhân viên. */
    private void notifyStaffKind(RoomCheckoutRequest request, String transition, String title, String content,
            NotifyKind kind) {
        notifier.staff("ROOM_CHECKOUT", request.getId(), transition, title, content,
                kind, NotificationPriority.NORMAL,
                "/requests/room-checkouts?id=" + request.getId());
    }

    /** Giá trị hoặc 0 nếu null. */
    private static BigDecimal nullToZero(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    /** Báo lỗi 409 nếu yêu cầu không ở trạng thái mong đợi. */
    private void requireStatus(RoomCheckoutRequest request, RoomCheckoutStatus expected, String message) {
        if (request.getStatus() != expected) {
            throw new ApiException(HttpStatus.CONFLICT, message);
        }
    }

    /** today <= date < expectedCheckoutDate (nghiêm ngặt) — áp dụng cho ngày sinh viên đề xuất và ngày BQL chốt. */
    private void validateInspectionDate(LocalDate inspectionDate, LocalDate expectedCheckoutDate) {
        if (inspectionDate == null || inspectionDate.isBefore(today()) || !inspectionDate.isBefore(expectedCheckoutDate)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Ngày kiểm tra phòng phải từ hôm nay và trước ngày trả phòng dự kiến",
                    "INSPECTION_DATE_INVALID",
                    null);
        }
    }

    /** Ghi nhật ký thao tác trên yêu cầu sau khi giao dịch commit. */
    private void audit(User actor, RoomCheckoutRequest request, String action, String description,
            Object before, Object after, Map<String, Object> metadata) {
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.ROOM_CHECKOUT_CATEGORY, action, description, "ROOM_CHECKOUT_REQUEST",
                request.getId(), targetLabel(request), before, after, actor, withStudent(request, metadata));
    }

    /** `actor` null → ghi nhận hành động của hệ thống (scheduler / đồng bộ tự động). */
    private void auditActorOrSystem(User actor, RoomCheckoutRequest request, String action, String description,
            Object before, Object after, Map<String, Object> metadata) {
        if (actor != null) {
            audit(actor, request, action, description, before, after, metadata);
            return;
        }
        auditLogService.recordSystemSuccess(
                AuditLogService.ROOM_CHECKOUT_CATEGORY, action, description, "ROOM_CHECKOUT_REQUEST",
                request.getId(), targetLabel(request), before, after, withStudent(request, metadata));
    }

    /** Nhãn đối tượng nhật ký: tên (mã sinh viên). */
    private String targetLabel(RoomCheckoutRequest request) {
        return request.getStudentName() + " (" + request.getStudentCode() + ")";
    }

    /** Metadata nhật ký kèm id sinh viên. */
    private Map<String, Object> withStudent(RoomCheckoutRequest request, Map<String, Object> metadata) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("studentId", request.studentId());
        result.put("studentCode", request.getStudentCode());
        if (metadata != null) {
            result.putAll(metadata);
        }
        return result;
    }

    /** Ghi nhật ký kết quả kiểm tra tài sản và khoản đền bù. */
    private void auditInspection(User actor, RoomCheckoutRequest request, Inspection inspection,
            BigDecimal extraChargesTotal, BigDecimal debtOffset, boolean awaitingSettlement) {
        List<Map<String, Object>> assets = new ArrayList<>();
        for (RoomCheckoutAssetEvaluation evaluation : inspection.evaluations()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("assetId", evaluation.getAsset().getId());
            item.put("status", evaluation.getStatus().name().toLowerCase());
            item.put("evidenceCount", evaluation.getEvidenceAttachmentIds().size());
            if (evaluation.getStatus() == HandoverAssetStatus.ISSUE) {
                item.put("costAmount", evaluation.getCostAmount());
                item.put("costResponsibility", evaluation.getCostResponsibility().name().toLowerCase());
            }
            assets.add(item);
        }
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("assets", assets);
        metadata.put("compensationTotal", inspection.compensationTotal());
        metadata.put("extraChargesTotal", extraChargesTotal);
        metadata.put("debtOffsetAmount", debtOffset);
        metadata.put("note", request.getProcessedNote() == null ? "" : request.getProcessedNote());
        metadata.put("result", awaitingSettlement ? "awaiting_settlement" : "inspected");
        audit(actor, request, "KIEM_TRA_TAI_SAN_TRA_PHONG", "BQL kiểm tra tài sản phòng khi trả phòng",
                Map.of("status", "inspection_scheduled"),
                Map.of("status", awaitingSettlement ? "awaiting_settlement" : "inspected"), metadata);
    }

    /** Sinh viên còn hóa đơn chưa thanh toán phát sinh trước khi xử lý. */
    private boolean hasOutstandingBills(RoomCheckoutRequest request) {
        OffsetDateTime cutoff = request.getProcessedAt();
        return billService.findAllForStudent(request.studentId()).stream()
                .filter(bill -> bill.getStatus() == BillStatus.PENDING || bill.getStatus() == BillStatus.FAILED)
                .anyMatch(bill -> cutoff == null || !bill.getCreatedAt().isAfter(cutoff));
    }

    /** Tiền thuê đã đóng cả kỳ (Room.price x tổng số tháng của kỳ đăng ký) nhưng sinh viên ở chưa hết: hoàn lại phần chưa ở.
     * <pre>
     * usedMonths      = số tháng đã ở tính từ ngày bắt đầu ở đến HẾT ngày trả phòng dự kiến (StayPeriodCalculator: tháng nguyên
     *                   + phần lẻ &lt;= 15 ngày tính 0.5 tháng, &gt; 15 ngày tính 1 tháng)
     * remainingMonths = totalMonths - usedMonths
     * refund          = giá phòng 1 tháng x remainingMonths (làm tròn HALF_UP về đồng)
     * </pre>
     * Đơn theo kỳ lưu trú: totalMonths = N của kỳ, mốc = ngày bắt đầu kỳ, giá = giá tháng đang áp dụng đã lưu (BQL đổi
     * giá phòng giữa kỳ không làm sai tiền hoàn); tiền hoàn không vượt số đã đóng. Đơn cũ 6/12 tháng: mốc = ngày bắt
     * đầu ở của biên bản đăng ký, giá = giá tháng đã chốt lúc đăng ký. Yêu cầu Hết kỳ hoàn 0. Không có căn cứ thì không hoàn. */
    private RentRefund calculateRentRefund(RoomCheckoutRequest request) {
        var basis = stayBasisResolver.resolve(request.studentId());
        BigDecimal monthlyPrice = basis.map(StayBasisResolver.StayBasis::monthlyPrice)
                .orElse(request.getRoom().getPrice() != null ? request.getRoom().getPrice() : BigDecimal.ZERO);
        RentRefund noData = new RentRefund(BigDecimal.ZERO, monthlyPrice, null, null, null);
        return basis
                .filter(stay -> stay.totalMonths() != null && stay.totalMonths().signum() > 0)
                .map(stay -> {
                    BigDecimal totalMonths = stay.totalMonths();
                    // Giường được giữ đến hết ngày trả phòng dự kiến => ngày đó cũng tính là đã ở.
                    BigDecimal usedMonths = StayPeriodCalculator.usedMonths(
                            stay.periodStart(), request.getExpectedCheckoutDate().plusDays(1), totalMonths);
                    BigDecimal remainingMonths = StayPeriodCalculator.remainingMonths(usedMonths, totalMonths);
                    if (request.getRequestType() == RoomCheckoutRequestType.TERM_END) {
                        remainingMonths = BigDecimal.ZERO.setScale(1);
                    }
                    BigDecimal amount = monthlyPrice.multiply(remainingMonths).setScale(0, RoundingMode.HALF_UP);
                    Registration registration = stay.registration();
                    if (stay.fixedTerm() && registration.getTotalAmount() != null) {
                        amount = amount.min(registration.getTotalAmount().setScale(0, RoundingMode.HALF_UP));
                    }
                    return new RentRefund(amount, monthlyPrice, usedMonths, remainingMonths, totalMonths);
                })
                .orElse(noData);
    }

    /** Tiền phòng hoàn lại: số tiền, đơn giá, số tháng đã ở, còn lại, tổng. */
    private record RentRefund(
            BigDecimal amount,
            BigDecimal monthlyPrice,
            BigDecimal usedMonths,
            BigDecimal remainingMonths,
            BigDecimal totalMonths) {}

    /** Kết quả kiểm tra tài sản: các đánh giá CHƯA lưu + tổng đền bù sinh viên phải chịu. */
    private record Inspection(List<RoomCheckoutAssetEvaluation> evaluations, BigDecimal compensationTotal) {}

    /** Kiểm tra từng tài sản của phòng (chỉ xác thực và tính toán, KHÔNG ghi DB) — tài sản không được nhắc tới mặc định
     * "ok". Tổng đền bù = tổng chi phí của các tài sản có costResponsibility = STUDENT. */
    private Inspection buildInspection(RoomCheckoutRequest request, RoomCheckoutInspectionRequest processRequest) {
        List<Asset> assets = assetRepository.findByRoom_Id(request.getRoom().getId());
        Map<String, RoomTransferApproveRequest.AssetInspectionItem> itemsByAssetId = new HashMap<>();
        if (processRequest != null && processRequest.assetEvaluations() != null) {
            for (RoomTransferApproveRequest.AssetInspectionItem item : processRequest.assetEvaluations()) {
                if (item.assetId() != null) {
                    itemsByAssetId.put(item.assetId(), item);
                }
            }
        }

        List<RoomCheckoutAssetEvaluation> evaluations = new ArrayList<>();
        BigDecimal compensationTotal = BigDecimal.ZERO;
        for (Asset asset : assets) {
            RoomTransferApproveRequest.AssetInspectionItem item = itemsByAssetId.get(asset.getId());
            RoomCheckoutAssetEvaluation evaluation = new RoomCheckoutAssetEvaluation();
            evaluation.setRoomCheckoutRequest(request);
            evaluation.setAsset(asset);

            if (item == null || !"issue".equalsIgnoreCase(item.status())) {
                evaluation.setStatus(HandoverAssetStatus.OK);
            } else {
                evaluation.setStatus(HandoverAssetStatus.ISSUE);
                evaluation.setIssueType(parseIssueType(item.issueType()));
                evaluation.setNote(item.note());
                attachmentService.validateExists(item.evidenceAttachmentIds());
                if (item.evidenceAttachmentIds() != null) {
                    evaluation.getEvidenceAttachmentIds().addAll(item.evidenceAttachmentIds());
                }
                BigDecimal costAmount = item.costAmount();
                if (costAmount != null && costAmount.signum() < 0) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "costAmount phải >= 0");
                }
                CostResponsibility responsibility = item.costResponsibility() != null
                        ? parseCostResponsibility(item.costResponsibility())
                        : CostResponsibility.NONE;
                evaluation.setCostAmount(costAmount);
                evaluation.setCostResponsibility(responsibility);
                if (responsibility == CostResponsibility.STUDENT && costAmount != null && costAmount.signum() > 0) {
                    compensationTotal = compensationTotal.add(costAmount);
                }
            }
            evaluations.add(evaluation);
        }
        return new Inspection(evaluations, compensationTotal);
    }

    /** Ghi người xử lý, ghi chú và thời điểm xử lý. */
    private void applyProcessing(RoomCheckoutRequest request, String note) {
        request.setProcessedNote(note);
        request.recordProcessing(currentUserService.getCurrentUser());
        request.setProcessedAt(OffsetDateTime.now(ZoneOffset.UTC));
    }

    /** Chụp thông tin sinh viên và chỗ ở hiện tại vào yêu cầu. */
    private void applyStudentSnapshot(RoomCheckoutRequest request, Student student) {
        request.setStudent(student);
        request.setStudentCode(student.getStudentCode());
        request.setStudentName(student.getFullName());
        request.setFaculty(student.getFaculty());
        request.setClassName(student.getCourse());
        request.setPhone(student.getPhone());
        request.setEmail(student.getEmail());
    }

    /** Cập nhật số liệu tổng hợp hoá đơn của sinh viên (không dùng tiền cọc nên các field cọc luôn 0). */
    private void refreshTotals(RoomCheckoutRequest request) {
        List<Bill> bills = billService.findAllForStudent(request.studentId());
        BigDecimal totalIncurredCost =
                billService.sumByStatuses(bills, EnumSet.of(BillStatus.PENDING, BillStatus.PAID, BillStatus.FAILED));
        BigDecimal totalPaidCost = billService.sumByStatuses(bills, EnumSet.of(BillStatus.PAID));
        BigDecimal outstandingDebt =
                billService.sumByStatuses(bills, EnumSet.of(BillStatus.PENDING, BillStatus.FAILED));

        request.setDepositAmount(BigDecimal.ZERO);
        request.setTotalIncurredCost(totalIncurredCost);
        request.setTotalPaidCost(totalPaidCost);
        request.setOutstandingDebt(outstandingDebt);
        request.setDepositRefundAmount(BigDecimal.ZERO);
        request.setRemainingDebtAfterDeposit(outstandingDebt);
    }

    /** Yêu cầu trả về kèm hóa đơn, tài sản, chứng từ và thông tin hoàn trả. */
    private RoomCheckoutRequestResponse toResponse(RoomCheckoutRequest request) {
        List<BillResponse> bills = billService.findAllForStudent(request.studentId()).stream()
                .map(BillResponse::from)
                .toList();
        List<RoomCheckoutAssetEvaluationResponse> assetEvaluations = assetEvaluationRepository
                .findByRoomCheckoutRequestId(request.getId())
                .stream()
                .map(evaluation -> RoomCheckoutAssetEvaluationResponse.from(
                        evaluation, attachmentService.resolveSummaries(evaluation.getEvidenceAttachmentIds())))
                .toList();
        return RoomCheckoutRequestResponse.from(locations,
                request,
                attachmentService.resolveSummaries(request.getAttachmentIds()),
                attachmentService.resolveSummaries(request.getRefundProofAttachmentIds()),
                assetEvaluations,
                bills,
                recipientOf(request.studentId()));
    }

    /** Yêu cầu theo id; không thấy thì 404. */
    private RoomCheckoutRequest findOrThrow(String id) {
        return requestRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy yêu cầu"));
    }

    /** Ngày hôm nay theo giờ Việt Nam. */
    private LocalDate today() {
        return LocalDate.now(VN_ZONE);
    }

    /** Loại hư hao; bắt buộc khi tài sản có hư hao. */
    private HandoverIssueType parseIssueType(String value) {
        if (value == null || value.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "issueType không được để trống khi tài sản có hư hao");
        }
        try {
            return HandoverIssueType.fromWireValue(value);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "issueType không hợp lệ");
        }
    }

    /** Bên chịu chi phí từ chuỗi; sai thì 400. */
    private CostResponsibility parseCostResponsibility(String value) {
        try {
            return CostResponsibility.fromWireValue(value);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "costResponsibility không hợp lệ");
        }
    }

    /** Điều kiện tìm yêu cầu theo từ khóa, trạng thái, tòa, phòng. */
    private Specification<RoomCheckoutRequest> buildSpecification(
            String keyword, RoomCheckoutStatus status, String buildingId, String roomId) {
        Specification<RoomCheckoutRequest> specification = (root, query, cb) -> cb.conjunction();
        if (keyword != null) {
            String pattern = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
            specification = specification.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("studentName")), pattern),
                    cb.like(cb.lower(root.get("studentCode")), pattern)));
        }
        if (status != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (buildingId != null) {
            specification = specification.and(
                    (root, query, cb) -> cb.equal(root.get("locationSnapshot").get("buildingId"), buildingId));
        }
        if (roomId != null) {
            specification =
                    specification.and((root, query, cb) -> cb.equal(root.get("bed").get("room").get("id"), roomId));
        }
        return specification;
    }

    /** Chuỗi đã cắt khoảng trắng; rỗng thì null. */
    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    /** Trạng thái lọc; rỗng hoặc all thì không lọc, sai thì 400. */
    private RoomCheckoutStatus parseStatus(String value) {
        if (value == null || value.isBlank() || value.equalsIgnoreCase("all")) {
            return null;
        }
        try {
            return RoomCheckoutStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "status không hợp lệ");
        }
    }

    /** Trang ≥ 0 và kích thước 1–100. */
    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
    }
}
