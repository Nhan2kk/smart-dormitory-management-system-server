package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutExtraChargeItem;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout.RoomCheckoutRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInType;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.StudentStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Bill;
import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomCheckoutRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoomCheckoutRequestService {
    private final RoomCheckoutRequestRepository requestRepository;
    private final CurrentUserService currentUserService;
    private final ResidencyRecordService residencyRecordService;
    private final AttachmentService attachmentService;
    private final BedRepository bedRepository;
    private final StudentRepository studentRepository;
    private final CheckInRecordRepository checkInRecordRepository;
    private final BillService billService;

    public RoomCheckoutRequestService(
            RoomCheckoutRequestRepository requestRepository,
            CurrentUserService currentUserService,
            ResidencyRecordService residencyRecordService,
            AttachmentService attachmentService,
            BedRepository bedRepository,
            StudentRepository studentRepository,
            CheckInRecordRepository checkInRecordRepository,
            BillService billService) {
        this.requestRepository = requestRepository;
        this.currentUserService = currentUserService;
        this.residencyRecordService = residencyRecordService;
        this.attachmentService = attachmentService;
        this.bedRepository = bedRepository;
        this.studentRepository = studentRepository;
        this.checkInRecordRepository = checkInRecordRepository;
        this.billService = billService;
    }

    @Transactional
    public RoomCheckoutRequestResponse create(RoomCheckoutRequestCreateRequest requestDto) {
        Student student = currentUserService.getCurrentStudent();
        attachmentService.validateExists(requestDto.attachmentIds());
        if (requestRepository.existsByStudentIdAndStatus(student.getId(), RoomCheckoutStatus.PENDING)) {
            throw new ApiException(HttpStatus.CONFLICT, "Bạn đã có 1 yêu cầu trả phòng đang chờ duyệt");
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
        return toResponse(requestRepository.save(request));
    }

    @Transactional(readOnly = true)
    public PageResponse<RoomCheckoutRequestResponse> getMine(int page, int size) {
        validatePage(page, size);
        String studentId = currentUserService.getCurrentStudent().getId();
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "submittedAt"));
        return PageResponse.from(requestRepository.findByStudentId(studentId, pageable).map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public RoomCheckoutRequestResponse getById(String id) {
        RoomCheckoutRequest request = findOrThrow(id);
        var user = currentUserService.getCurrentUser();
        if (!request.getStudentId().equals(user.getId())) {
            currentUserService.requireStaff();
        }
        return toResponse(request);
    }

    @Transactional(readOnly = true)
    public PageResponse<RoomCheckoutRequestResponse> search(
            int page, int size, String keyword, String status, String buildingId, String roomId) {
        currentUserService.requireStaff();
        validatePage(page, size);
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "submittedAt"));
        Specification<RoomCheckoutRequest> specification =
                buildSpecification(normalize(keyword), parseStatus(status), normalize(buildingId), normalize(roomId));
        return PageResponse.from(requestRepository.findAll(specification, pageable).map(this::toResponse));
    }

    @Transactional
    public RoomCheckoutRequestResponse approve(String id, RoomCheckoutProcessRequest processRequest) {
        currentUserService.requireStaff();
        RoomCheckoutRequest request = findOrThrow(id);
        if (request.getStatus() != RoomCheckoutStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Yêu cầu đã được xử lý trước đó");
        }
        String staffUsername = currentUserService.getCurrentUser().getUsername();
        if (processRequest != null && processRequest.extraCharges() != null) {
            for (RoomCheckoutExtraChargeItem item : processRequest.extraCharges()) {
                if (item.title() == null || item.title().isBlank()
                        || item.amount() == null || item.amount().signum() <= 0) {
                    throw new ApiException(
                            HttpStatus.BAD_REQUEST, "extraCharges cần title và amount > 0");
                }
                billService.createFromCheckoutSettlement(
                        request, item.title().trim(), item.relatedAsset(), item.amount(), staffUsername);
            }
        }
        settle(request);

        Bed bed = request.getBed();
        bed.setStatus(BedStatus.AVAILABLE);
        bed.setStudentId(null);
        bedRepository.save(bed);

        studentRepository.findById(request.getStudentId()).ifPresent(student -> {
            student.setRoomNumber(null);
            student.setStatus(StudentStatus.INACTIVE);
            student.setEndDate(request.getExpectedCheckoutDate());
            studentRepository.save(student);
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

        request.setStatus(RoomCheckoutStatus.APPROVED);
        applyProcessing(request, processRequest != null ? processRequest.note() : null);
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
        return toResponse(requestRepository.save(request));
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

    private void settle(RoomCheckoutRequest request) {
        BigDecimal depositAmount = checkInRecordRepository
                .findFirstByStudentIdAndCheckInTypeAndStatusOrderByCreatedAtDesc(
                        request.getStudentId(), CheckInType.REGISTRATION, CheckInStatus.COMPLETED)
                .map(record -> record.getDepositPaid() != null ? record.getDepositPaid() : BigDecimal.ZERO)
                .orElse(BigDecimal.ZERO);

        List<Bill> bills = billService.findAllForStudent(request.getStudentId());
        BigDecimal totalIncurredCost =
                billService.sumByStatuses(bills, EnumSet.of(BillStatus.PENDING, BillStatus.PAID, BillStatus.FAILED));
        BigDecimal totalPaidCost = billService.sumByStatuses(bills, EnumSet.of(BillStatus.PAID));
        BigDecimal outstandingDebt =
                billService.sumByStatuses(bills, EnumSet.of(BillStatus.PENDING, BillStatus.FAILED));

        request.setDepositAmount(depositAmount);
        request.setTotalIncurredCost(totalIncurredCost);
        request.setTotalPaidCost(totalPaidCost);
        request.setOutstandingDebt(outstandingDebt);
        request.setDepositRefundAmount(depositAmount.subtract(outstandingDebt).max(BigDecimal.ZERO));
        request.setRemainingDebtAfterDeposit(outstandingDebt.subtract(depositAmount).max(BigDecimal.ZERO));
        request.setSettledAt(OffsetDateTime.now(ZoneOffset.UTC));
    }

    private RoomCheckoutRequestResponse toResponse(RoomCheckoutRequest request) {
        List<BillResponse> bills = billService.findAllForStudent(request.getStudentId()).stream()
                .map(BillResponse::from)
                .toList();
        return RoomCheckoutRequestResponse.from(
                request, attachmentService.resolveSummaries(request.getAttachmentIds()), bills);
    }

    private RoomCheckoutRequest findOrThrow(String id) {
        return requestRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy yêu cầu"));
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
