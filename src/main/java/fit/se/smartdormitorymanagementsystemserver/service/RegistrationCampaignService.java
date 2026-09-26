package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignAudienceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignSaveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.BuildingStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignPaymentMode;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignScopeType;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignAudience;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignAudienceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationCampaignService {
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final List<RegistrationStatus> OCCUPYING_STATUSES =
            List.of(RegistrationStatus.PENDING_PAYMENT, RegistrationStatus.PAID, RegistrationStatus.APPROVED);

    private final RegistrationCampaignRepository campaignRepository;
    private final RegistrationCampaignAudienceRepository audienceRepository;
    private final RegistrationRepository registrationRepository;
    private final BuildingRepository buildingRepository;
    private final BedRepository bedRepository;
    private final CurrentUserService currentUserService;
    private final AuditLogService auditLogService;

    public RegistrationCampaignService(
            RegistrationCampaignRepository campaignRepository,
            RegistrationCampaignAudienceRepository audienceRepository,
            RegistrationRepository registrationRepository,
            BuildingRepository buildingRepository,
            BedRepository bedRepository,
            CurrentUserService currentUserService,
            AuditLogService auditLogService) {
        this.campaignRepository = campaignRepository;
        this.audienceRepository = audienceRepository;
        this.registrationRepository = registrationRepository;
        this.buildingRepository = buildingRepository;
        this.bedRepository = bedRepository;
        this.currentUserService = currentUserService;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public RegistrationCampaignResponse create(RegistrationCampaignSaveRequest request) {
        ValidatedCampaign validated = validate(request);
        RegistrationCampaign campaign = new RegistrationCampaign();
        campaign.setCode(generateCode());
        campaign.setCreatedBy(currentUserService.getCurrentUser().getUsername());
        apply(campaign, request, validated);
        campaign = campaignRepository.saveAndFlush(campaign);
        saveAudiences(campaign, validated.audiences());
        RegistrationCampaignResponse response = toResponse(campaign);
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.REGISTRATION_CATEGORY, "TAO_DOT_DANG_KY_KTX",
                "Tạo đợt đăng ký KTX", "REGISTRATION_CAMPAIGN", campaign.getId(), campaign.getName(),
                null, Map.of("code", campaign.getCode(), "status", response.status()),
                currentUserService.getCurrentUser(), Map.of());
        return response;
    }

    @Transactional
    public RegistrationCampaignResponse update(String id, RegistrationCampaignSaveRequest request) {
        RegistrationCampaign campaign = findForUpdate(id);
        requireVersion(campaign, request);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (campaign.getCancelledAt() != null || campaign.getClosedEarlyAt() != null
                || !now.isBefore(campaign.getRegistrationStart())) {
            throw new ApiException(HttpStatus.CONFLICT, "Chỉ có thể sửa đợt chưa mở");
        }
        if (registrationRepository.existsByCampaignId(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Đợt đã có đơn đăng ký, không thể sửa cấu hình");
        }
        ValidatedCampaign validated = validate(request);
        String oldName = campaign.getName();
        apply(campaign, request, validated);
        campaign.setUpdatedAt(now);
        audienceRepository.deleteByCampaignId(id);
        audienceRepository.flush();
        campaignRepository.saveAndFlush(campaign);
        saveAudiences(campaign, validated.audiences());
        RegistrationCampaignResponse response = toResponse(campaign);
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.REGISTRATION_CATEGORY, "SUA_DOT_DANG_KY_KTX",
                "Sửa đợt đăng ký KTX", "REGISTRATION_CAMPAIGN", id, campaign.getName(),
                Map.of("name", oldName), Map.of("name", campaign.getName(), "version", response.version()),
                currentUserService.getCurrentUser(), Map.of());
        return response;
    }

    @Transactional
    public RegistrationCampaignResponse closeEarly(String id) {
        RegistrationCampaign campaign = findForUpdate(id);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (!"OPEN".equals(status(campaign, now))) {
            throw new ApiException(HttpStatus.CONFLICT, "Chỉ có thể đóng sớm đợt đang mở");
        }
        campaign.setClosedEarlyAt(now);
        campaignRepository.saveAndFlush(campaign);
        RegistrationCampaignResponse response = toResponse(campaign);
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.REGISTRATION_CATEGORY, "DONG_SOM_DOT_DANG_KY_KTX",
                "Đóng sớm đợt đăng ký KTX", "REGISTRATION_CAMPAIGN", id, campaign.getName(),
                Map.of("status", "OPEN"), Map.of("status", "CLOSED"),
                currentUserService.getCurrentUser(), Map.of());
        return response;
    }

    @Transactional
    public RegistrationCampaignResponse cancel(String id) {
        RegistrationCampaign campaign = findForUpdate(id);
        if (registrationRepository.existsByCampaignId(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Đợt đã có đơn; cần xử lý đơn và tiền trước khi hủy");
        }
        String oldStatus = status(campaign, OffsetDateTime.now(ZoneOffset.UTC));
        if ("CANCELLED".equals(oldStatus)) {
            throw new ApiException(HttpStatus.CONFLICT, "Đợt đã hủy");
        }
        campaign.setCancelledAt(OffsetDateTime.now(ZoneOffset.UTC));
        campaignRepository.saveAndFlush(campaign);
        RegistrationCampaignResponse response = toResponse(campaign);
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.REGISTRATION_CATEGORY, "HUY_DOT_DANG_KY_KTX",
                "Hủy đợt đăng ký KTX", "REGISTRATION_CAMPAIGN", id, campaign.getName(),
                Map.of("status", oldStatus), Map.of("status", "CANCELLED"),
                currentUserService.getCurrentUser(), Map.of());
        return response;
    }

    @Transactional(readOnly = true)
    public RegistrationCampaignResponse details(String id) {
        return toResponse(campaignRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy đợt đăng ký")));
    }

    @Transactional(readOnly = true)
    public PageResponse<RegistrationCampaignResponse> search(RegistrationCampaignSearchRequest request) {
        int page = request != null && request.page() != null ? request.page() : 0;
        int size = request != null && request.size() != null ? request.size() : 20;
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trang hoặc số dòng không hợp lệ");
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Specification<RegistrationCampaign> spec = (root, query, cb) -> cb.conjunction();
        if (request != null) {
            if (request.keyword() != null && !request.keyword().isBlank()) {
                String pattern = "%" + request.keyword().trim().toLowerCase(Locale.ROOT) + "%";
                spec = spec.and((root, query, cb) -> cb.or(
                        cb.like(cb.lower(root.get("code")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern)));
            }
            if (request.academicYear() != null && !request.academicYear().isBlank()) {
                spec = spec.and((root, query, cb) -> cb.equal(root.get("academicYear"), request.academicYear().trim()));
            }
            if (request.semester() != null) {
                spec = spec.and((root, query, cb) -> cb.equal(root.get("semester"), request.semester()));
            }
            if (request.fromDate() != null && request.toDate() != null
                    && request.fromDate().isAfter(request.toDate())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Ngày bắt đầu lọc phải trước ngày kết thúc");
            }
            if (request.fromDate() != null) {
                OffsetDateTime from = request.fromDate().atStartOfDay(VIETNAM_ZONE).toOffsetDateTime();
                spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("registrationStart"), from));
            }
            if (request.toDate() != null) {
                OffsetDateTime to = request.toDate().plusDays(1).atStartOfDay(VIETNAM_ZONE).toOffsetDateTime();
                spec = spec.and((root, query, cb) -> cb.lessThan(root.get("registrationStart"), to));
            }
            if (request.status() != null && !request.status().isBlank()
                    && !"ALL".equalsIgnoreCase(request.status())) {
                String filterStatus = request.status().trim().toUpperCase(Locale.ROOT);
                spec = spec.and(statusSpecification(filterStatus, now));
            }
        }
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "registrationStart"));
        return PageResponse.from(campaignRepository.findAll(spec, pageable).map(this::toResponse));
    }

    private Specification<RegistrationCampaign> statusSpecification(String status, OffsetDateTime now) {
        return switch (status) {
            case "CANCELLED" -> (root, query, cb) -> cb.isNotNull(root.get("cancelledAt"));
            case "UPCOMING" -> (root, query, cb) -> cb.and(
                    cb.isNull(root.get("cancelledAt")), cb.isNull(root.get("closedEarlyAt")),
                    cb.greaterThan(root.get("registrationStart"), now));
            case "OPEN" -> (root, query, cb) -> cb.and(
                    cb.isNull(root.get("cancelledAt")), cb.isNull(root.get("closedEarlyAt")),
                    cb.lessThanOrEqualTo(root.get("registrationStart"), now),
                    cb.greaterThan(root.get("registrationEnd"), now));
            case "CLOSED" -> (root, query, cb) -> cb.and(
                    cb.isNull(root.get("cancelledAt")),
                    cb.or(cb.isNotNull(root.get("closedEarlyAt")),
                            cb.lessThanOrEqualTo(root.get("registrationEnd"), now)));
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái lọc không hợp lệ");
        };
    }

    private ValidatedCampaign validate(RegistrationCampaignSaveRequest request) {
        if (request == null || request.name() == null || request.name().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tên đợt không được để trống");
        }
        if (request.name().trim().length() > 255
                || request.academicYear() == null
                || !request.academicYear().trim().matches("\\d{4}\\s*-\\s*\\d{4}")
                || request.semester() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tên, năm học hoặc học kỳ không hợp lệ");
        }
        String[] years = request.academicYear().trim().split("\\s*-\\s*");
        if (Integer.parseInt(years[1]) != Integer.parseInt(years[0]) + 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Năm học phải gồm hai năm liên tiếp");
        }
        if (request.registrationStart() == null || request.registrationEnd() == null
                || !request.registrationStart().isBefore(request.registrationEnd())
                || !request.registrationEnd().isAfter(OffsetDateTime.now(ZoneOffset.UTC))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thời gian đăng ký không hợp lệ hoặc đã kết thúc");
        }
        if (request.checkInStart() == null || request.checkInEnd() == null
                || !request.checkInStart().isBefore(request.checkInEnd())
                || !request.checkInEnd().isAfter(request.registrationEnd())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thời gian nhận phòng phải kết thúc sau khi đóng đăng ký");
        }
        if (request.stayStart() == null || request.stayEnd() == null
                || !request.stayStart().isBefore(request.stayEnd())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Kỳ lưu trú không hợp lệ");
        }
        if (request.totalQuota() == null || request.totalQuota() < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Chỉ tiêu phải lớn hơn 0");
        }
        validatePayment(request);
        List<Building> buildings = validateBuildings(request);
        List<RegistrationCampaignAudienceRequest> audiences = validateAudiences(request);
        long usableBeds = request.scopeType() == RegistrationCampaignScopeType.SELECTED_BUILDINGS
                ? bedRepository.countUsableBedsInBuildings(
                        BuildingStatus.ACTIVE, RoomStatus.MAINTENANCE,
                        buildings.stream().map(Building::getId).toList())
                : bedRepository.countUsableBeds(BuildingStatus.ACTIVE, RoomStatus.MAINTENANCE);
        if (request.totalQuota() > usableBeds) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Chỉ tiêu vượt quá số giường đủ điều kiện trong phạm vi đã chọn");
        }
        return new ValidatedCampaign(buildings, audiences);
    }

    private void validatePayment(RegistrationCampaignSaveRequest request) {
        if (request.paymentMode() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thiếu chế độ thanh toán");
        }
        OffsetDateTime latestDeadline;
        if (request.paymentMode() == RegistrationCampaignPaymentMode.SPECIFIC_DEADLINE) {
            if (request.paymentDeadline() == null
                    || !request.paymentDeadline().isAfter(request.registrationEnd())
                    || request.paymentWindowMinutes() != null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Hạn thanh toán cố định phải sau giờ đóng đăng ký");
            }
            latestDeadline = request.paymentDeadline();
        } else {
            Integer minutes = request.paymentWindowMinutes();
            if (minutes == null || minutes < 1 || request.paymentDeadline() != null
                    || (request.paymentMode() == RegistrationCampaignPaymentMode.IMMEDIATE && minutes > 60)
                    || (request.paymentMode() == RegistrationCampaignPaymentMode.HOURS_AFTER_BOOKING
                            && (minutes < 60 || minutes > 72 * 60 || minutes % 60 != 0))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Khoảng thời gian thanh toán không hợp lệ");
            }
            latestDeadline = request.registrationEnd().plusMinutes(minutes);
        }
        if (!request.checkInEnd().isAfter(latestDeadline)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Hạn nhận phòng phải sau hạn thanh toán cuối cùng");
        }
    }

    private List<Building> validateBuildings(RegistrationCampaignSaveRequest request) {
        List<String> ids = request.selectedBuildingIds() == null ? List.of() : request.selectedBuildingIds();
        RegistrationCampaignScopeType scope = request.scopeType() == null
                ? RegistrationCampaignScopeType.ALL_BUILDINGS : request.scopeType();
        if (scope == RegistrationCampaignScopeType.ALL_BUILDINGS) {
            if (!ids.isEmpty()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Phạm vi toàn KTX không cần danh sách tòa");
            }
            return List.of();
        }
        if (ids.isEmpty() || ids.stream().anyMatch(id -> id == null || id.isBlank())
                || new HashSet<>(ids).size() != ids.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Danh sách tòa được chọn không hợp lệ");
        }
        List<Building> buildings = buildingRepository.findAllById(ids);
        if (buildings.size() != ids.size()
                || buildings.stream().anyMatch(building -> building.getStatus() != BuildingStatus.ACTIVE)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tòa được chọn không tồn tại hoặc đã ngừng hoạt động");
        }
        return buildings;
    }

    private List<RegistrationCampaignAudienceRequest> validateAudiences(RegistrationCampaignSaveRequest request) {
        if (request.audiences() == null || request.audiences().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cần ít nhất một nhóm đối tượng đăng ký");
        }
        Set<String> codes = new HashSet<>();
        List<RegistrationCampaignAudienceRequest> normalized = new ArrayList<>();
        long quotaSum = 0;
        for (RegistrationCampaignAudienceRequest audience : request.audiences()) {
            if (audience == null || audience.audienceCode() == null || audience.audienceCode().isBlank()
                    || audience.audienceCode().trim().length() > 30
                    || audience.registrationStart() == null || audience.registrationEnd() == null
                    || audience.registrationStart().isBefore(request.registrationStart())
                    || audience.registrationEnd().isAfter(request.registrationEnd())
                    || !audience.registrationStart().isBefore(audience.registrationEnd())
                    || audience.quota() == null || audience.quota() < 1) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Cấu hình nhóm đối tượng không hợp lệ");
            }
            String code = audience.audienceCode().trim().toUpperCase(Locale.ROOT);
            if (!codes.add(code)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Nhóm đối tượng bị trùng");
            }
            quotaSum += audience.quota();
            normalized.add(new RegistrationCampaignAudienceRequest(
                    code, audience.registrationStart(), audience.registrationEnd(), audience.quota()));
        }
        if (codes.contains("ALL") && codes.size() > 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Nhóm Tất cả không được dùng cùng nhóm khác");
        }
        if (quotaSum != request.totalQuota()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tổng chỉ tiêu nhóm phải bằng chỉ tiêu đợt");
        }
        return normalized;
    }

    private void apply(
            RegistrationCampaign campaign, RegistrationCampaignSaveRequest request, ValidatedCampaign validated) {
        campaign.setName(request.name().trim());
        campaign.setAcademicYear(request.academicYear().trim());
        campaign.setSemester(request.semester());
        campaign.setRegistrationStart(request.registrationStart());
        campaign.setRegistrationEnd(request.registrationEnd());
        campaign.setPaymentMode(request.paymentMode());
        campaign.setPaymentWindowMinutes(request.paymentWindowMinutes());
        campaign.setPaymentDeadline(request.paymentDeadline());
        campaign.setCheckInStart(request.checkInStart());
        campaign.setCheckInEnd(request.checkInEnd());
        campaign.setCheckInInstructions(request.checkInInstructions());
        campaign.setStayStart(request.stayStart());
        campaign.setStayEnd(request.stayEnd());
        campaign.setTotalQuota(request.totalQuota());
        campaign.setScopeType(request.scopeType() == null
                ? RegistrationCampaignScopeType.ALL_BUILDINGS : request.scopeType());
        campaign.setSelectedBuildings(new ArrayList<>(validated.buildings()));
        campaign.setDescription(request.description());
    }

    private void saveAudiences(
            RegistrationCampaign campaign, List<RegistrationCampaignAudienceRequest> requests) {
        List<RegistrationCampaignAudience> audiences = new ArrayList<>();
        for (RegistrationCampaignAudienceRequest request : requests) {
            RegistrationCampaignAudience audience = new RegistrationCampaignAudience();
            audience.setCampaign(campaign);
            audience.setAudienceCode(request.audienceCode());
            audience.setRegistrationStart(request.registrationStart());
            audience.setRegistrationEnd(request.registrationEnd());
            audience.setQuota(request.quota());
            audiences.add(audience);
        }
        audienceRepository.saveAllAndFlush(audiences);
    }

    private RegistrationCampaignResponse toResponse(RegistrationCampaign campaign) {
        List<RegistrationCampaignAudienceRequest> audiences = audienceRepository
                .findByCampaignIdOrderByRegistrationStartAsc(campaign.getId()).stream()
                .map(audience -> new RegistrationCampaignAudienceRequest(
                        audience.getAudienceCode(), audience.getRegistrationStart(),
                        audience.getRegistrationEnd(), audience.getQuota()))
                .toList();
        return new RegistrationCampaignResponse(
                campaign.getId(), campaign.getCode(), campaign.getName(), campaign.getAcademicYear(),
                campaign.getSemester(), campaign.getRegistrationStart(), campaign.getRegistrationEnd(),
                campaign.getPaymentMode(), campaign.getPaymentWindowMinutes(), campaign.getPaymentDeadline(),
                campaign.getCheckInStart(), campaign.getCheckInEnd(), campaign.getCheckInInstructions(),
                campaign.getStayStart(), campaign.getStayEnd(), campaign.getTotalQuota(), campaign.getScopeType(),
                campaign.getSelectedBuildings().stream().map(Building::getId).toList(), audiences,
                campaign.getDescription(), status(campaign, OffsetDateTime.now(ZoneOffset.UTC)),
                registrationRepository.countByCampaignIdAndStatusIn(campaign.getId(), OCCUPYING_STATUSES),
                registrationRepository.existsByCampaignId(campaign.getId()),
                campaign.getCreatedBy(), campaign.getCreatedAt(), campaign.getUpdatedAt(),
                campaign.getClosedEarlyAt(), campaign.getCancelledAt(), campaign.getVersion());
    }

    private String status(RegistrationCampaign campaign, OffsetDateTime now) {
        if (campaign.getCancelledAt() != null) return "CANCELLED";
        if (campaign.getClosedEarlyAt() != null || !now.isBefore(campaign.getRegistrationEnd())) return "CLOSED";
        return now.isBefore(campaign.getRegistrationStart()) ? "UPCOMING" : "OPEN";
    }

    private RegistrationCampaign findForUpdate(String id) {
        return campaignRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy đợt đăng ký"));
    }

    private void requireVersion(RegistrationCampaign campaign, RegistrationCampaignSaveRequest request) {
        if (request == null || request.version() == null || request.version() != campaign.getVersion()) {
            throw new ApiException(HttpStatus.CONFLICT, "Đợt đã thay đổi, vui lòng tải lại trước khi lưu");
        }
    }

    private String generateCode() {
        String year = String.valueOf(LocalDate.now(VIETNAM_ZONE).getYear()).substring(2);
        String code;
        do {
            code = "DK" + year + UUID.randomUUID().toString().replace("-", "")
                    .substring(0, 8).toUpperCase(Locale.ROOT);
        } while (campaignRepository.existsByCode(code));
        return code;
    }

    private record ValidatedCampaign(
            List<Building> buildings, List<RegistrationCampaignAudienceRequest> audiences) {}
}
