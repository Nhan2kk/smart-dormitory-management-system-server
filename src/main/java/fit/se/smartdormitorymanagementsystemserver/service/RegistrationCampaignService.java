package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignAudienceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignBuildingQuotaRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignBuildingQuotaResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignSaveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignStatsResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignStatsResponse.BuildingUsage;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignStatsResponse.CohortUsage;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignStatsResponse.FloorUsage;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignStatsResponse.QuotaUsage;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BuildingStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignScopeType;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignAudience;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignBuildingQuota;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignAudienceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignBuildingQuotaRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
    /** Mã nhóm đối tượng áp dụng cho mọi khóa (dữ liệu cũ / đợt không giới hạn khóa). */
    public static final String ALL_AUDIENCE = "ALL";
    static final List<RegistrationStatus> OCCUPYING_STATUSES =
            List.of(RegistrationStatus.PENDING_PAYMENT, RegistrationStatus.PAID, RegistrationStatus.APPROVED);
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final java.time.Duration START_TOLERANCE = java.time.Duration.ofMinutes(5);

    private final RegistrationCampaignRepository campaignRepository;
    private final RegistrationCampaignAudienceRepository audienceRepository;
    private final RegistrationCampaignBuildingQuotaRepository buildingQuotaRepository;
    private final RegistrationRepository registrationRepository;
    private final BuildingRepository buildingRepository;
    private final FloorRepository floorRepository;
    private final BedRepository bedRepository;
    private final CurrentUserService currentUserService;
    private final AuditLogService auditLogService;
    private final StudentCohortResolver cohortResolver;

    public RegistrationCampaignService(
            RegistrationCampaignRepository campaignRepository,
            RegistrationCampaignAudienceRepository audienceRepository,
            RegistrationCampaignBuildingQuotaRepository buildingQuotaRepository,
            RegistrationRepository registrationRepository,
            BuildingRepository buildingRepository,
            FloorRepository floorRepository,
            BedRepository bedRepository,
            CurrentUserService currentUserService,
            AuditLogService auditLogService,
            StudentCohortResolver cohortResolver) {
        this.campaignRepository = campaignRepository;
        this.audienceRepository = audienceRepository;
        this.buildingQuotaRepository = buildingQuotaRepository;
        this.registrationRepository = registrationRepository;
        this.buildingRepository = buildingRepository;
        this.floorRepository = floorRepository;
        this.bedRepository = bedRepository;
        this.currentUserService = currentUserService;
        this.auditLogService = auditLogService;
        this.cohortResolver = cohortResolver;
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
        saveBuildingQuotas(campaign, validated);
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
        buildingQuotaRepository.deleteByCampaignId(id);
        buildingQuotaRepository.flush();
        campaignRepository.saveAndFlush(campaign);
        saveAudiences(campaign, validated.audiences());
        saveBuildingQuotas(campaign, validated);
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
        return toResponse(findOrThrow(id));
    }

    /** Thống kê lượt đăng ký: tổng của đợt, theo từng khóa, theo từng tòa (kèm giường trống thực tế theo tầng). */
    @Transactional(readOnly = true)
    public RegistrationCampaignStatsResponse stats(String id) {
        RegistrationCampaign campaign = findOrThrow(id);
        Usage usage = usageOf(campaign.getId());

        List<CohortUsage> cohorts = audienceRepository.findByCampaignIdOrderByRegistrationStartAsc(id).stream()
                .map(audience -> {
                    boolean all = ALL_AUDIENCE.equals(audience.getAudienceCode());
                    long used = all ? usage.total().used() : usage.cohortUsed(audience.getAudienceCode());
                    long pending = all ? usage.total().pending() : usage.cohortPending(audience.getAudienceCode());
                    return new CohortUsage(
                            audience.getAudienceCode(),
                            all ? null : cohortResolver.yearOfStudy(audience.getAudienceCode()),
                            audience.getRegistrationStart(),
                            audience.getRegistrationEnd(),
                            quotaUsage(audience.getQuota(), used, pending));
                })
                .toList();

        List<Building> buildings = campaign.getScopeType() == RegistrationCampaignScopeType.SELECTED_BUILDINGS
                ? campaign.getSelectedBuildings()
                : buildingRepository.findAll().stream()
                        .filter(building -> building.getStatus() == BuildingStatus.ACTIVE)
                        .toList();
        Map<String, Integer> quotas = buildingQuotaRepository.findByCampaignId(id).stream()
                .collect(java.util.stream.Collectors.toMap(
                        quota -> quota.getBuilding().getId(), RegistrationCampaignBuildingQuota::getQuota));
        Map<String, Map<String, Long>> freeByFloor = freeBedsByFloor(buildings.stream().map(Building::getId).toList());

        List<BuildingUsage> buildingUsages = buildings.stream()
                .map(building -> {
                    Map<String, Long> floorsFree = freeByFloor.getOrDefault(building.getId(), Map.of());
                    List<FloorUsage> floors = floorRepository.findByBuildingId(building.getId()).stream()
                            .map(floor -> new FloorUsage(
                                    floor.getId(), floor.getName(),
                                    floor.getGender() != null ? floor.getGender().toWireValue() : null,
                                    floorsFree.getOrDefault(floor.getId(), 0L)))
                            .sorted(java.util.Comparator.comparing(FloorUsage::floorName))
                            .toList();
                    long freeBeds = floorsFree.values().stream().mapToLong(Long::longValue).sum();
                    return new BuildingUsage(
                            building.getId(), building.getName(),
                            quotaUsage(quotas.get(building.getId()),
                                    usage.buildingUsed(building.getId()), usage.buildingPending(building.getId())),
                            freeBeds, floors);
                })
                .toList();

        return new RegistrationCampaignStatsResponse(
                quotaUsage(campaign.getTotalQuota(), usage.total().used(), usage.total().pending()),
                cohorts, buildingUsages);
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

    // ---- Dùng chung với RegistrationService / StudentRegistrationCampaignService ----

    /** Lượt đang chiếm suất của đợt, gom theo khóa và theo tòa (1 truy vấn). */
    Usage usageOf(String campaignId) {
        Map<String, long[]> byCohort = new HashMap<>();
        Map<String, long[]> byBuilding = new HashMap<>();
        long[] total = new long[2];
        for (Object[] row : registrationRepository.countOccupyingByCampaign(campaignId, OCCUPYING_STATUSES)) {
            String cohort = (String) row[0];
            String buildingId = (String) row[1];
            boolean pending = row[2] == RegistrationStatus.PENDING_PAYMENT;
            long count = ((Number) row[3]).longValue();
            for (long[] counter : List.of(
                    byCohort.computeIfAbsent(cohort == null ? ALL_AUDIENCE : cohort, key -> new long[2]),
                    byBuilding.computeIfAbsent(buildingId, key -> new long[2]),
                    total)) {
                counter[0] += count;
                if (pending) counter[1] += count;
            }
        }
        return new Usage(new QuotaUsage(null, total[0], total[1], null), byCohort, byBuilding);
    }

    record Usage(QuotaUsage total, Map<String, long[]> byCohort, Map<String, long[]> byBuilding) {
        long cohortUsed(String cohort) {
            return byCohort.getOrDefault(cohort, new long[2])[0];
        }

        long cohortPending(String cohort) {
            return byCohort.getOrDefault(cohort, new long[2])[1];
        }

        long buildingUsed(String buildingId) {
            return byBuilding.getOrDefault(buildingId, new long[2])[0];
        }

        long buildingPending(String buildingId) {
            return byBuilding.getOrDefault(buildingId, new long[2])[1];
        }
    }

    static QuotaUsage quotaUsage(Integer quota, long used, long pending) {
        return new QuotaUsage(quota, used, pending, quota == null ? null : Math.max(0, quota - used));
    }

    /** Giường còn trống theo [buildingId → floorId → số giường]. */
    Map<String, Map<String, Long>> freeBedsByFloor(Collection<String> buildingIds) {
        Map<String, Map<String, Long>> result = new HashMap<>();
        if (buildingIds.isEmpty()) {
            return result;
        }
        for (Object[] row : bedRepository.countBedsByFloorInBuildings(
                BedStatus.AVAILABLE, RoomStatus.MAINTENANCE, buildingIds)) {
            result.computeIfAbsent((String) row[0], key -> new HashMap<>())
                    .put((String) row[1], ((Number) row[2]).longValue());
        }
        return result;
    }

    /** Danh sách mã khóa của đợt, dùng trong câu báo "Đợt đăng ký này chỉ dành cho khóa ...". */
    static String describeCohorts(List<RegistrationCampaignAudience> audiences) {
        return String.join(", ", audiences.stream().map(RegistrationCampaignAudience::getAudienceCode).toList());
    }

    // ---- Validate & lưu cấu hình ----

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
        if (request.name().trim().length() > 255) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tên đợt không được vượt quá 255 ký tự");
        }
        if (request.registrationStart() == null || request.registrationEnd() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Vui lòng nhập thời gian bắt đầu và kết thúc đăng ký");
        }
        // Form chọn tới phút nên cho lệch vài phút so với hiện tại.
        if (request.registrationStart().isBefore(OffsetDateTime.now(ZoneOffset.UTC).minus(START_TOLERANCE))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thời gian bắt đầu đăng ký không được ở quá khứ");
        }
        if (request.registrationEnd().isBefore(request.registrationStart())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thời gian kết thúc đăng ký phải sau hoặc bằng thời gian bắt đầu");
        }
        if (request.totalQuota() == null || request.totalQuota() < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Chỉ tiêu phải lớn hơn 0");
        }
        Map<Building, Integer> buildingQuotas = validateBuildings(request);
        List<RegistrationCampaignAudienceRequest> audiences = validateAudiences(request);
        return new ValidatedCampaign(buildingQuotas, audiences);
    }

    /**
     * Phạm vi toàn KTX: tổng chỉ tiêu ≤ số giường trống của mọi tòa đang hoạt động. Phạm vi chọn tòa: mỗi tòa có
     * chỉ tiêu riêng (1..số giường trống của tòa) và tổng chỉ tiêu các tòa phải đủ cho tổng chỉ tiêu của đợt.
     */
    private Map<Building, Integer> validateBuildings(RegistrationCampaignSaveRequest request) {
        RegistrationCampaignScopeType scope = request.scopeType() == null
                ? RegistrationCampaignScopeType.ALL_BUILDINGS : request.scopeType();
        List<RegistrationCampaignBuildingQuotaRequest> items =
                request.buildingQuotas() == null ? List.of() : request.buildingQuotas();
        if (scope == RegistrationCampaignScopeType.ALL_BUILDINGS) {
            if (!items.isEmpty() || (request.selectedBuildingIds() != null && !request.selectedBuildingIds().isEmpty())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Phạm vi toàn KTX không cần danh sách tòa");
            }
            List<String> activeIds = buildingRepository.findAll().stream()
                    .filter(building -> building.getStatus() == BuildingStatus.ACTIVE)
                    .map(Building::getId)
                    .toList();
            long freeBeds = sumFreeBeds(freeBedsByFloor(activeIds).values());
            if (request.totalQuota() > freeBeds) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Chỉ tiêu (" + request.totalQuota() + ") vượt quá số giường còn trống của KTX (" + freeBeds + ")");
            }
            return Map.of();
        }

        if (items.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cần nhập chỉ tiêu cho từng tòa được chọn");
        }
        List<String> ids = items.stream().map(RegistrationCampaignBuildingQuotaRequest::buildingId).toList();
        if (ids.stream().anyMatch(id -> id == null || id.isBlank()) || new HashSet<>(ids).size() != ids.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Danh sách tòa được chọn không hợp lệ");
        }
        Map<String, Building> buildings = new HashMap<>();
        buildingRepository.findAllById(ids).forEach(building -> buildings.put(building.getId(), building));
        if (buildings.size() != ids.size()
                || buildings.values().stream().anyMatch(building -> building.getStatus() != BuildingStatus.ACTIVE)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tòa được chọn không tồn tại hoặc đã ngừng hoạt động");
        }
        Map<String, Map<String, Long>> freeByFloor = freeBedsByFloor(ids);
        Map<Building, Integer> result = new LinkedHashMap<>();
        long sum = 0;
        for (RegistrationCampaignBuildingQuotaRequest item : items) {
            Building building = buildings.get(item.buildingId());
            long freeBeds = sumFreeBeds(List.of(freeByFloor.getOrDefault(building.getId(), Map.of())));
            if (item.quota() == null || item.quota() < 1) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Chỉ tiêu của " + building.getName() + " phải lớn hơn 0");
            }
            if (item.quota() > freeBeds) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Chỉ tiêu của " + building.getName() + " ("
                        + item.quota() + ") vượt quá số giường còn trống (" + freeBeds + ")");
            }
            sum += item.quota();
            result.put(building, item.quota());
        }
        if (request.totalQuota() > sum) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Tổng chỉ tiêu các tòa (" + sum + ") phải lớn hơn hoặc bằng chỉ tiêu của đợt (" + request.totalQuota() + ")");
        }
        return result;
    }

    private static long sumFreeBeds(Collection<Map<String, Long>> floors) {
        return floors.stream().flatMap(map -> map.values().stream()).mapToLong(Long::longValue).sum();
    }

    /**
     * Mỗi nhóm đối tượng là 1 khóa (năm học nhập học "yyyy-yyyy") với khung giờ đăng ký/nhận phòng và chỉ tiêu riêng;
     * hoặc 1 nhóm duy nhất "ALL" cho mọi khóa. Khung giờ của khóa nằm trong khung giờ của đợt, chỉ tiêu khóa ≤ chỉ
     * tiêu đợt (tổng chỉ tiêu các khóa có thể vượt chỉ tiêu đợt — chỉ tiêu đợt là giới hạn cứng chung).
     */
    private List<RegistrationCampaignAudienceRequest> validateAudiences(RegistrationCampaignSaveRequest request) {
        if (request.audiences() == null || request.audiences().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cần cấu hình ít nhất một khóa được đăng ký");
        }
        List<RegistrationCampaignAudienceRequest> result = new ArrayList<>();
        Set<String> codes = new HashSet<>();
        for (RegistrationCampaignAudienceRequest audience : request.audiences()) {
            if (audience == null || audience.audienceCode() == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Mã khóa không được để trống");
            }
            String raw = audience.audienceCode().trim();
            String code = ALL_AUDIENCE.equalsIgnoreCase(raw) ? ALL_AUDIENCE : StudentCohortResolver.normalize(raw);
            if (code == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Khóa \"" + raw + "\" không hợp lệ, cần dạng năm học nhập học (vd 2026-2027)");
            }
            if (!codes.add(code)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Khóa " + code + " bị trùng");
            }
            if (audience.registrationStart() == null || audience.registrationEnd() == null
                    || audience.registrationStart().isBefore(request.registrationStart())
                    || audience.registrationEnd().isAfter(request.registrationEnd())
                    || audience.registrationEnd().isBefore(audience.registrationStart())) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Khung giờ đăng ký của khóa " + code + " phải nằm trong thời gian của đợt");
            }
            if (audience.checkInStart() == null || audience.checkInEnd() == null
                    || !audience.checkInStart().isBefore(audience.checkInEnd())
                    || !audience.checkInEnd().isAfter(audience.registrationEnd())) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Thời gian nhận phòng của khóa " + code + " phải hợp lệ và kết thúc sau khi đóng đăng ký");
            }
            if (audience.quota() == null || audience.quota() < 1 || audience.quota() > request.totalQuota()) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Chỉ tiêu của khóa " + code + " phải từ 1 đến chỉ tiêu của đợt (" + request.totalQuota() + ")");
            }
            result.add(new RegistrationCampaignAudienceRequest(
                    code, audience.registrationStart(), audience.registrationEnd(),
                    audience.checkInStart(), audience.checkInEnd(), audience.quota()));
        }
        if (codes.contains(ALL_AUDIENCE) && codes.size() > 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Nhóm \"Tất cả\" (ALL) không dùng chung với các khóa cụ thể");
        }
        return result;
    }

    private void apply(
            RegistrationCampaign campaign, RegistrationCampaignSaveRequest request, ValidatedCampaign validated) {
        campaign.setName(request.name().trim());
        campaign.setRegistrationStart(request.registrationStart());
        campaign.setRegistrationEnd(request.registrationEnd());
        campaign.setCheckInInstructions(request.checkInInstructions());
        campaign.setTotalQuota(request.totalQuota());
        campaign.setScopeType(request.scopeType() == null
                ? RegistrationCampaignScopeType.ALL_BUILDINGS : request.scopeType());
        campaign.setSelectedBuildings(new ArrayList<>(validated.buildingQuotas().keySet()));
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
            audience.setCheckInStart(request.checkInStart());
            audience.setCheckInEnd(request.checkInEnd());
            audience.setQuota(request.quota());
            audiences.add(audience);
        }
        audienceRepository.saveAllAndFlush(audiences);
    }

    private void saveBuildingQuotas(RegistrationCampaign campaign, ValidatedCampaign validated) {
        List<RegistrationCampaignBuildingQuota> quotas = new ArrayList<>();
        validated.buildingQuotas().forEach((building, quota) -> {
            RegistrationCampaignBuildingQuota item = new RegistrationCampaignBuildingQuota();
            item.setCampaign(campaign);
            item.setBuilding(building);
            item.setQuota(quota);
            quotas.add(item);
        });
        buildingQuotaRepository.saveAllAndFlush(quotas);
    }

    private RegistrationCampaignResponse toResponse(RegistrationCampaign campaign) {
        List<RegistrationCampaignAudienceRequest> audiences = audienceRepository
                .findByCampaignIdOrderByRegistrationStartAsc(campaign.getId()).stream()
                .map(audience -> new RegistrationCampaignAudienceRequest(
                        audience.getAudienceCode(), audience.getRegistrationStart(),
                        audience.getRegistrationEnd(), audience.getCheckInStart(),
                        audience.getCheckInEnd(), audience.getQuota()))
                .toList();
        List<RegistrationCampaignBuildingQuotaResponse> buildingQuotas = buildingQuotaRepository
                .findByCampaignId(campaign.getId()).stream()
                .map(quota -> new RegistrationCampaignBuildingQuotaResponse(
                        quota.getBuilding().getId(), quota.getBuilding().getName(), quota.getQuota()))
                .toList();
        return new RegistrationCampaignResponse(
                campaign.getId(), campaign.getCode(), campaign.getName(),
                campaign.getRegistrationStart(), campaign.getRegistrationEnd(),
                campaign.getCheckInInstructions(), campaign.getTotalQuota(), campaign.getScopeType(),
                campaign.getSelectedBuildings().stream().map(Building::getId).toList(), audiences,
                campaign.getDescription(), status(campaign, OffsetDateTime.now(ZoneOffset.UTC)),
                registrationRepository.countByCampaignIdAndStatusIn(campaign.getId(), OCCUPYING_STATUSES),
                registrationRepository.existsByCampaignId(campaign.getId()),
                campaign.getCreatedBy(), campaign.getCreatedAt(), campaign.getUpdatedAt(),
                campaign.getClosedEarlyAt(), campaign.getCancelledAt(), campaign.getVersion(),
                buildingQuotas);
    }

    static String status(RegistrationCampaign campaign, OffsetDateTime now) {
        if (campaign.getCancelledAt() != null) return "CANCELLED";
        if (campaign.getClosedEarlyAt() != null || !now.isBefore(campaign.getRegistrationEnd())) return "CLOSED";
        return now.isBefore(campaign.getRegistrationStart()) ? "UPCOMING" : "OPEN";
    }

    private RegistrationCampaign findOrThrow(String id) {
        return campaignRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy đợt đăng ký"));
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
            Map<Building, Integer> buildingQuotas, List<RegistrationCampaignAudienceRequest> audiences) {}
}
