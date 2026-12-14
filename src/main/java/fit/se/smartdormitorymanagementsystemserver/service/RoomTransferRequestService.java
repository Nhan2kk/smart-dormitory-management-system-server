package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetMaintenanceRecordRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.checkin.CheckInRoomTransferCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.RefundRecipientResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.AssetChecklistItemResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferAcceptRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferApproveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferAssetEvaluationResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferForceCompleteRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferInspectionRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferMarkRefundedRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferPricePreviewResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer.RoomTransferRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BillSourceType;
import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInType;
import fit.se.smartdormitorymanagementsystemserver.enums.CostResponsibility;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.enums.HandoverAssetStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.HandoverIssueType;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomTransferStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Asset;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferAssetEvaluation;
import fit.se.smartdormitorymanagementsystemserver.models.RoomTransferRequest;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.AssetRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomCheckoutRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTransferAssetEvaluationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTransferRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.service.refund.RefundEntry;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Yêu cầu chuyển phòng: tạo, xem giá chênh lệch, kiểm tra tài sản, duyệt/từ chối, tất toán và hoàn tất. */
@Service
public class RoomTransferRequestService {
    private final SnapshotLocationResolver locations;

    private final EntityReferenceResolver references;
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter VN_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RoomTransferRequestRepository requestRepository;
    private final RoomTransferAssetEvaluationRepository assetEvaluationRepository;
    private final CurrentUserService currentUserService;
    private final ResidencyRecordService residencyRecordService;
    private final AttachmentService attachmentService;
    private final BuildingRepository buildingRepository;
    private final FloorRepository floorRepository;
    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;
    private final StudentRepository studentRepository;
    private final AssetRepository assetRepository;
    private final AssetService assetService;
    private final BillService billService;
    private final CheckInRecordRepository checkInRecordRepository;
    private final CheckInRecordFactory checkInRecordFactory;
    private final StayBasisResolver stayBasisResolver;
    private final AssetChecklistBuilder assetChecklistBuilder;
    private final RefundProofSupport refundProofSupport;
    private final RoomCheckoutRequestRepository roomCheckoutRequestRepository;
    private final BusinessNotifier notifier;
    private final RefundRecordingSupport refundRecordingSupport;
    private final long settlementDeadlineDays;

    @Autowired
    private RoomUtilityService roomUtilities;

    @Autowired
    private DepartureCheckService departureChecks;

    /** Số ngày phải tất toán chênh lệch/đền bù sau khi duyệt chuyển phòng (app.room-transfer.settlement-deadline-days). */
    public long settlementDeadlineDays() {
        return settlementDeadlineDays;
    }

    /** Tạo dịch vụ yêu cầu chuyển phòng. */
    public RoomTransferRequestService(SnapshotLocationResolver locations, EntityReferenceResolver references,
            RoomTransferRequestRepository requestRepository,
            RoomTransferAssetEvaluationRepository assetEvaluationRepository,
            CurrentUserService currentUserService,
            ResidencyRecordService residencyRecordService,
            AttachmentService attachmentService,
            BuildingRepository buildingRepository,
            FloorRepository floorRepository,
            RoomRepository roomRepository,
            BedRepository bedRepository,
            StudentRepository studentRepository,
            AssetRepository assetRepository,
            AssetService assetService,
            BillService billService,
            CheckInRecordRepository checkInRecordRepository,
            CheckInRecordFactory checkInRecordFactory,
            StayBasisResolver stayBasisResolver,
            AssetChecklistBuilder assetChecklistBuilder,
            RefundProofSupport refundProofSupport,
            RoomCheckoutRequestRepository roomCheckoutRequestRepository,
            BusinessNotifier notifier,
            RefundRecordingSupport refundRecordingSupport,
            @Value("${app.room-transfer.settlement-deadline-days:3}") long settlementDeadlineDays) {
        this.locations = locations;
        this.references = references;
        this.requestRepository = requestRepository;
        this.assetEvaluationRepository = assetEvaluationRepository;
        this.currentUserService = currentUserService;
        this.residencyRecordService = residencyRecordService;
        this.attachmentService = attachmentService;
        this.buildingRepository = buildingRepository;
        this.floorRepository = floorRepository;
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
        this.studentRepository = studentRepository;
        this.assetRepository = assetRepository;
        this.assetService = assetService;
        this.billService = billService;
        this.checkInRecordRepository = checkInRecordRepository;
        this.checkInRecordFactory = checkInRecordFactory;
        this.stayBasisResolver = stayBasisResolver;
        this.assetChecklistBuilder = assetChecklistBuilder;
        this.refundProofSupport = refundProofSupport;
        this.roomCheckoutRequestRepository = roomCheckoutRequestRepository;
        this.notifier = notifier;
        this.refundRecordingSupport = refundRecordingSupport;
        this.settlementDeadlineDays = settlementDeadlineDays;
    }

    /** Sinh viên tạo yêu cầu chuyển phòng; thông báo BQL. */
    @Transactional
    public RoomTransferRequestResponse create(RoomTransferRequestCreateRequest requestDto) {
        Student student = currentUserService.getCurrentStudent();
        // Chưa kiểm tra tài sản phòng vừa nhận thì chưa được chuyển tiếp — nếu không, lần duyệt kế
        // tiếp sẽ đền bù cho hư hỏng mà sinh viên chưa từng có dịp ghi nhận. Đường chuyển sớm hợp lệ là
        // POST /student/check-in/{id}/room-transfer-request (createFromCheckIn — không qua đây).
        if (checkInRecordRepository.existsByRegistration_Student_IdAndCheckInTypeAndStatusAndLockedAtIsNull(
                student.getId(), CheckInType.ROOM_TRANSFER, CheckInStatus.PENDING)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Vui lòng hoàn tất nhận phòng ở phòng mới (kiểm tra tài sản) trước khi tạo yêu cầu chuyển phòng khác");
        }
        attachmentService.validateExists(requestDto.attachmentIds());
        RoomTransferRequest request = buildRequest(
                student,
                requestDto.desiredBuildingId(),
                requestDto.desiredFloorId(),
                requestDto.desiredRoomId(),
                requestDto.desiredBedId(),
                requestDto.reason(),
                requestDto.attachmentIds(),
                null,
                requestDto.priceDifferenceAcknowledged(),
                requestDto.preferredInspectionDate());
        RoomTransferRequest saved = requestRepository.save(request);
        notifySubmitted(saved, "Sinh viên đã gửi yêu cầu chuyển phòng.");
        return toResponse(saved);
    }

    /** Tạo yêu cầu chuyển phòng phát sinh khi nhận phòng. */
    @Transactional
    public RoomTransferRequestResponse createFromCheckIn(
            String checkInId, Student student, CheckInRoomTransferCreateRequest requestDto) {
        if (requestRepository.existsByOriginCheckInId(checkInId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "Biên bản nhận phòng này đã có yêu cầu chuyển phòng");
        }
        RoomTransferRequest request = buildRequest(
                student,
                requestDto.desiredBuildingId(),
                requestDto.desiredFloorId(),
                requestDto.desiredRoomId(),
                requestDto.desiredBedId(),
                requestDto.reason(),
                null,
                checkInId,
                requestDto.priceDifferenceAcknowledged(),
                requestDto.preferredInspectionDate());
        RoomTransferRequest saved = requestRepository.save(request);
        notifySubmitted(saved, "Sinh viên đã gửi yêu cầu chuyển phòng khi nhận phòng.");
        return toResponse(saved);
    }

    /** Thông báo gửi yêu cầu: BQL biết sinh viên đã xác nhận khoản chênh lệch (nếu có); sinh viên nhận lại xác nhận đã ghi nhận. */
    private void notifySubmitted(RoomTransferRequest saved, String staffContent) {
        BigDecimal difference = saved.getAcknowledgedPriceDifference();
        String differenceText = "";
        if (difference != null && difference.signum() > 0) {
            differenceText = " Sinh viên đã xác nhận sẽ thanh toán thêm " + difference.toPlainString() + "đ tiền chênh lệch phòng.";
        } else if (difference != null && difference.signum() < 0) {
            differenceText = " Sinh viên đã xác nhận sẽ nhận hoàn " + difference.negate().toPlainString() + "đ tiền chênh lệch phòng.";
        }
        notifyStaff(saved, "SUBMITTED", "Yêu cầu chuyển phòng mới", staffContent + differenceText);
        if (differenceText.isEmpty()) {
            notifyStudent(saved, "SUBMITTED", "Đã gửi yêu cầu chuyển phòng",
                    "BQL sẽ tiếp nhận và hẹn ngày kiểm tra tài sản phòng hiện tại của bạn.", NotifyKind.INFO);
        } else {
            notifyStudent(saved, "PRICE_DIFFERENCE_ACKNOWLEDGED", "Đã ghi nhận xác nhận chênh lệch tiền phòng",
                    "Bạn đã xác nhận " + (difference.signum() > 0
                            ? "thanh toán thêm " + difference.toPlainString()
                            : "nhận hoàn " + difference.negate().toPlainString())
                            + "đ tiền chênh lệch phòng. Yêu cầu đang chờ BQL xử lý.",
                    NotifyKind.INFO);
        }
    }

    /** Dựng yêu cầu chuyển phòng (kiểm tra chỗ hiện tại, phòng đích, giới tính, yêu cầu trùng). */
    private RoomTransferRequest buildRequest(
            Student student,
            String desiredBuildingId,
            String desiredFloorId,
            String desiredRoomId,
            String desiredBedId,
            String reason,
            List<String> attachmentIds,
            String originCheckInId,
            Boolean priceDifferenceAcknowledged,
            LocalDate preferredInspectionDate) {
        if (roomCheckoutRequestRepository.existsActiveByStudent_Id(student.getId())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Bạn đang có yêu cầu trả phòng chưa hoàn tất, không thể tạo yêu cầu chuyển phòng");
        }
        if (requestRepository.existsByStudent_IdAndStatusIn(student.getId(), RoomTransferStatus.AWAITING_PROCESSING)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "Bạn đã có 1 yêu cầu chuyển phòng đang chờ xử lý");
        }
        validateInspectionDate(preferredInspectionDate);
        if (requestRepository.existsByStudent_IdAndStatus(student.getId(), RoomTransferStatus.AWAITING_SETTLEMENT)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Bạn đang có 1 yêu cầu chuyển phòng chờ tất toán, vui lòng hoàn tất trước khi tạo yêu cầu mới");
        }

        Building desiredBuilding = buildingRepository
                .findById(desiredBuildingId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy tòa mong muốn"));
        Floor desiredFloor = null;
        if (desiredFloorId != null && !desiredFloorId.isBlank()) {
            desiredFloor = floorRepository
                    .findById(desiredFloorId)
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy tầng mong muốn"));
        }
        Room desiredRoom = roomRepository
                .findById(desiredRoomId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy phòng mong muốn"));
        if (!desiredRoom.getBuilding().getId().equals(desiredBuilding.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Phòng mong muốn không thuộc tòa đã chọn");
        }
        Bed desiredBed = bedRepository
                .findById(desiredBedId)
                .filter(bed -> bed.getRoom().getId().equals(desiredRoom.getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy giường mong muốn"));
        if (desiredBed.getStatus() != BedStatus.AVAILABLE) {
            throw new ApiException(HttpStatus.CONFLICT, "Giường mong muốn hiện không còn trống");
        }
        // Tầng đã phân khu nam/nữ: chỉ chuyển tới tầng đúng giới tính của sinh viên.
        Gender floorGender = desiredRoom.getFloor() != null ? desiredRoom.getFloor().getGender() : null;
        if (floorGender != null && floorGender != Gender.parse(student.getGender())) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    desiredRoom.getFloor().getName() + " của " + desiredBuilding.getName() + " chỉ dành cho sinh viên "
                            + (floorGender == Gender.MALE ? "nam" : "nữ"),
                    "GENDER_MISMATCH", null);
        }

        ResidencyRecord current = residencyRecordService
                .findCurrent(student.getId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST, "Sinh viên chưa có nơi ở hiện tại để yêu cầu chuyển phòng"));

        departureChecks.requireReady(student.getId(), current.getRoom().getId());

        // Khoản chênh lệch tiền phòng khác 0 → sinh viên phải xác nhận sẽ thanh toán/nhận trước khi gửi yêu cầu.
        BigDecimal priceDifference =
                calculatePriceDifference(student.getId(), current.getRoom(), desiredRoom);
        boolean acknowledged = Boolean.TRUE.equals(priceDifferenceAcknowledged);
        if (priceDifference.signum() != 0 && !acknowledged) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    (priceDifference.signum() > 0
                            ? "Vui lòng xác nhận sẽ thanh toán thêm " + priceDifference.toPlainString()
                            : "Vui lòng xác nhận sẽ nhận hoàn " + priceDifference.negate().toPlainString())
                            + "đ tiền chênh lệch phòng trước khi gửi yêu cầu",
                    "PRICE_DIFFERENCE_NOT_ACKNOWLEDGED",
                    null);
        }

        RoomTransferRequest request = new RoomTransferRequest();
        if (priceDifference.signum() != 0) {
            request.setPriceDifferenceAcknowledged(true);
            request.setPriceDifferenceAcknowledgedAt(OffsetDateTime.now(ZoneOffset.UTC));
            request.setAcknowledgedPriceDifference(priceDifference);
        }
        request.setOriginCheckIn(references.checkInRecord(originCheckInId));
        request.setPreferredInspectionDate(preferredInspectionDate);
        applyStudentSnapshot(request, student);
        request.setCurrentBuilding(locations.building(current.getLocationSnapshot()));
        request.setCurrentFloor(locations.floor(current.getLocationSnapshot()));

        request.setCurrentBed(current.getBed());
        request.setDesiredBuilding(desiredBuilding);
        request.setDesiredFloor(desiredFloor);

        request.setDesiredBed(desiredBed);
        request.setReason(reason.trim());
        if (attachmentIds != null) {
            request.getAttachmentIds().addAll(attachmentIds);
        }
        return request;
    }

    /** Yêu cầu chuyển phòng của sinh viên. */
    @Transactional
    public PageResponse<RoomTransferRequestResponse> getMine(int page, int size) {
        validatePage(page, size);
        String studentId = currentUserService.getCurrentStudent().getId();
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "submittedAt"));
        return toPageResponse(requestRepository.findByStudent_Id(studentId, pageable).map(this::syncSettlement));
    }

    /** Chi tiết yêu cầu; sinh viên chỉ xem yêu cầu của mình. */
    @Transactional
    public RoomTransferRequestResponse getById(String id) {
        RoomTransferRequest request = findOrThrow(id);
        var user = currentUserService.getCurrentUser();
        currentUserService.requireOwnerOrStaff(user, request.studentId(), "Không tìm thấy yêu cầu");
        return toResponse(syncSettlement(request));
    }

    /** Xem trước chênh lệch tiền phòng khi yêu cầu chưa duyệt (pending/inspection_scheduled/inspected) — tính tạm bằng đúng công thức
     * dùng lúc duyệt, KHÔNG lưu, KHÔNG tạo Bill. Yêu cầu đã qua duyệt thì số liệu chính thức đã có
     * sẵn trong response GET thường (priceDifferenceAmount/refundAmount) — không cần preview nữa. */
    @Transactional(readOnly = true)
    public RoomTransferPricePreviewResponse previewPriceDifference(String id) {
        RoomTransferRequest request = findOrThrow(id);
        var user = currentUserService.getCurrentUser();
        currentUserService.requireOwnerOrStaff(user, request.studentId(), "Không tìm thấy yêu cầu");
        if (!RoomTransferStatus.AWAITING_PROCESSING.contains(request.getStatus())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Yêu cầu đã được xử lý — xem chênh lệch chính thức qua chi tiết yêu cầu");
        }
        return toPricePreviewResponse(
                calculatePriceBreakdown(request.studentId(), request.getCurrentRoom(), request.getDesiredRoom()),
                recipientOf(request.studentId()));
    }

    /** Thông tin nhận hoàn trả của sinh viên. */
    private RefundRecipientResponse recipientOf(String studentId) {
        return studentRepository.findById(studentId).map(RefundRecipientResponse::from).orElse(null);
    }

    /** Xem trước chênh lệch tiền phòng TRƯỚC KHI tạo yêu cầu chuyển phòng — chỉ cần chọn phòng
     * đích, chưa cần tạo `RoomTransferRequest` nào. Dùng chung đúng công thức với
     * `previewPriceDifference`/`approve`, KHÔNG lưu, KHÔNG tạo Bill. */
    @Transactional(readOnly = true)
    public RoomTransferPricePreviewResponse previewPriceDifferenceByRoom(String desiredRoomId) {
        Student student = currentUserService.getCurrentStudent();
        ResidencyRecord current = residencyRecordService
                .findCurrent(student.getId())
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST, "Sinh viên chưa có nơi ở hiện tại để so sánh giá"));
        Room desiredRoom = roomRepository
                .findById(desiredRoomId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy phòng mong muốn"));
        return toPricePreviewResponse(
                calculatePriceBreakdown(student.getId(), current.getRoom(), desiredRoom),
                RefundRecipientResponse.from(student));
    }

    /** Giá chênh lệch khi chuyển phòng trả về. */
    private RoomTransferPricePreviewResponse toPricePreviewResponse(
            PriceBreakdown breakdown, RefundRecipientResponse recipient) {
        BigDecimal amount = breakdown.amount();
        return new RoomTransferPricePreviewResponse(
                amount.signum() > 0 ? amount : null,
                amount.signum() < 0 ? amount.negate() : null,
                breakdown.oldMonthlyPrice(),
                breakdown.newMonthlyPrice(),
                breakdown.monthlyDifference(),
                breakdown.remainingMonths(),
                breakdown.totalMonths(),
                recipient);
    }

    /** Tìm yêu cầu cho BQL theo từ khóa, trạng thái, tòa, khoảng ngày. */
    @Transactional
    public PageResponse<RoomTransferRequestResponse> search(
            int page,
            int size,
            String keyword,
            String status,
            String currentBuildingId,
            String desiredBuildingId,
            String fromDate,
            String toDate,
            String sortBy,
            String sortDirection) {
        currentUserService.requireStaff();
        validatePage(page, size);
        var pageable = PageRequest.of(page, size);
        Specification<RoomTransferRequest> specification = buildSpecification(
                normalize(keyword),
                parseStatus(status),
                normalize(currentBuildingId),
                normalize(desiredBuildingId));
        specification = applyDateRange(specification, fromDate, toDate);
        specification = specification.and(order(sortBy, sortDirection));
        return toPageResponse(requestRepository.findAll(specification, pageable).map(this::syncSettlement));
    }

    /** Thứ tự danh sách: mặc định và cột trạng thái theo mức ưu tiên xử lý; cột khác theo trường dữ liệu. */
    private static Specification<RoomTransferRequest> order(String sortBy, String sortDirection) {
        RoomTransferStatus[] priority = {
            RoomTransferStatus.PENDING, RoomTransferStatus.INSPECTION_SCHEDULED, RoomTransferStatus.INSPECTED,
            RoomTransferStatus.AWAITING_SETTLEMENT, RoomTransferStatus.APPROVED, RoomTransferStatus.EXPIRED,
            RoomTransferStatus.REJECTED
        };
        if (sortBy == null || sortBy.isBlank()) return RequestStatusOrder.byPriority(priority);
        if (sortBy.equals("status")) {
            return RequestStatusOrder.byRank("status", RequestStatusOrder.isDescending(sortDirection), priority);
        }
        return RequestStatusOrder.byColumn(sortBy, sortDirection, Map.of(
                "requestId", "id",
                "student", "studentCode",
                "currentRoom", "currentBed.room.code",
                "desiredRoom", "desiredBed.room.code",
                "submittedAt", "submittedAt"));
    }

    /** Danh sách tài sản phòng hiện tại để kiểm tra khi chuyển. */
    @Transactional(readOnly = true)
    public List<AssetChecklistItemResponse> getAssetChecklist(String id) {
        currentUserService.requireStaff();
        RoomTransferRequest request = findOrThrow(id);
        if (request.getCurrentRoom() == null) {
            return List.of();
        }
        return assetChecklistBuilder.build(request.studentId(), request.getCurrentRoom().getId());
    }

    /** Bước 1 của BQL: tiếp nhận yêu cầu và chốt ngày kiểm tra tài sản phòng cũ (có thể giữ nguyên ngày sinh viên
     * đề xuất). Ngày kiểm tra được gửi lại cho sinh viên. */
    @Transactional
    public RoomTransferRequestResponse accept(String id, RoomTransferAcceptRequest acceptRequest) {
        currentUserService.requireStaff();
        RoomTransferRequest request = findOrThrow(id);
        if (request.getStatus() != RoomTransferStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Yêu cầu đã được xử lý trước đó");
        }
        validateInspectionDate(acceptRequest.inspectionDate());
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        request.setInspectionDate(acceptRequest.inspectionDate());
        request.setInspectionScheduledBy(currentUserService.getCurrentUser().getUsername());
        request.setInspectionScheduledAt(now);
        request.setStatus(RoomTransferStatus.INSPECTION_SCHEDULED);
        if (acceptRequest.note() != null && !acceptRequest.note().isBlank()) {
            request.setProcessedNote(acceptRequest.note().trim());
        }
        RoomTransferRequest saved = requestRepository.save(request);
        notifyStudent(saved, "INSPECTION_SCHEDULED", "BQL đã hẹn ngày kiểm tra phòng",
                "BQL sẽ kiểm tra tài sản phòng hiện tại của bạn vào ngày "
                        + acceptRequest.inspectionDate().format(VN_DATE)
                        + " trước khi xét duyệt chuyển phòng. Vui lòng có mặt để bàn giao.",
                NotifyKind.INFO);
        return toResponse(saved);
    }

    /** Bước 2 của BQL: kiểm tra tài sản phòng cũ — ghi nhận hư hao và chi phí đền bù (sinh viên chịu). Hoá đơn đền
     * bù chỉ được lập khi duyệt (approve) để yêu cầu bị từ chối không để lại hoá đơn. */
    @Transactional
    public RoomTransferRequestResponse inspect(String id, RoomTransferInspectionRequest inspectionRequest) {
        currentUserService.requireStaff();
        RoomTransferRequest request = findOrThrow(id);
        if (request.getStatus() != RoomTransferStatus.INSPECTION_SCHEDULED) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "Chỉ kiểm tra tài sản cho yêu cầu đã được tiếp nhận và chưa kiểm tra");
        }
        String staffUsername = currentUserService.getCurrentUser().getUsername();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        BigDecimal compensationTotal = inspectAssets(
                request, inspectionRequest != null ? inspectionRequest.assetEvaluations() : null, staffUsername, now);
        request.setAssetInspectionCompletedAt(now);
        request.setInspectionCompletedBy(staffUsername);
        request.setCompensationAmount(compensationTotal.signum() > 0 ? compensationTotal : null);
        request.setStatus(RoomTransferStatus.INSPECTED);
        if (inspectionRequest != null && inspectionRequest.note() != null && !inspectionRequest.note().isBlank()) {
            request.setProcessedNote(inspectionRequest.note().trim());
        }
        RoomTransferRequest saved = requestRepository.save(request);
        notifyStudent(saved, "INSPECTED", "BQL đã kiểm tra tài sản phòng",
                compensationTotal.signum() > 0
                        ? "BQL đã kiểm tra tài sản phòng hiện tại, ghi nhận khoản đền bù "
                                + compensationTotal.toPlainString() + "đ. Yêu cầu đang chờ BQL duyệt."
                        : "BQL đã kiểm tra tài sản phòng hiện tại, không ghi nhận hư hao. Yêu cầu đang chờ BQL duyệt.",
                NotifyKind.INFO);
        notifyStaff(saved, "INSPECTED", "Yêu cầu chuyển phòng sẵn sàng duyệt",
                "Đã kiểm tra tài sản phòng cũ, có thể phê duyệt yêu cầu chuyển phòng.");
        return toResponse(saved);
    }

    /** Bước 3 của BQL: duyệt yêu cầu đã kiểm tra tài sản — tính chênh lệch giá, phát sinh hoá đơn tất toán (chênh lệch
     * + đền bù đã ghi nhận lúc kiểm tra). Nếu không phát sinh khoản nào thì hoàn tất ngay (đổi giường); nếu có, giữ
     * nguyên phòng cũ, chỉ giữ chỗ (RESERVED) giường đích cho tới khi tất toán xong hoặc hết hạn. */
    @Transactional
    public RoomTransferRequestResponse approve(String id, RoomTransferApproveRequest processRequest) {
        currentUserService.requireStaff();
        RoomTransferRequest request = findOrThrow(id);
        roomUtilities.assertDeparture(request.getCurrentRoom().getId(), request.studentId());
        if (request.getStatus() != RoomTransferStatus.INSPECTED) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    RoomTransferStatus.AWAITING_PROCESSING.contains(request.getStatus())
                            ? "Cần kiểm tra tài sản phòng cũ trước khi duyệt yêu cầu chuyển phòng"
                            : "Yêu cầu đã được xử lý trước đó");
        }
        Bed desiredBed = request.getDesiredBed();
        if (desiredBed.getStatus() != BedStatus.AVAILABLE) {
            throw new ApiException(HttpStatus.CONFLICT, "Giường mong muốn hiện không còn trống");
        }

        String staffUsername = currentUserService.getCurrentUser().getUsername();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        // Chênh lệch giá phòng — dương nghĩa là phòng mới đắt hơn (SV phải nộp thêm), âm nghĩa là
        // phòng mới rẻ hơn (KTX phải hoàn trả lại phần chênh lệch cho SV).
        BigDecimal priceDifference =
                calculatePriceDifference(request.studentId(), request.getCurrentRoom(), request.getDesiredRoom());

        // Có chênh lệch giá thì sinh viên phải đã xác nhận sẽ thanh toán/nhận mới được duyệt (các bước tiếp theo).
        if (priceDifference.signum() != 0 && !request.isPriceDifferenceAcknowledged()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Sinh viên chưa xác nhận khoản chênh lệch tiền phòng nên chưa thể duyệt yêu cầu",
                    "PRICE_DIFFERENCE_NOT_ACKNOWLEDGED",
                    null);
        }

        // Có khoản hoàn trả thì BẮT BUỘC chứng từ đã hoàn trả mới được duyệt. Kiểm tra TRƯỚC mọi thao tác
        // ghi (kiểm tra tài sản, tạo hoá đơn) để lỗi không để lại dữ liệu rác.
        List<String> refundProofIds = List.of();
        if (priceDifference.signum() < 0) {
            boolean refunded = processRequest != null && Boolean.TRUE.equals(processRequest.refunded());
            refundProofIds = processRequest != null ? processRequest.refundProofAttachmentIds() : null;
            if (!refunded || refundProofIds == null || refundProofIds.isEmpty()) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "Yêu cầu có khoản hoàn trả " + priceDifference.negate().toPlainString()
                                + "đ — cần đính kèm chứng từ đã hoàn trả để phê duyệt");
            }
            refundProofSupport.validateProofs(refundProofIds);
            refundProofSupport.validateNote(processRequest.refundNote());
        }

        // Đền bù đã được ghi nhận ở bước kiểm tra tài sản (inspect).
        BigDecimal compensationTotal =
                request.getCompensationAmount() != null ? request.getCompensationAmount() : BigDecimal.ZERO;

        OffsetDateTime dueAt = now.plusDays(settlementDeadlineDays);
        boolean hasSettlement = false;
        if (priceDifference.signum() > 0) {
            request.setPriceDifferenceAmount(priceDifference);
            billService.createFromRoomTransferSettlement(
                    request,
                    "Chênh lệch tiền phòng chuyển sang phòng " + request.getDesiredRoom().getCode(),
                    null,
                    priceDifference,
                    dueAt,
                    staffUsername);
            hasSettlement = true;
        } else if (priceDifference.signum() < 0) {
            // Duyệt đồng thời là xác nhận đã hoàn trả (đã có chứng từ ở trên) — không còn nhánh "hoàn trả sau".
            request.setRefundAmount(priceDifference.negate());
            request.getRefundProofAttachmentIds().addAll(refundProofIds);
            request.setRefundConfirmed(true);
            request.setRefundConfirmedBy(staffUsername);
            request.setRefundConfirmedAt(now);
            refundRecordingSupport.record(RefundEntry.forTransfer(
                    request,
                    priceDifference.negate(),
                    refundProofIds,
                    processRequest != null ? processRequest.refundNote() : null,
                    currentUserService.getCurrentUser(),
                    now));
        }
        if (compensationTotal.signum() > 0) {
            billService.createFromRoomTransferSettlement(
                    request,
                    "Đền bù tài sản hư hao khi chuyển phòng",
                    null,
                    compensationTotal,
                    dueAt,
                    staffUsername);
            hasSettlement = true;
        }

        applyProcessing(request, processRequest != null ? processRequest.note() : null);
        if (priceDifference.signum() < 0) {
            appendRefundNote(request, processRequest.refundNote());
        }

        if (!hasSettlement) {
            completeTransfer(request, now);
            request.setStatus(RoomTransferStatus.APPROVED);
            request.setSettledAt(now);
        } else {
            request.setSettlementRequired(hasSettlement);
            request.setSettlementDueAt(hasSettlement ? dueAt : null);
            request.setStatus(RoomTransferStatus.AWAITING_SETTLEMENT);
            desiredBed.setStatus(BedStatus.RESERVED);
            bedRepository.save(desiredBed);
        }
        notifyStudent(request, request.getStatus().name(), "Yêu cầu chuyển phòng đã được xử lý",
                request.getStatus() == RoomTransferStatus.APPROVED
                        ? "Yêu cầu đã được duyệt. Vui lòng hoàn tất nhận phòng mới."
                        : "Yêu cầu đang chờ tất toán. Vui lòng kiểm tra các khoản cần thanh toán hoặc hoàn trả.",
                NotifyKind.INFO);
        return toResponse(requestRepository.save(request));
    }

    /** BQL xác nhận đã hoàn trả xong khoản chênh lệch giá (dành cho yêu cầu cũ đang chờ hoàn trả) — bắt buộc
     * đính kèm chứng từ đã hoàn trả. Nếu đây là điều kiện tài chính cuối cùng còn thiếu, hoàn tất chuyển
     * phòng ngay. */
    @Transactional
    public RoomTransferRequestResponse markRefunded(String id, RoomTransferMarkRefundedRequest processRequest) {
        currentUserService.requireStaff();
        RoomTransferRequest request = findOrThrow(id);
        if (request.getStatus() != RoomTransferStatus.AWAITING_SETTLEMENT) {
            throw new ApiException(HttpStatus.CONFLICT, "Yêu cầu không ở trạng thái chờ tất toán");
        }
        if (request.getRefundAmount() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Yêu cầu này không có khoản hoàn trả nào");
        }
        if (request.isRefundConfirmed()) {
            throw new ApiException(HttpStatus.CONFLICT, "Khoản hoàn trả đã được xác nhận trước đó");
        }
        List<String> proofIds = processRequest != null ? processRequest.proofAttachmentIds() : null;
        if (proofIds == null || proofIds.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cần đính kèm chứng từ đã hoàn trả");
        }
        refundProofSupport.validateProofs(proofIds);
        request.getRefundProofAttachmentIds().addAll(proofIds);
        request.setRefundConfirmed(true);
        User actor = currentUserService.getCurrentUser();
        OffsetDateTime refundedAt = OffsetDateTime.now(ZoneOffset.UTC);
        request.setRefundConfirmedBy(actor.getUsername());
        request.setRefundConfirmedAt(refundedAt);
        appendRefundNote(request, processRequest.note());
        refundRecordingSupport.record(RefundEntry.forTransfer(
                request, request.getRefundAmount(), proofIds, processRequest.note(), actor, refundedAt));
        RoomTransferRequest saved = requestRepository.save(request);
        notifyStudent(saved, "REFUNDED", "Đã hoàn trả tiền chênh lệch chuyển phòng",
                "BQL đã hoàn trả khoản chênh lệch tiền phòng cho bạn.", NotifyKind.SUCCESS);
        return toResponse(syncSettlement(saved));
    }

    /** Nối ghi chú hoàn trả vào ghi chú xử lý. */
    private void appendRefundNote(RoomTransferRequest request, String refundNote) {
        request.setProcessedNote(refundProofSupport.appendNote(request.getProcessedNote(), refundNote));
    }

    /** Từ chối yêu cầu đang chờ; trả giường giữ, thông báo, ghi nhật ký. */
    @Transactional
    public RoomTransferRequestResponse reject(String id, RoomTransferProcessRequest processRequest) {
        currentUserService.requireStaff();
        RoomTransferRequest request = findOrThrow(id);
        if (!RoomTransferStatus.AWAITING_PROCESSING.contains(request.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Yêu cầu đã được xử lý trước đó");
        }
        request.setStatus(RoomTransferStatus.REJECTED);
        applyProcessing(request, processRequest != null ? processRequest.note() : null);
        notifyStudent(request, "REJECTED", "Yêu cầu chuyển phòng bị từ chối",
                "Lý do: " + request.getProcessedNote(), NotifyKind.WARNING);
        return toResponse(requestRepository.save(request));
    }

    /** BQL xác nhận sinh viên đã chuyển sang phòng mới ngoài quy trình (thực tế đã dọn đi) dù hoá
     * đơn tất toán chưa thanh toán hoặc đã quá hạn — đổi giường thật ngay, nợ tất toán vẫn giữ
     * nguyên trên hệ thống để cấn trừ ở lần trả phòng cuối kỳ. */
    @Transactional
    public RoomTransferRequestResponse forceComplete(String id, RoomTransferForceCompleteRequest processRequest) {
        currentUserService.requireStaff();
        RoomTransferRequest request = findOrThrow(id);
        roomUtilities.assertDeparture(request.getCurrentRoom().getId(), request.studentId());
        if (request.getStatus() != RoomTransferStatus.AWAITING_SETTLEMENT
                && request.getStatus() != RoomTransferStatus.EXPIRED) {
            throw new ApiException(
                    HttpStatus.CONFLICT, "Chỉ áp dụng cho yêu cầu đang chờ tất toán hoặc đã hết hạn tất toán");
        }
        if (processRequest == null || processRequest.reason() == null || processRequest.reason().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Vui lòng nhập lý do xác nhận hoàn tất ngoài quy trình");
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        completeTransfer(request, now);
        request.setStatus(RoomTransferStatus.APPROVED);
        request.setForcedCompletionNote(processRequest.reason().trim());
        request.setForcedCompletionBy(currentUserService.getCurrentUser().getUsername());
        request.setForcedCompletionAt(now);
        notifyStudent(request, "APPROVED", "Chuyển phòng đã hoàn tất",
                "Yêu cầu chuyển phòng đã được hoàn tất. Vui lòng hoàn tất nhận phòng mới.", NotifyKind.SUCCESS);
        return toResponse(requestRepository.save(request));
    }

    /** Được gọi sau khi sinh viên thanh toán 1 hoá đơn — nếu hoá đơn đó thuộc 1 yêu cầu chuyển
     * phòng đang chờ tất toán và tất cả hoá đơn liên quan đã PAID, hoàn tất chuyển phòng ngay. */
    @Transactional
    public void syncSettlementAfterPayment(String roomTransferRequestId) {
        requestRepository.findById(roomTransferRequestId).ifPresent(this::syncSettlement);
    }

    /** Định kỳ đồng bộ các yêu cầu quá hạn tất toán. */
    @Scheduled(fixedDelayString = "${app.room-transfer.expiry-scan-ms:60000}")
    @Transactional
    public void expireDueTransfers() {
        requestRepository.findByStatusAndSettlementDueAtBefore(
                RoomTransferStatus.AWAITING_SETTLEMENT, OffsetDateTime.now(ZoneOffset.UTC), PageRequest.of(0, 100))
                .forEach(this::syncSettlement);
    }

    /** Yêu cầu chờ tất toán: đã tất toán xong thì hoàn tất chuyển phòng, quá hạn thì hủy. */
    private RoomTransferRequest syncSettlement(RoomTransferRequest request) {
        if (request.getStatus() != RoomTransferStatus.AWAITING_SETTLEMENT) {
            return request;
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (isFinanciallyClear(request) && !roomUtilities.canDepart(request.getCurrentRoom().getId(),request.studentId())) return request;
        if (isFinanciallyClear(request) && roomUtilities.canDepart(request.getCurrentRoom().getId(),request.studentId())) {
            completeTransfer(request, now);
            request.setStatus(RoomTransferStatus.APPROVED);
            request.setSettledAt(now);
            notifyStudent(request, "APPROVED", "Chuyển phòng đã hoàn tất",
                    "Các khoản tất toán đã hoàn thành. Vui lòng hoàn tất nhận phòng mới.", NotifyKind.SUCCESS);
            notifyStaff(request, "SETTLED", "Chuyển phòng đã hoàn tất",
                    "Sinh viên đã tất toán, chuyển phòng đã hoàn tất.");
            return requestRepository.save(request);
        }
        // Hạn tất toán chỉ áp dụng cho khoản SV phải nộp (có bill); khoản KTX phải hoàn trả không
        // có hạn (không thể "phạt" SV vì KTX chưa kịp hoàn tiền) — settlementDueAt vốn chỉ được set
        // khi hasSettlement = true, nên điều kiện dưới đây tự động không áp dụng cho case chỉ chờ
        // hoàn trả.
        if (request.getSettlementDueAt() != null && request.getSettlementDueAt().isBefore(now)) {
            Bed desiredBed = request.getDesiredBed();
            if (desiredBed.getStatus() == BedStatus.RESERVED) {
                desiredBed.setStatus(BedStatus.AVAILABLE);
                bedRepository.save(desiredBed);
            }
            request.setStatus(RoomTransferStatus.EXPIRED);
            request.setExpiredAt(now);
            notifyStudent(request, "EXPIRED", "Yêu cầu chuyển phòng hết hạn", "Hạn tất toán đã qua và giường dự kiến được giải phóng.", NotifyKind.WARNING);
            notifyStaff(request, "EXPIRED", "Yêu cầu chuyển phòng hết hạn",
                    "Sinh viên không tất toán đúng hạn, giường dự kiến đã được giải phóng.");
            return requestRepository.save(request);
        }
        return request;
    }

    /** Đã hết mọi ràng buộc tài chính chưa: mọi hoá đơn tất toán (nếu có) đã PAID, và khoản hoàn
     * trả (nếu có) đã được BQL xác nhận. Danh sách bill rỗng nghĩa là không có bill nào cần chờ
     * (allMatch trên stream rỗng luôn true) — đúng cho trường hợp chỉ chờ hoàn trả, không có bill. */
    private void notifyStudent(RoomTransferRequest request, String transition, String title,
            String content, NotifyKind kind) {
        notifier.student("ROOM_TRANSFER", request.getId(), transition, request.studentId(), title,
                content, kind, NotificationPriority.IMPORTANT, "/student/requests?kind=roomTransfer&id=" + request.getId());
    }

    /** Gửi thông báo về yêu cầu chuyển phòng cho nhân viên. */
    private void notifyStaff(RoomTransferRequest request, String transition, String title, String content) {
        notifier.staff("ROOM_TRANSFER", request.getId(), transition, title, content,
                NotifyKind.INFO, NotificationPriority.NORMAL,
                "/requests/room-transfers?id=" + request.getId());
    }

    /** Mọi hóa đơn của yêu cầu đã thanh toán và khoản hoàn (nếu có) đã xác nhận. */
    private boolean isFinanciallyClear(RoomTransferRequest request) {
        List<Bill> bills = billService.findAllBySource(BillSourceType.ROOM_TRANSFER_REQUEST, request.getId());
        boolean billsClear = bills.stream().allMatch(bill -> bill.getStatus() == BillStatus.PAID);
        boolean refundClear = request.getRefundAmount() == null || request.isRefundConfirmed();
        return billsClear && refundClear;
    }

    /** Đổi giường thật + cập nhật hồ sơ lưu trú — chỉ gọi khi thực sự hoàn tất (không cần tất toán,
     * đã tất toán xong, hoặc BQL xác nhận hoàn tất ngoài quy trình). */
    private void completeTransfer(RoomTransferRequest request, OffsetDateTime now) {
        roomUtilities.assertDeparture(request.getCurrentRoom().getId(), request.studentId());
        Bed oldBed = request.getCurrentBed();
        if (oldBed != null) {
            oldBed.setStatus(BedStatus.AVAILABLE);
            oldBed.setStudent(null);
            bedRepository.save(oldBed);
            roomUtilities.afterDeparture(request.getCurrentRoom().getId(),request.studentId());
        }
        Bed desiredBed = request.getDesiredBed();
        desiredBed.setStatus(BedStatus.OCCUPIED);
        desiredBed.setStudent(request.getStudent());
        bedRepository.save(desiredBed);

        studentRepository.findById(request.studentId()).ifPresent(student -> {
            StudentPlacement.moveTo(
                    student,
                    locations.building(request.getDesiredLocationSnapshot()),
                    locations.floor(request.getDesiredLocationSnapshot()),
                    request.getDesiredRoom(),
                    request.getDesiredBed());
            studentRepository.save(student);
        });

        residencyRecordService.recordRoomTransfer(
                request.studentId(),
                request.getId(),
                locations.building(request.getCurrentLocationSnapshot()),
                locations.floor(request.getCurrentLocationSnapshot()),
                request.getCurrentRoom(),
                request.getCurrentBed(),
                locations.building(request.getDesiredLocationSnapshot()),
                locations.floor(request.getDesiredLocationSnapshot()),
                request.getDesiredRoom(),
                request.getDesiredBed());

        // Phải sau recordRoomTransfer: sinh viên nhận phòng ở phòng mới, biên bản sinh 1 lần duy nhất
        // ở đây (completeTransfer là điểm duy nhất đổi giường thật).
        checkInRecordFactory.createForRoomTransfer(request);
    }

    /** Ngày kiểm tra (đề xuất hoặc BQL chốt) phải từ hôm nay (giờ Việt Nam) trở đi. */
    private void validateInspectionDate(LocalDate inspectionDate) {
        if (inspectionDate == null || inspectionDate.isBefore(LocalDate.now(VN_ZONE))) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Ngày kiểm tra phòng phải từ hôm nay trở đi",
                    "INSPECTION_DATE_INVALID",
                    null);
        }
    }

    /** Kiểm tra từng tài sản của phòng cũ — tài sản không được nhắc tới trong items mặc
     * định coi là "ok" (không hư hao). Trả về tổng chi phí đền bù mà sinh viên phải chịu
     * (costResponsibility = STUDENT). */
    private BigDecimal inspectAssets(
            RoomTransferRequest request,
            List<RoomTransferApproveRequest.AssetInspectionItem> items,
            String staffUsername,
            OffsetDateTime now) {
        if (request.getCurrentRoom() == null) {
            return BigDecimal.ZERO;
        }
        List<Asset> assets = assetRepository.findByRoom_Id(request.getCurrentRoom().getId());
        Map<String, RoomTransferApproveRequest.AssetInspectionItem> itemsByAssetId = new HashMap<>();
        if (items != null) {
            for (RoomTransferApproveRequest.AssetInspectionItem item : items) {
                if (item.assetId() != null) {
                    itemsByAssetId.put(item.assetId(), item);
                }
            }
        }

        BigDecimal compensationTotal = BigDecimal.ZERO;
        for (Asset asset : assets) {
            RoomTransferApproveRequest.AssetInspectionItem item = itemsByAssetId.get(asset.getId());
            RoomTransferAssetEvaluation evaluation = new RoomTransferAssetEvaluation();
            evaluation.setRoomTransferRequest(request);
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
                assetService.addMaintenanceRecord(
                        asset.getId(),
                        new AssetMaintenanceRecordRequest(now.toLocalDate(), evaluation.getNote(), costAmount, staffUsername));
            }
            assetEvaluationRepository.save(evaluation);
        }
        return compensationTotal;
    }

    /** Chênh lệch tiền phòng, prorate theo số tháng còn lại của kỳ đăng ký (đã đóng trọn kỳ lúc đăng ký —
     * Registration.totalAmount = Room.price x totalPeriod tháng):
     * <pre>
     * usedMonths      = số tháng đã ở từ stayStartDate của biên bản nhận phòng ĐĂNG KÝ (mọi status, vì sinh viên có thể
     *                   chuyển phòng trước khi submit nhận phòng) đến hôm nay theo StayPeriodCalculator: tháng nguyên +
     *                   phần lẻ &lt;= 15 ngày tính 0.5 tháng, &gt; 15 ngày tính 1 tháng; chặn trong [0, totalPeriod]
     * remainingMonths = totalPeriod - usedMonths (có thể lẻ 0.5)
     * amount          = (giá phòng mới - giá phòng cũ)/tháng x remainingMonths
     * </pre>
     * Dương = phòng mới đắt hơn (SV phải nộp thêm); âm = phòng mới rẻ hơn (KTX phải hoàn trả). Làm tròn HALF_UP về số
     * nguyên (đồng). Trả về 0 nếu thiếu dữ liệu để prorate (không có biên bản đăng ký), hết kỳ, hoặc 2 phòng cùng giá.
     * Nhận tham số rời (không phải entity) để tái sử dụng được cho cả preview trước khi tạo request. */
    private BigDecimal calculatePriceDifference(String studentId, Room oldRoom, Room newRoom) {
        return calculatePriceBreakdown(studentId, oldRoom, newRoom).amount();
    }

    /** Các thành phần của công thức prorate — `amount` là kết quả (dương = thu thêm, âm = hoàn trả),
     * phần còn lại để FE giải thích cách tính. `remainingMonths`/`totalMonths` null nếu không có dữ liệu
     * để prorate (khi đó amount = 0); giá phòng null nếu thiếu phòng. */
    private record PriceBreakdown(
            BigDecimal amount,
            BigDecimal oldMonthlyPrice,
            BigDecimal newMonthlyPrice,
            BigDecimal monthlyDifference,
            BigDecimal remainingMonths,
            BigDecimal totalMonths) {}

    /** Đơn theo kỳ lưu trú: tổng = N của kỳ, mốc = ngày bắt đầu kỳ, giá cũ = giá tháng đang áp dụng đã lưu. Đơn cũ
     * 6/12 tháng: mốc = ngày bắt đầu ở của biên bản đăng ký, giá cũ = giá tháng đã chốt lúc đăng ký. "Hôm nay" theo giờ
     * Việt Nam; ngày chuyển tính cho phòng mới (đã ở = Tính(mốc, hôm qua)). */
    private PriceBreakdown calculatePriceBreakdown(String studentId, Room oldRoom, Room newRoom) {
        if (oldRoom == null || newRoom == null) {
            return new PriceBreakdown(BigDecimal.ZERO, null, null, null, null, null);
        }
        var basis = stayBasisResolver.resolve(studentId);
        BigDecimal oldPrice = basis.map(StayBasisResolver.StayBasis::monthlyPrice)
                .orElse(oldRoom.getPrice() != null ? oldRoom.getPrice() : BigDecimal.ZERO);
        BigDecimal newPrice = newRoom.getPrice() != null ? newRoom.getPrice() : BigDecimal.ZERO;
        BigDecimal monthlyDifference = newPrice.subtract(oldPrice);

        // Không có dữ liệu để prorate (chưa có đơn đăng ký, thiếu kỳ hoặc ngày bắt đầu ở).
        PriceBreakdown noData = new PriceBreakdown(BigDecimal.ZERO, oldPrice, newPrice, monthlyDifference, null, null);
        return basis
                .filter(stay -> stay.totalMonths() != null && stay.totalMonths().signum() > 0)
                .map(stay -> {
                    BigDecimal usedMonths = StayPeriodCalculator.usedMonths(
                            stay.periodStart(), LocalDate.now(VN_ZONE), stay.totalMonths());
                    BigDecimal remainingMonths = StayPeriodCalculator.remainingMonths(usedMonths, stay.totalMonths());
                    // Chênh lệch = (giá mới - giá đang áp dụng) x số tháng còn lại, làm tròn HALF_UP về đồng.
                    BigDecimal amount = monthlyDifference.multiply(remainingMonths).setScale(0, RoundingMode.HALF_UP);
                    return new PriceBreakdown(
                            amount, oldPrice, newPrice, monthlyDifference, remainingMonths, stay.totalMonths());
                })
                .orElse(noData);
    }

    /** Ghi người xử lý, ghi chú và thời điểm xử lý. */
    private void applyProcessing(RoomTransferRequest request, String note) {
        request.setProcessedNote(note);
        request.recordProcessing(currentUserService.getCurrentUser());
        request.setProcessedAt(OffsetDateTime.now(ZoneOffset.UTC));
    }

    /** Chụp thông tin sinh viên vào yêu cầu. */
    private void applyStudentSnapshot(RoomTransferRequest request, Student student) {
        request.setStudent(student);
        request.setStudentCode(student.getStudentCode());
        request.setStudentName(student.getFullName());
        request.setFaculty(student.getFaculty());
        request.setClassName(student.getCourse());
        request.setPhone(student.getPhone());
        request.setEmail(student.getEmail());
    }

    /** Yêu cầu trả về (tự tìm biên bản nhận phòng sau chuyển). */
    private RoomTransferRequestResponse toResponse(RoomTransferRequest request) {
        return toResponse(request, checkInRecordRepository.findByRoomTransferRequestId(request.getId()).orElse(null));
    }

    /** Tra biên bản nhận phòng cho cả trang bằng 1 query (tránh N+1, size tối đa 100). */
    private PageResponse<RoomTransferRequestResponse> toPageResponse(Page<RoomTransferRequest> page) {
        locations.prefetch(page.getContent().stream().flatMap(request -> java.util.stream.Stream.of(
                request.getCurrentLocationSnapshot(), request.getDesiredLocationSnapshot())).toList());
        Collection<String> ids = page.getContent().stream().map(RoomTransferRequest::getId).toList();
        Map<String, CheckInRecord> checkInsByRequestId = ids.isEmpty()
                ? Map.of()
                : checkInRecordRepository.findByRoomTransferRequestIdIn(ids).stream()
                        .collect(Collectors.toMap(
                                CheckInRecord::roomTransferRequestId, checkIn -> checkIn, (x, y) -> x));
        return PageResponse.from(page.map(request -> toResponse(request, checkInsByRequestId.get(request.getId()))));
    }

    /** Yêu cầu trả về kèm hóa đơn, tài sản, chứng từ và biên bản nhận phòng sau chuyển. */
    private RoomTransferRequestResponse toResponse(RoomTransferRequest request, CheckInRecord postTransferCheckIn) {
        List<RoomTransferAssetEvaluationResponse> assetEvaluations = assetEvaluationRepository
                .findByRoomTransferRequestId(request.getId())
                .stream()
                .map(evaluation -> RoomTransferAssetEvaluationResponse.from(
                        evaluation, attachmentService.resolveSummaries(evaluation.getEvidenceAttachmentIds())))
                .toList();
        List<BillResponse> settlementBills = billService
                .findAllBySource(BillSourceType.ROOM_TRANSFER_REQUEST, request.getId())
                .stream()
                .map(BillResponse::from)
                .toList();
        return RoomTransferRequestResponse.from(locations,
                request,
                attachmentService.resolveSummaries(request.getAttachmentIds()),
                attachmentService.resolveSummaries(request.getRefundProofAttachmentIds()),
                assetEvaluations,
                settlementBills,
                postTransferCheckIn,
                recipientOf(request.studentId()));
    }

    /** Yêu cầu theo id; không thấy thì 404. */
    private RoomTransferRequest findOrThrow(String id) {
        return requestRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy yêu cầu"));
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

    /** Điều kiện tìm yêu cầu theo từ khóa, trạng thái, tòa. */
    private Specification<RoomTransferRequest> buildSpecification(
            String keyword, RoomTransferStatus status, String currentBuildingId, String desiredBuildingId) {
        Specification<RoomTransferRequest> specification = (root, query, cb) -> cb.conjunction();
        if (keyword != null) {
            String pattern = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
            specification = specification.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("studentName")), pattern),
                    cb.like(cb.lower(root.get("studentCode")), pattern)));
        }
        if (status != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (currentBuildingId != null) {
            specification = specification.and(
                    (root, query, cb) -> cb.equal(root.get("currentLocationSnapshot").get("buildingId"), currentBuildingId));
        }
        if (desiredBuildingId != null) {
            specification = specification.and(
                    (root, query, cb) -> cb.equal(root.get("desiredLocationSnapshot").get("buildingId"), desiredBuildingId));
        }
        return specification;
    }

    /** Thêm điều kiện khoảng ngày tạo (giờ Việt Nam). */
    private Specification<RoomTransferRequest> applyDateRange(
            Specification<RoomTransferRequest> specification, String fromDate, String toDate) {
        try {
            if (fromDate != null && !fromDate.isBlank()) {
                LocalDate from = LocalDate.parse(fromDate.trim());
                OffsetDateTime start = from.atStartOfDay(ZoneOffset.UTC).toOffsetDateTime();
                specification = specification.and(
                        (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("submittedAt"), start));
            }
            if (toDate != null && !toDate.isBlank()) {
                LocalDate to = LocalDate.parse(toDate.trim());
                OffsetDateTime end = to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime();
                specification = specification.and(
                        (root, query, cb) -> cb.lessThan(root.get("submittedAt"), end));
            }
        } catch (DateTimeParseException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "fromDate/toDate phải theo định dạng yyyy-MM-dd");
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
    private RoomTransferStatus parseStatus(String value) {
        if (value == null || value.isBlank() || value.equalsIgnoreCase("all")) {
            return null;
        }
        try {
            return RoomTransferStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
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
