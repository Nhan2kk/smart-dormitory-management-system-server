package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.asset.AssetMaintenanceRecordRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.StudentFeedbackHistoryItemResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceConfirmRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceProcessRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceRepairRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceRequestCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.supportmaintenance.SupportMaintenanceRequestResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.CostResponsibility;
import fit.se.smartdormitorymanagementsystemserver.enums.IssueLocation;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenanceIssueType;
import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenancePriority;
import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenanceSource;
import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenanceStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Asset;
import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceFeedback;
import fit.se.smartdormitorymanagementsystemserver.models.SupportMaintenanceRequest;
import fit.se.smartdormitorymanagementsystemserver.repository.SupportMaintenanceFeedbackRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.SupportMaintenanceRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.service.stayterm.StayTermFilterService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Yêu cầu hỗ trợ sửa chữa: tạo, tiếp nhận, từ chối, báo đã sửa, sinh viên xác nhận và tự xác nhận. */
@Service
public class SupportMaintenanceRequestService {
    private final SnapshotLocationResolver locations;

    private final SupportMaintenanceRequestRepository requestRepository;
    private final CurrentUserService currentUserService;
    private final ResidencyRecordService residencyRecordService;
    private final AttachmentService attachmentService;
    private final AssetService assetService;
    private final BillService billService;
    private final SupportMaintenanceFeedbackRepository feedbackRepository;
    private final BusinessNotifier notifier;
    private final StayTermFilterService stayTermFilter;
    private final long autoConfirmDays;

    /** Số ngày sau khi xử lý xong thì yêu cầu bảo trì tự xác nhận hoàn tất (app.support-maintenance.auto-confirm-days). */
    public long autoConfirmDays() {
        return autoConfirmDays;
    }

    /** Tạo dịch vụ yêu cầu sửa chữa. */
    public SupportMaintenanceRequestService(SnapshotLocationResolver locations,
            SupportMaintenanceRequestRepository requestRepository,
            CurrentUserService currentUserService,
            ResidencyRecordService residencyRecordService,
            AttachmentService attachmentService,
            AssetService assetService,
            BillService billService,
            SupportMaintenanceFeedbackRepository feedbackRepository,
            BusinessNotifier notifier,
            StayTermFilterService stayTermFilter,
            @Value("${app.support-maintenance.auto-confirm-days:7}") long autoConfirmDays) {
        this.stayTermFilter = stayTermFilter;
        this.locations = locations;
        this.requestRepository = requestRepository;
        this.currentUserService = currentUserService;
        this.residencyRecordService = residencyRecordService;
        this.attachmentService = attachmentService;
        this.assetService = assetService;
        this.billService = billService;
        this.feedbackRepository = feedbackRepository;
        this.notifier = notifier;
        this.autoConfirmDays = autoConfirmDays;
    }

    /** Sinh viên tạo yêu cầu sửa chữa; thông báo BQL. */
    @Transactional
    public SupportMaintenanceRequestResponse create(SupportMaintenanceRequestCreateRequest requestDto) {
        Student student = currentUserService.getCurrentStudent();
        attachmentService.validateExists(requestDto.attachmentIds());

        SupportMaintenanceRequest request = new SupportMaintenanceRequest();
        applyStudentSnapshot(request, student);
        request.setTitle(requestDto.title().trim());
        request.setDescription(requestDto.description().trim());
        request.setIssueType(parseIssueType(requestDto.issueType()));
        IssueLocation issueLocation = parseIssueLocation(requestDto.issueLocation());
        request.setIssueLocation(issueLocation);
        request.setPriority(parsePriority(requestDto.priority()));
        request.setSource(SupportMaintenanceSource.STUDENT_SUBMITTED);
        if (requestDto.attachmentIds() != null) {
            request.getAttachmentIds().addAll(requestDto.attachmentIds());
        }

        residencyRecordService.findCurrent(student.getId()).ifPresent(residency -> {
            request.setBuilding(locations.building(residency.getLocationSnapshot()));
            if (issueLocation == IssueLocation.ROOM) {
                request.setRoom(residency.getRoom());
            }
        });

        SupportMaintenanceRequest saved = requestRepository.save(request);
        notifyStaff(saved, "SUBMITTED", "Yêu cầu sửa chữa mới", "Sinh viên đã gửi yêu cầu sửa chữa.");
        notifyStudent(saved, "SUBMITTED", "Đã gửi yêu cầu sửa chữa",
                "BQL sẽ tiếp nhận và xử lý yêu cầu của bạn.", NotifyKind.INFO);
        return toResponse(saved);
    }

    /** Tạo yêu cầu sửa chữa cho tài sản có vấn đề khi nhận phòng. */
    @Transactional
    public SupportMaintenanceRequestResponse createFromChat(Student student, String title, String description, List<String> attachmentIds) {
        currentUserService.requireStaff();
        attachmentService.validateExists(attachmentIds);
        ResidencyRecord residency = residencyRecordService.findCurrent(student.getId())
                .filter(r -> r.getRoom() != null)
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "Sinh viên chưa có phòng để tạo yêu cầu bảo trì"));
        SupportMaintenanceRequest request = new SupportMaintenanceRequest();
        applyStudentSnapshot(request, student);
        request.setTitle(title); request.setDescription(description);
        request.setIssueType(SupportMaintenanceIssueType.OTHER);
        request.setIssueLocation(IssueLocation.ROOM);
        request.setPriority(SupportMaintenancePriority.MEDIUM);
        request.setSource(SupportMaintenanceSource.STUDENT_SUBMITTED);
        request.setBuilding(locations.building(residency.getLocationSnapshot()));
        request.setRoom(residency.getRoom());
        request.getAttachmentIds().addAll(attachmentIds);
        SupportMaintenanceRequest saved = requestRepository.save(request);
        notifyStaff(saved, "SUBMITTED", "Yêu cầu sửa chữa từ chat", "Nhân viên đã tạo yêu cầu từ cuộc trò chuyện hỗ trợ.");
        notifyStudent(saved, "SUBMITTED", "Đã tạo yêu cầu sửa chữa", "BQL đã ghi nhận yêu cầu từ cuộc trò chuyện hỗ trợ.", NotifyKind.INFO);
        return toResponse(saved);
    }

    /** Tạo yêu cầu sửa chữa cho tài sản có vấn đề khi nhận phòng. */
    public SupportMaintenanceRequest createFromCheckIn(
            Student student, ResidencyRecord residency, Asset asset, String note) {
        SupportMaintenanceRequest request = new SupportMaintenanceRequest();
        applyStudentSnapshot(request, student);
        request.setTitle(asset.getName() + " gặp sự cố khi nhận phòng");
        request.setDescription(note != null && !note.isBlank() ? note : asset.getName() + " gặp sự cố.");
        request.setIssueType(guessIssueType(asset.getType()));
        request.setIssueLocation(IssueLocation.ROOM);
        request.setPriority(SupportMaintenancePriority.MEDIUM);
        request.setSource(SupportMaintenanceSource.CHECK_IN);
        request.setOriginCheckInAsset(asset);
        if (residency != null) {
            request.setBuilding(locations.building(residency.getLocationSnapshot()));
            request.setRoom(residency.getRoom());
        }
        SupportMaintenanceRequest saved = requestRepository.save(request);
        notifyStaff(saved, "SUBMITTED", "Yêu cầu sửa chữa mới", "Có sự cố được ghi nhận khi nhận phòng.");
        return saved;
    }

    /** Yêu cầu sửa chữa của sinh viên. */
    @Transactional
    public PageResponse<SupportMaintenanceRequestResponse> getMine(int page, int size) {
        validatePage(page, size);
        String studentId = currentUserService.getCurrentStudent().getId();
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "submittedAt"));
        return PageResponse.from(requestRepository.findByStudent_Id(studentId, pageable).map(this::toResponseWithAutoConfirm));
    }

    /** Chi tiết yêu cầu; sinh viên chỉ xem yêu cầu của mình. */
    @Transactional
    public SupportMaintenanceRequestResponse getById(String id) {
        SupportMaintenanceRequest request = findOrThrow(id);
        var user = currentUserService.getCurrentUser();
        currentUserService.requireOwnerOrStaff(user, request.studentId(), "Không tìm thấy yêu cầu");
        return toResponseWithAutoConfirm(request);
    }

    /** Tìm yêu cầu cho BQL theo từ khóa, trạng thái, loại, mức ưu tiên. */
    @Transactional
    public PageResponse<SupportMaintenanceRequestResponse> search(
            int page,
            int size,
            String keyword,
            String status,
            String priority,
            String issueType,
            String buildingId,
            String stayTermId,
            String sortBy,
            String sortDirection) {
        currentUserService.requireStaff();
        validatePage(page, size);
        var pageable = PageRequest.of(page, size);
        Specification<SupportMaintenanceRequest> specification = buildSpecification(
                normalize(keyword), parseStatus(status), parsePriorityOrNull(priority),
                parseIssueTypeOrNull(issueType), normalize(buildingId));
        var term = stayTermFilter.window(stayTermId);
        if (term.isPresent()) {
            specification = specification.and(term.get().containsDateTime("submittedAt"));
        }
        specification = specification.and(order(sortBy, sortDirection));
        return PageResponse.from(
                requestRepository.findAll(specification, pageable).map(this::toResponseWithAutoConfirm));
    }

    /**
     * Thứ tự danh sách: mặc định và cột trạng thái theo mức ưu tiên xử lý; cột mức ưu tiên theo
     * độ khẩn (thấp → khẩn cấp); cột khác theo trường dữ liệu.
     */
    private static Specification<SupportMaintenanceRequest> order(String sortBy, String sortDirection) {
        SupportMaintenanceStatus[] priority = {
            SupportMaintenanceStatus.PENDING, SupportMaintenanceStatus.REOPENED, SupportMaintenanceStatus.RECEIVED,
            SupportMaintenanceStatus.REPAIRED, SupportMaintenanceStatus.COMPLETED, SupportMaintenanceStatus.REJECTED
        };
        if (sortBy == null || sortBy.isBlank()) return RequestStatusOrder.byPriority(priority);
        boolean descending = RequestStatusOrder.isDescending(sortDirection);
        if (sortBy.equals("status")) return RequestStatusOrder.byRank("status", descending, priority);
        if (sortBy.equals("priority")) {
            return RequestStatusOrder.byRank("priority", descending, SupportMaintenancePriority.values());
        }
        return RequestStatusOrder.byColumn(sortBy, sortDirection, Map.of(
                "requestId", "id",
                "title", "title",
                "issueType", "issueType",
                "location", "room.code",
                "sender", "studentCode",
                "submittedAt", "submittedAt",
                "paymentStatus", "bill.status"));
    }

    /** Tiếp nhận yêu cầu đang chờ; thông báo sinh viên. */
    @Transactional
    public SupportMaintenanceRequestResponse receive(String id, SupportMaintenanceProcessRequest processRequest) {
        currentUserService.requireStaff();
        SupportMaintenanceRequest request = findOrThrow(id);
        if (request.getStatus() != SupportMaintenanceStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Yêu cầu đã được xử lý trước đó");
        }
        request.setStatus(SupportMaintenanceStatus.RECEIVED);
        request.setReceivedAt(OffsetDateTime.now(ZoneOffset.UTC));
        applyProcessing(request, processRequest);
        // Báo cáo sự cố khi nhận phòng gắn với một tài sản: BQL tiếp nhận = xác nhận tài sản hư hao,
        // tài sản chuyển sang Bảo trì.
        if (request.originCheckInAssetId() != null) {
            assetService.markUnderMaintenance(request.originCheckInAssetId());
        }
        notifyStudent(request, "RECEIVED", "Yêu cầu đã được tiếp nhận", "Nhân viên đã tiếp nhận yêu cầu sửa chữa của bạn.", NotifyKind.INFO);
        return toResponse(requestRepository.save(request));
    }

    /** Từ chối yêu cầu; thông báo sinh viên. */
    @Transactional
    public SupportMaintenanceRequestResponse reject(String id, SupportMaintenanceProcessRequest processRequest) {
        currentUserService.requireStaff();
        SupportMaintenanceRequest request = findOrThrow(id);
        if (request.getStatus() != SupportMaintenanceStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "Yêu cầu đã được xử lý trước đó");
        }
        request.setStatus(SupportMaintenanceStatus.REJECTED);
        applyProcessing(request, processRequest);
        notifyStudent(request, "REJECTED", "Yêu cầu sửa chữa bị từ chối", "Lý do: " + request.getProcessedNote(), NotifyKind.WARNING);
        return toResponse(requestRepository.save(request));
    }

    /** Báo đã sửa xong kèm chi phí và bên chịu; lập hóa đơn nếu sinh viên chịu phí. */
    @Transactional
    public SupportMaintenanceRequestResponse markRepaired(String id, SupportMaintenanceRepairRequest repairRequest) {
        currentUserService.requireStaff();
        SupportMaintenanceRequest request = findOrThrow(id);
        if (request.getStatus() != SupportMaintenanceStatus.RECEIVED
                && request.getStatus() != SupportMaintenanceStatus.REOPENED) {
            throw new ApiException(HttpStatus.CONFLICT, "Yêu cầu chưa được tiếp nhận hoặc đã hoàn tất");
        }
        request.setStatus(SupportMaintenanceStatus.REPAIRED);
        request.setRepairedAt(OffsetDateTime.now(ZoneOffset.UTC));
        applyProcessing(request, repairRequest != null ? repairRequest.note() : null);

        BigDecimal costAmount = repairRequest != null ? repairRequest.costAmount() : null;
        if (costAmount != null && costAmount.signum() < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "costAmount phải >= 0");
        }
        CostResponsibility responsibility = repairRequest != null && repairRequest.costResponsibility() != null
                ? parseCostResponsibility(repairRequest.costResponsibility())
                : null;
        if (responsibility == CostResponsibility.STUDENT
                && request.getSource() == SupportMaintenanceSource.CHECK_IN) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Đây là báo cáo sự cố khi nhận phòng, sinh viên không có trách nhiệm trả chi phí sửa chữa");
        }
        request.setCostAmount(costAmount);
        request.setCostResponsibility(responsibility);

        if (responsibility == CostResponsibility.STUDENT && costAmount != null && costAmount.signum() > 0) {
            var bill = billService.createFromSupportMaintenance(request, currentUserService.getCurrentUser().getUsername());
            request.setBill(bill);
        }

        if (request.originCheckInAssetId() != null) {
            assetService.addMaintenanceRecord(
                    request.originCheckInAssetId(),
                    new AssetMaintenanceRecordRequest(
                            LocalDate.now(),
                            request.getDescription(),
                            costAmount,
                            request.getProcessedBy()));
        }
        String repairContent = responsibility == CostResponsibility.STUDENT && costAmount != null && costAmount.signum() > 0
                ? "Yêu cầu đã sửa xong. Bạn cần xác nhận kết quả và thanh toán phí sửa chữa " + costAmount + "."
                : "Yêu cầu đã sửa xong. Vui lòng xác nhận kết quả sửa chữa.";
        notifyStudent(request, "REPAIRED", "Yêu cầu đã sửa xong", repairContent, NotifyKind.SUCCESS);
        return toResponse(requestRepository.save(request));
    }

    /** Sinh viên xác nhận đã sửa xong hoặc báo chưa đạt. */
    @Transactional
    public SupportMaintenanceRequestResponse confirmByStudent(String id, SupportMaintenanceConfirmRequest confirmRequest) {
        Student student = currentUserService.getCurrentStudent();
        SupportMaintenanceRequest request = findOrThrow(id);
        if (!request.studentId().equals(student.getId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy yêu cầu");
        }
        if (request.getStatus() != SupportMaintenanceStatus.REPAIRED) {
            throw new ApiException(HttpStatus.CONFLICT, "Yêu cầu chưa ở trạng thái đã sửa chữa");
        }
        String result = confirmRequest != null ? confirmRequest.result() : null;
        if (!"done".equals(result) && !"not_done".equals(result)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "result phải là 'done' hoặc 'not_done'");
        }
        List<String> attachmentIds = confirmRequest.attachmentIds();
        attachmentService.validateExists(attachmentIds);

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        request.setStudentFeedbackAt(now);
        request.setStudentFeedbackNote(confirmRequest.note());
        request.getStudentFeedbackAttachmentIds().clear();
        if (attachmentIds != null) {
            request.getStudentFeedbackAttachmentIds().addAll(attachmentIds);
        }

        SupportMaintenanceFeedback feedback = new SupportMaintenanceFeedback();
        feedback.setRequest(request);
        feedback.setResult(result);
        feedback.setNote(confirmRequest.note());
        feedback.setOccurredAt(now);
        if (attachmentIds != null) {
            feedback.getAttachmentIds().addAll(attachmentIds);
        }
        feedbackRepository.save(feedback);

        if ("done".equals(result)) {
            request.setStatus(SupportMaintenanceStatus.COMPLETED);
            request.setCompletedAt(now);
            request.setCompletedBy(currentUserService.getCurrentUser().getUsername());
            restoreAssetIfAny(request);
            notifyStaff(request, "COMPLETED", "Sinh viên đã xác nhận sửa chữa", "Sinh viên xác nhận sự cố đã được khắc phục.");
        } else {
            request.setStatus(SupportMaintenanceStatus.REOPENED);
            request.setReopenCount(request.getReopenCount() + 1);
            // Chưa sửa xong: tài sản vẫn Bảo trì (đặt lại phòng khi BQL đã đổi tay trước đó).
            if (request.originCheckInAssetId() != null) {
                assetService.markUnderMaintenance(request.originCheckInAssetId());
            }
            if (request.getProcessedBy() != null) {
                notifier.staffMember("MAINTENANCE", request.getId(), "REOPENED:" + request.getReopenCount(),
                        request.getProcessedBy(), "Yêu cầu sửa chữa cần xử lý lại",
                        "Sinh viên phản hồi sự cố chưa được khắc phục.",
                        "/requests/support-maintenance?id=" + request.getId());
            } else {
                notifyStaff(request, "REOPENED:" + request.getReopenCount(),
                        "Yêu cầu sửa chữa cần xử lý lại", "Sinh viên phản hồi sự cố chưa được khắc phục.");
            }
        }
        return toResponse(requestRepository.save(request));
    }

    /** Yêu cầu gắn với tài sản (sự cố khi nhận phòng) đã hoàn tất: tài sản từ Bảo trì về Tốt. */
    private void restoreAssetIfAny(SupportMaintenanceRequest request) {
        if (request.originCheckInAssetId() != null) {
            assetService.markRepairedGood(request.originCheckInAssetId());
        }
    }

    /**
     * Tự xác nhận các yêu cầu đã sửa xong quá {@code autoConfirmDays} ngày mà sinh viên chưa phản hồi,
     * kể cả khi không ai mở xem yêu cầu (trước đây chỉ xác nhận lúc có người xem).
     */
    @Scheduled(fixedDelayString = "${app.support-maintenance.auto-confirm-scan-ms:3600000}")
    @Transactional
    public void autoConfirmDueRequests() {
        OffsetDateTime cutoff = OffsetDateTime.now(ZoneOffset.UTC).minusDays(autoConfirmDays);
        for (SupportMaintenanceRequest request :
                requestRepository.findByStatusAndRepairedAtBefore(SupportMaintenanceStatus.REPAIRED, cutoff)) {
            autoConfirmIfDue(request);
        }
    }

    /** Yêu cầu trả về sau khi tự xác nhận nếu quá hạn. */
    private SupportMaintenanceRequestResponse toResponseWithAutoConfirm(SupportMaintenanceRequest request) {
        return toResponse(autoConfirmIfDue(request));
    }

    /** Quá hạn sinh viên xác nhận thì tự xác nhận hoàn thành. */
    private SupportMaintenanceRequest autoConfirmIfDue(SupportMaintenanceRequest request) {
        if (request.getStatus() == SupportMaintenanceStatus.REPAIRED
                && request.getRepairedAt() != null
                && request.getRepairedAt().plusDays(autoConfirmDays).isBefore(OffsetDateTime.now(ZoneOffset.UTC))) {
            request.setStatus(SupportMaintenanceStatus.COMPLETED);
            request.setCompletedAt(OffsetDateTime.now(ZoneOffset.UTC));
            request.setCompletedBy("system");
            restoreAssetIfAny(request);
            notifyStaff(request, "AUTO_COMPLETED", "Yêu cầu sửa chữa tự hoàn tất", "Yêu cầu đã được tự động xác nhận sau thời hạn phản hồi.");
            notifyStudent(request, "AUTO_COMPLETED", "Yêu cầu sửa chữa tự hoàn tất",
                    "Yêu cầu đã được tự động xác nhận sau thời hạn phản hồi.", NotifyKind.INFO);
            return requestRepository.save(request);
        }
        return request;
    }

    /** Gửi thông báo về yêu cầu sửa chữa cho sinh viên. */
    private void notifyStudent(SupportMaintenanceRequest request, String transition, String title,
            String content, NotifyKind kind) {
        notifier.student("MAINTENANCE", request.getId(), transition, request.studentId(), title, content,
                kind, NotificationPriority.IMPORTANT, "/student/requests?kind=supportMaintenance&id=" + request.getId());
    }

    /** Gửi thông báo về yêu cầu sửa chữa cho nhân viên. */
    private void notifyStaff(SupportMaintenanceRequest request, String transition, String title, String content) {
        notifier.staff("MAINTENANCE", request.getId(), transition, title, content,
                NotifyKind.INFO, NotificationPriority.NORMAL,
                "/requests/support-maintenance?id=" + request.getId());
    }

    /** Bên chịu chi phí từ chuỗi; sai thì 400. */
    private CostResponsibility parseCostResponsibility(String value) {
        try {
            return CostResponsibility.fromWireValue(value);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "costResponsibility không hợp lệ");
        }
    }

    /** Ghi người xử lý theo dữ liệu xử lý gửi lên. */
    private void applyProcessing(SupportMaintenanceRequest request, SupportMaintenanceProcessRequest processRequest) {
        applyProcessing(request, processRequest != null ? processRequest.note() : null);
    }

    /** Ghi người xử lý, ghi chú và thời điểm xử lý. */
    private void applyProcessing(SupportMaintenanceRequest request, String note) {
        request.setProcessedNote(note);
        request.recordProcessing(currentUserService.getCurrentUser());
        request.setProcessedAt(OffsetDateTime.now(ZoneOffset.UTC));
    }

    /** Chụp thông tin sinh viên và chỗ ở vào yêu cầu. */
    private void applyStudentSnapshot(SupportMaintenanceRequest request, Student student) {
        request.setStudent(student);
        request.setStudentCode(student.getStudentCode());
        request.setStudentName(student.getFullName());
        request.setFaculty(student.getFaculty());
        request.setClassName(student.getCourse());
        request.setPhone(student.getPhone());
        request.setEmail(student.getEmail());
    }

    /** Đoán loại sự cố từ loại tài sản. */
    private SupportMaintenanceIssueType guessIssueType(String assetType) {
        if (assetType == null) {
            return SupportMaintenanceIssueType.APPLIANCE;
        }
        String normalized = assetType.toLowerCase(Locale.ROOT);
        if (normalized.contains("điện") || normalized.contains("electric")) {
            return SupportMaintenanceIssueType.ELECTRICAL;
        }
        if (normalized.contains("nước") || normalized.contains("water") || normalized.contains("plumb")) {
            return SupportMaintenanceIssueType.PLUMBING;
        }
        if (normalized.contains("internet") || normalized.contains("wifi") || normalized.contains("mạng")) {
            return SupportMaintenanceIssueType.INTERNET;
        }
        if (normalized.contains("khóa") || normalized.contains("cửa") || normalized.contains("lock") || normalized.contains("door")) {
            return SupportMaintenanceIssueType.DOOR_LOCK;
        }
        return SupportMaintenanceIssueType.APPLIANCE;
    }

    /** Yêu cầu trả về kèm ảnh và hóa đơn chi phí. */
    private SupportMaintenanceRequestResponse toResponse(SupportMaintenanceRequest request) {
        List<StudentFeedbackHistoryItemResponse> feedbackHistory = feedbackRepository
                .findByRequest_IdOrderByOccurredAtAsc(request.getId())
                .stream()
                .map(feedback -> StudentFeedbackHistoryItemResponse.from(
                        feedback, attachmentService.resolveSummaries(feedback.getAttachmentIds())))
                .toList();
        return SupportMaintenanceRequestResponse.from(
                request,
                attachmentService.resolveSummaries(request.getAttachmentIds()),
                billService.findByIdOrNull(request.billId()),
                attachmentService.resolveSummaries(request.getStudentFeedbackAttachmentIds()),
                feedbackHistory);
    }

    /** Yêu cầu theo id; không thấy thì 404. */
    private SupportMaintenanceRequest findOrThrow(String id) {
        return requestRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy yêu cầu"));
    }

    /** Điều kiện tìm yêu cầu theo các bộ lọc. */
    private Specification<SupportMaintenanceRequest> buildSpecification(
            String keyword,
            SupportMaintenanceStatus status,
            SupportMaintenancePriority priority,
            SupportMaintenanceIssueType issueType,
            String buildingId) {
        Specification<SupportMaintenanceRequest> specification = (root, query, cb) -> cb.conjunction();
        if (keyword != null) {
            String pattern = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
            specification = specification.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("title")), pattern),
                    cb.like(cb.lower(root.get("studentName")), pattern),
                    cb.like(cb.lower(root.get("studentCode")), pattern)));
        }
        if (status != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (priority != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("priority"), priority));
        }
        if (issueType != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("issueType"), issueType));
        }
        if (buildingId != null) {
            specification = specification.and(
                    (root, query, cb) -> cb.equal(root.get("building").get("id"), buildingId));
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

    /** Loại sự cố từ chuỗi; sai thì 400. */
    private SupportMaintenanceIssueType parseIssueType(String value) {
        try {
            return SupportMaintenanceIssueType.fromWireValue(value);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "issueType không hợp lệ");
        }
    }

    /** Loại sự cố lọc; rỗng thì null. */
    private SupportMaintenanceIssueType parseIssueTypeOrNull(String value) {
        if (value == null || value.isBlank() || value.equalsIgnoreCase("all")) {
            return null;
        }
        return parseIssueType(value);
    }

    /** Vị trí sự cố từ chuỗi; sai thì 400. */
    private IssueLocation parseIssueLocation(String value) {
        try {
            return IssueLocation.fromWireValue(value);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "issueLocation không hợp lệ");
        }
    }

    /** Mức ưu tiên từ chuỗi; sai thì 400. */
    private SupportMaintenancePriority parsePriority(String value) {
        try {
            return SupportMaintenancePriority.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "priority không hợp lệ");
        }
    }

    /** Mức ưu tiên lọc; rỗng thì null. */
    private SupportMaintenancePriority parsePriorityOrNull(String value) {
        if (value == null || value.isBlank() || value.equalsIgnoreCase("all")) {
            return null;
        }
        return parsePriority(value);
    }

    /** Trạng thái lọc; rỗng hoặc all thì không lọc, sai thì 400. */
    private SupportMaintenanceStatus parseStatus(String value) {
        if (value == null || value.isBlank() || value.equalsIgnoreCase("all")) {
            return null;
        }
        try {
            return SupportMaintenanceStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "status không hợp lệ");
        }
    }

    /** Trang ≥ 0 và kích thước 1–100. */
    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 500) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
    }
}
