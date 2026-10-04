package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetMaintenanceRecordRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.RefundRecipientResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutApproveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutAssetEvaluationResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutExtraChargeItem;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutForceCompleteRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRefundPreviewResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.AssetChecklistItemResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferApproveRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInType;
import fit.se.smartdormitorymanagementsystemserver.enums.CostResponsibility;
import fit.se.smartdormitorymanagementsystemserver.enums.HandoverAssetStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.HandoverIssueType;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomTransferStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.StudentStatus;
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
import fit.se.smartdormitorymanagementsystemserver.repository.AssetRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomCheckoutAssetEvaluationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomCheckoutRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTransferRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Luồng trả phòng: PENDING → (BQL duyệt, kiểm tra tài sản, tính tiền thuê hoàn lại) → AWAITING_SETTLEMENT (còn hoá
 * đơn sinh viên phải nộp) → APPROVED. Giường được giữ đến HẾT ngày trả phòng dự kiến; sau đó hệ thống mới giải
 * phóng giường, đặt sinh viên INACTIVE và ghi hồ sơ lưu trú (vacatedAt). Không dùng tiền cọc. */
@Service
public class RoomCheckoutRequestService {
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
    private final AssetRepository assetRepository;
    private final AssetService assetService;
    private final BillService billService;
    private final AssetChecklistBuilder assetChecklistBuilder;
    private final RefundProofSupport refundProofSupport;
    private final BusinessNotifier notifier;
    private final RegistrationRepository registrationRepository;
    private final DormSettlementService dormSettlementService;
    private final RefundRecordingSupport refundRecordingSupport;

    public RoomCheckoutRequestService(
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
            RefundRecordingSupport refundRecordingSupport) {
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
    }

    @Transactional
    public RoomCheckoutRequestResponse create(RoomCheckoutRequestCreateRequest requestDto) {
        Student student = currentUserService.getCurrentStudent();
        attachmentService.validateExists(requestDto.attachmentIds());
        if (requestDto.expectedCheckoutDate().isBefore(today())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "expectedCheckoutDate không được ở quá khứ");
        }
        if (requestRepository.existsByStudentIdAndStatus(student.getId(), RoomCheckoutStatus.PENDING)) {
            throw new ApiException(HttpStatus.CONFLICT, "Bạn đã có 1 yêu cầu trả phòng đang chờ duyệt");
        }
        if (requestRepository.existsActiveByStudentId(student.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "Bạn đang có 1 yêu cầu trả phòng chưa hoàn tất");
        }
        if (roomTransferRequestRepository.existsByStudentIdAndStatus(student.getId(), RoomTransferStatus.PENDING)
                || roomTransferRequestRepository.existsByStudentIdAndStatus(
                        student.getId(), RoomTransferStatus.AWAITING_SETTLEMENT)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Bạn đang có yêu cầu chuyển phòng chưa hoàn tất, vui lòng hoàn tất trước khi trả phòng");
        }
        ResidencyRecord current = residencyRecordService
                .findCurrent(student.getId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST, "Sinh viên chưa có nơi ở hiện tại để yêu cầu trả phòng"));

        RoomCheckoutRequest request = new RoomCheckoutRequest();
        applyStudentSnapshot(request, student);
        request.setBuilding(current.getBuilding());
        request.setFloor(current.getFloor());
        request.setRoom(current.getRoom());
        request.setBed(current.getBed());
        request.setExpectedCheckoutDate(requestDto.expectedCheckoutDate());
        request.setReason(requestDto.reason().trim());
        request.setStudentNote(requestDto.studentNote());
        if (requestDto.attachmentIds() != null) {
            request.getAttachmentIds().addAll(requestDto.attachmentIds());
        }
        RoomCheckoutRequest saved = requestRepository.save(request);
        notifyStaff(saved, "SUBMITTED", "Yêu cầu trả phòng mới", "Sinh viên đã gửi yêu cầu trả phòng.");
        return toResponse(saved);
    }

    @Transactional
    public PageResponse<RoomCheckoutRequestResponse> getMine(int page, int size) {
        validatePage(page, size);
        String studentId = currentUserService.getCurrentStudent().getId();
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "submittedAt"));
        Page<RoomCheckoutRequest> result = requestRepository.findByStudentId(studentId, pageable);
        return PageResponse.from(result.map(this::syncSettlement).map(this::toResponse));
    }

    @Transactional
    public RoomCheckoutRequestResponse getById(String id) {
        RoomCheckoutRequest request = findOrThrow(id);
        var user = currentUserService.getCurrentUser();
        if (!request.getStudentId().equals(user.getId())) {
            currentUserService.requireStaff();
        }
        return toResponse(syncSettlement(request));
    }

    @Transactional
    public PageResponse<RoomCheckoutRequestResponse> search(
            int page, int size, String keyword, String status, String buildingId, String roomId) {
        currentUserService.requireStaff();
        validatePage(page, size);
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "submittedAt"));
        Specification<RoomCheckoutRequest> specification =
                buildSpecification(normalize(keyword), parseStatus(status), normalize(buildingId), normalize(roomId));
        return PageResponse.from(requestRepository
                .findAll(specification, pageable)
                .map(this::syncSettlement)
                .map(this::toResponse));
    }

    /** Danh sách tài sản phòng đang ở để BQL kiểm tra trước khi duyệt, kèm tình trạng sinh viên đã ghi nhận lúc nhận phòng. */
    @Transactional(readOnly = true)
    public List<AssetChecklistItemResponse> getAssetChecklist(String id) {
        currentUserService.requireStaff();
        RoomCheckoutRequest request = findOrThrow(id);
        return assetChecklistBuilder.build(request.getStudentId(), request.getRoom().getId());
    }

    /** Xem trước tiền thuê KTX phải hoàn khi duyệt (cùng công thức lúc duyệt) — để BQL biết có cần chứng từ hoàn trả. */
    @Transactional(readOnly = true)
    public RoomCheckoutRefundPreviewResponse previewRefund(String id) {
        currentUserService.requireStaff();
        RoomCheckoutRequest request = findOrThrow(id);
        if (request.getStatus() != RoomCheckoutStatus.PENDING) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "Yêu cầu đã được xử lý — xem số liệu chính thức qua chi tiết yêu cầu");
        }
        RentRefund refund = calculateRentRefund(request);
        BigDecimal outstandingDebt = billService.sumByStatuses(
                billService.findAllForStudent(request.getStudentId()),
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
                recipientOf(request.getStudentId()));
    }

    private RefundRecipientResponse recipientOf(String studentId) {
        return studentRepository.findById(studentId).map(RefundRecipientResponse::from).orElse(null);
    }

    private static BigDecimal positiveOrNull(BigDecimal value) {
        return value.signum() > 0 ? value : null;
    }

    /** BQL duyệt: kiểm tra tài sản phòng, tính tiền thuê hoàn lại rồi CẤN TRỪ vào nợ của sinh viên (mọi hoá đơn pending/failed,
     * gồm cả hoá đơn đền bù vừa sinh). Phần tiền hoàn còn dư sau cấn trừ KTX phải chi trả sinh viên — bắt buộc chứng từ.
     * Còn nợ sau cấn trừ → AWAITING_SETTLEMENT; hết nợ → APPROVED. Giường chỉ được giải phóng sau hết ngày trả phòng dự
     * kiến (xem syncSettlement). Cấn trừ chỉ áp dụng cho trả phòng, không áp dụng cho các yêu cầu khác. */
    @Transactional
    public RoomCheckoutRequestResponse approve(String id, RoomCheckoutApproveRequest processRequest) {
        currentUserService.requireStaff();
        RoomCheckoutRequest request = findOrThrow(id);
        if (request.getStatus() != RoomCheckoutStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Yêu cầu đã được xử lý trước đó");
        }
        String staffUsername = currentUserService.getCurrentUser().getUsername();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        // Mọi kiểm tra đầu vào (kể cả tính đền bù) chạy TRƯỚC khi ghi DB để lỗi không để lại dữ liệu rác.
        List<RoomCheckoutExtraChargeItem> extraCharges =
                processRequest != null && processRequest.extraCharges() != null
                        ? processRequest.extraCharges()
                        : List.of();
        BigDecimal extraChargesTotal = BigDecimal.ZERO;
        for (RoomCheckoutExtraChargeItem item : extraCharges) {
            if (item.title() == null || item.title().isBlank() || item.amount() == null || item.amount().signum() <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "extraCharges cần title và amount > 0");
            }
            extraChargesTotal = extraChargesTotal.add(item.amount());
        }
        Inspection inspection = buildInspection(request, processRequest);

        RentRefund refund = calculateRentRefund(request);
        BigDecimal existingDebt = billService.sumByStatuses(
                billService.findAllForStudent(request.getStudentId()),
                EnumSet.of(BillStatus.PENDING, BillStatus.FAILED));
        BigDecimal totalDebt = existingDebt.add(inspection.compensationTotal()).add(extraChargesTotal);
        BigDecimal debtOffset = refund.amount().min(totalDebt);
        BigDecimal refundPayout = refund.amount().subtract(totalDebt).max(BigDecimal.ZERO);

        List<String> refundProofIds = List.of();
        if (refundPayout.signum() > 0) {
            boolean refunded = processRequest != null && Boolean.TRUE.equals(processRequest.refunded());
            refundProofIds = processRequest != null ? processRequest.refundProofAttachmentIds() : null;
            if (!refunded || refundProofIds == null || refundProofIds.isEmpty()) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "Sau khi cấn trừ nợ, KTX còn phải hoàn trả " + refundPayout.toPlainString()
                                + "đ — cần đính kèm chứng từ đã hoàn trả để phê duyệt");
            }
            refundProofSupport.validateProofs(refundProofIds);
            refundProofSupport.validateNote(processRequest.refundNote());
        }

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
        request.setCompensationAmount(positiveOrNull(inspection.compensationTotal()));
        if (inspection.compensationTotal().signum() > 0) {
            billService.createFromCheckoutSettlement(
                    request, "Đền bù tài sản hư hao khi trả phòng", null, inspection.compensationTotal(), staffUsername);
        }
        for (RoomCheckoutExtraChargeItem item : extraCharges) {
            billService.createFromCheckoutSettlement(
                    request, item.title().trim(), item.relatedAsset(), item.amount(), staffUsername);
        }

        request.setRentRefundAmount(positiveOrNull(refund.amount()));
        request.setMonthlyRentPrice(refund.monthlyPrice());
        request.setUsedMonths(refund.usedMonths());
        request.setRemainingMonths(refund.remainingMonths());
        request.setTotalMonths(refund.totalMonths());
        // Cấn trừ tiền hoàn vào nợ — chỉ ở luồng trả phòng.
        billService.offsetDebtWithCredit(request.getStudentId(), refund.amount());
        request.setDebtOffsetAmount(positiveOrNull(debtOffset));
        request.setRefundPayoutAmount(positiveOrNull(refundPayout));
        if (refundPayout.signum() > 0) {
            // Duyệt đồng thời là xác nhận đã hoàn trả phần còn lại (đã có chứng từ ở trên).
            request.getRefundProofAttachmentIds().addAll(refundProofIds);
            request.setRefundConfirmed(true);
            request.setRefundConfirmedBy(staffUsername);
            request.setRefundConfirmedAt(now);
            refundRecordingSupport.record(
                    RefundRecordingSupport.CHECKOUT_SOURCE,
                    request.getId(),
                    request.getStudentId(),
                    refundPayout,
                    refundProofIds.size(),
                    currentUserService.getCurrentUser(),
                    now);
        }

        applyProcessing(request, processRequest != null ? processRequest.note() : null);
        if (refundPayout.signum() > 0) {
            request.setProcessedNote(
                    refundProofSupport.appendNote(request.getProcessedNote(), processRequest.refundNote()));
        }
        refreshTotals(request);

        boolean hasOutstanding = hasOutstandingBills(request);
        request.setSettlementRequired(hasOutstanding);
        if (hasOutstanding) {
            request.setStatus(RoomCheckoutStatus.AWAITING_SETTLEMENT);
        } else {
            request.setStatus(RoomCheckoutStatus.APPROVED);
            request.setSettledAt(now);
            vacateIfDue(request, now);
        }
        if (hasOutstanding) {
            notifier.student("ROOM_CHECKOUT", request.getId(), request.getStatus().name(),
                    request.getStudentId(), DormSettlementService.UNSETTLED_MESSAGE,
                    "Yêu cầu trả phòng đang chờ tất toán. Vui lòng thanh toán các khoản công nợ để hoàn tất trả phòng.",
                    NotifyKind.WARNING, NotificationPriority.IMPORTANT, DormSettlementService.DEBT_PAGE_PATH);
        } else {
            notifyStudent(request, request.getStatus().name(), "Yêu cầu trả phòng đã được xử lý",
                    "Yêu cầu đã được duyệt. Giường sẽ được giải phóng sau ngày trả phòng.", NotifyKind.INFO);
        }
        return toResponse(requestRepository.save(request));
    }

    @Transactional
    public RoomCheckoutRequestResponse reject(String id, RoomCheckoutProcessRequest processRequest) {
        currentUserService.requireStaff();
        RoomCheckoutRequest request = findOrThrow(id);
        if (request.getStatus() != RoomCheckoutStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Yêu cầu đã được xử lý trước đó");
        }
        request.setStatus(RoomCheckoutStatus.REJECTED);
        applyProcessing(request, processRequest != null ? processRequest.note() : null);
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
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        request.setStatus(RoomCheckoutStatus.APPROVED);
        if (request.getSettledAt() == null) {
            request.setSettledAt(now);
        }
        request.setForcedCompletionNote(processRequest.reason().trim());
        request.setForcedCompletionBy(currentUserService.getCurrentUser().getUsername());
        request.setForcedCompletionAt(now);
        refreshTotals(request);
        vacate(request, now);
        notifyStudent(request, "APPROVED", "Yêu cầu trả phòng đã hoàn tất", "Bạn đã hoàn tất trả phòng.", NotifyKind.SUCCESS);
        return toResponse(requestRepository.save(request));
    }

    /** Được gọi sau khi sinh viên thanh toán 1 hoá đơn — nếu sinh viên có yêu cầu trả phòng đang chờ tất toán và đã hết
     * hoá đơn nợ thì chuyển sang APPROVED. */
    @Transactional
    public void syncSettlementAfterPayment() {
        String studentId = currentUserService.getCurrentStudent().getId();
        requestRepository
                .findByStudentIdAndStatus(studentId, RoomCheckoutStatus.AWAITING_SETTLEMENT)
                .forEach(this::syncSettlement);
        // Sinh viên đã rời KTX còn nợ: thanh toán hết thì gỡ trạng thái chưa hoàn tất và cho đăng ký lại.
        dormSettlementService.refreshAfterPayment(studentId);
    }

    /** Job định kỳ: giải phóng giường của các yêu cầu đã duyệt mà sinh viên đã qua ngày trả phòng dự kiến. */
    @Transactional
    public int finalizeDueCheckouts() {
        int finalized = 0;
        for (RoomCheckoutRequest request :
                requestRepository.findByStatusAndVacatedAtIsNull(RoomCheckoutStatus.APPROVED)) {
            syncSettlement(request);
            if (request.getVacatedAt() != null) {
                finalized++;
            }
        }
        return finalized;
    }

    private RoomCheckoutRequest syncSettlement(RoomCheckoutRequest request) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        boolean changed = false;
        if (request.getStatus() == RoomCheckoutStatus.AWAITING_SETTLEMENT && !hasOutstandingBills(request)) {
            refreshTotals(request);
            request.setStatus(RoomCheckoutStatus.APPROVED);
            request.setSettledAt(now);
            notifyStudent(request, "APPROVED", "Yêu cầu trả phòng đã được duyệt", "Các khoản tất toán đã hoàn thành.", NotifyKind.SUCCESS);
            changed = true;
        }
        if (request.getStatus() == RoomCheckoutStatus.APPROVED
                && request.getVacatedAt() == null
                && isCheckoutDatePassed(request)) {
            vacate(request, now);
            changed = true;
        }
        return changed ? requestRepository.save(request) : request;
    }

    private void vacateIfDue(RoomCheckoutRequest request, OffsetDateTime now) {
        if (isCheckoutDatePassed(request)) {
            vacate(request, now);
        }
    }

    /** Giường được giữ đến HẾT ngày trả phòng dự kiến → chỉ được giải phóng khi hôm nay đã qua ngày đó. */
    private boolean isCheckoutDatePassed(RoomCheckoutRequest request) {
        return today().isAfter(request.getExpectedCheckoutDate());
    }

    /** Sinh viên thật sự rời phòng: giải phóng giường, INACTIVE, ghi hồ sơ lưu trú, đóng biên bản nhận phòng còn treo. */
    private void vacate(RoomCheckoutRequest request, OffsetDateTime now) {
        Bed bed = request.getBed();
        if (request.getStudentId().equals(bed.getStudentId())) {
            bed.setStatus(BedStatus.AVAILABLE);
            bed.setStudentId(null);
            bedRepository.save(bed);
        }

        // Đăng ký KTX đã duyệt hết hiệu lực khi sinh viên rời đi — nếu không sẽ chặn đăng ký lại.
        List<Registration> approvedRegistrations = registrationRepository.findByStudentIdAndStatusIn(
                request.getStudentId(), List.of(RegistrationStatus.APPROVED));
        approvedRegistrations.forEach(registration -> registration.setStatus(RegistrationStatus.COMPLETED));
        registrationRepository.saveAll(approvedRegistrations);

        studentRepository.findById(request.getStudentId()).ifPresent(student -> {
            student.setRoomNumber(null);
            student.setStatus(StudentStatus.INACTIVE);
            student.setEndDate(request.getExpectedCheckoutDate());
            studentRepository.save(student);
            // Còn công nợ khi rời KTX → ghi "chưa hoàn tất thủ tục tiền" vào hồ sơ; hết nợ thì được đăng ký lại.
            dormSettlementService.markUnsettledIfIndebted(student);
        });

        residencyRecordService.recordCheckout(
                request.getStudentId(),
                request.getId(),
                request.getBuilding(),
                request.getFloor(),
                request.getRoom(),
                request.getBed(),
                request.getReason());

        // Sinh viên đã rời KTX — đóng các biên bản nhận phòng còn treo để GET /student/check-in không trả biên bản cũ.
        List<CheckInRecord> pendingCheckIns =
                checkInRecordRepository.findByStudentIdAndStatus(request.getStudentId(), CheckInStatus.PENDING);
        pendingCheckIns.forEach(checkIn -> checkIn.setStatus(CheckInStatus.CANCELLED));
        checkInRecordRepository.saveAll(pendingCheckIns);

        request.setVacatedAt(now);
        notifyStudent(request, "VACATED", "Đã hoàn tất trả phòng", "Giường đã được giải phóng và hồ sơ lưu trú đã cập nhật.", NotifyKind.SUCCESS);
    }

    /** Còn hoá đơn (pending/failed) sinh ra TRƯỚC hoặc TẠI lúc duyệt mà sinh viên chưa thanh toán — gồm cả hoá đơn cũ
     * (chi phí sửa chữa, đền bù chuyển phòng...) và hoá đơn đền bù/phát sinh của chính yêu cầu này. Hoá đơn tạo sau lúc
     * duyệt không chặn việc hoàn tất. */
    private void notifyStudent(RoomCheckoutRequest request, String transition, String title,
            String content, NotifyKind kind) {
        notifier.student("ROOM_CHECKOUT", request.getId(), transition, request.getStudentId(), title,
                content, kind, NotificationPriority.IMPORTANT, "/student/requests?kind=roomCheckout&id=" + request.getId());
    }

    private void notifyStaff(RoomCheckoutRequest request, String transition, String title, String content) {
        notifier.staff("ROOM_CHECKOUT", request.getId(), transition, title, content,
                NotifyKind.INFO, NotificationPriority.NORMAL,
                "/requests/room-checkouts?id=" + request.getId());
    }

    private boolean hasOutstandingBills(RoomCheckoutRequest request) {
        OffsetDateTime cutoff = request.getProcessedAt();
        return billService.findAllForStudent(request.getStudentId()).stream()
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
     * Dùng giá phòng đang ở (sau các lần chuyển phòng phần chênh lệch đã được tất toán). Không có biên bản đăng ký để tính
     * thì không hoàn (0, các thành phần null). */
    private RentRefund calculateRentRefund(RoomCheckoutRequest request) {
        BigDecimal monthlyPrice = request.getRoom().getPrice() != null ? request.getRoom().getPrice() : BigDecimal.ZERO;
        RentRefund noData = new RentRefund(BigDecimal.ZERO, monthlyPrice, null, null, null);
        return checkInRecordRepository
                .findFirstByStudentIdAndCheckInTypeOrderByCreatedAtDesc(request.getStudentId(), CheckInType.REGISTRATION)
                .map(checkIn -> {
                    Registration registration = checkIn.getRegistration();
                    LocalDate periodStart = checkIn.getStayStartDate();
                    if (registration == null || registration.getPricingPeriod() == null || periodStart == null) {
                        return noData;
                    }
                    long totalMonths = registration.getPricingPeriod().getMonths();
                    if (totalMonths <= 0) {
                        return noData;
                    }
                    // Giường được giữ đến hết ngày trả phòng dự kiến => ngày đó cũng tính là đã ở.
                    BigDecimal usedMonths = StayPeriodCalculator.usedMonths(
                            periodStart, request.getExpectedCheckoutDate().plusDays(1), totalMonths);
                    BigDecimal remainingMonths = StayPeriodCalculator.remainingMonths(usedMonths, totalMonths);
                    BigDecimal amount = monthlyPrice.multiply(remainingMonths).setScale(0, RoundingMode.HALF_UP);
                    return new RentRefund(amount, monthlyPrice, usedMonths, remainingMonths, (int) totalMonths);
                })
                .orElse(noData);
    }

    private record RentRefund(
            BigDecimal amount,
            BigDecimal monthlyPrice,
            BigDecimal usedMonths,
            BigDecimal remainingMonths,
            Integer totalMonths) {}

    /** Kết quả kiểm tra tài sản: các đánh giá CHƯA lưu + tổng đền bù sinh viên phải chịu. */
    private record Inspection(List<RoomCheckoutAssetEvaluation> evaluations, BigDecimal compensationTotal) {}

    /** Kiểm tra từng tài sản của phòng (chỉ xác thực và tính toán, KHÔNG ghi DB) — tài sản không được nhắc tới mặc định
     * "ok". Tổng đền bù = tổng chi phí của các tài sản có costResponsibility = STUDENT. */
    private Inspection buildInspection(RoomCheckoutRequest request, RoomCheckoutApproveRequest processRequest) {
        List<Asset> assets = assetRepository.findByRoomId(request.getRoom().getId());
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

    private void applyProcessing(RoomCheckoutRequest request, String note) {
        request.setProcessedNote(note);
        request.setProcessedBy(currentUserService.getCurrentUser().getUsername());
        request.setProcessedAt(OffsetDateTime.now(ZoneOffset.UTC));
    }

    private void applyStudentSnapshot(RoomCheckoutRequest request, Student student) {
        request.setStudentId(student.getId());
        request.setStudentCode(student.getStudentCode());
        request.setStudentName(student.getFullName());
        request.setFaculty(student.getFaculty());
        request.setClassName(student.getCourse());
        request.setPhone(student.getPhone());
        request.setEmail(student.getEmail());
    }

    /** Cập nhật số liệu tổng hợp hoá đơn của sinh viên (không dùng tiền cọc nên các field cọc luôn 0). */
    private void refreshTotals(RoomCheckoutRequest request) {
        List<Bill> bills = billService.findAllForStudent(request.getStudentId());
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

    private RoomCheckoutRequestResponse toResponse(RoomCheckoutRequest request) {
        List<BillResponse> bills = billService.findAllForStudent(request.getStudentId()).stream()
                .map(BillResponse::from)
                .toList();
        List<RoomCheckoutAssetEvaluationResponse> assetEvaluations = assetEvaluationRepository
                .findByRoomCheckoutRequestId(request.getId())
                .stream()
                .map(evaluation -> RoomCheckoutAssetEvaluationResponse.from(
                        evaluation, attachmentService.resolveSummaries(evaluation.getEvidenceAttachmentIds())))
                .toList();
        return RoomCheckoutRequestResponse.from(
                request,
                attachmentService.resolveSummaries(request.getAttachmentIds()),
                attachmentService.resolveSummaries(request.getRefundProofAttachmentIds()),
                assetEvaluations,
                bills,
                recipientOf(request.getStudentId()));
    }

    private RoomCheckoutRequest findOrThrow(String id) {
        return requestRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy yêu cầu"));
    }

    private LocalDate today() {
        return LocalDate.now(VN_ZONE);
    }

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

    private CostResponsibility parseCostResponsibility(String value) {
        try {
            return CostResponsibility.fromWireValue(value);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "costResponsibility không hợp lệ");
        }
    }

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
                    (root, query, cb) -> cb.equal(root.get("building").get("id"), buildingId));
        }
        if (roomId != null) {
            specification =
                    specification.and((root, query, cb) -> cb.equal(root.get("room").get("id"), roomId));
        }
        return specification;
    }

    private String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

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

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
    }
}
