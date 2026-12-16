package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.CampaignFreeBedsResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.CampaignFreeBedsResponse.BuildingFreeBeds;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.NextCampaignSuggestionResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignAudienceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignBuildingQuotaRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignBuildingQuotaResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignSaveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignStatsResponse.BuildingUsage;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignStatsResponse.CohortUsage;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignStatsResponse.FloorUsage;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignStatsResponse.QuotaUsage;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignStatsResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentCampaignOptionResponse.BuildingRemaining;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentCampaignOptionResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentRegistrationCampaignAudienceResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentRegistrationCampaignResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.StudentRegistrationCampaignStateResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BuildingStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignScopeType;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignAudience;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignBuildingQuota;
import fit.se.smartdormitorymanagementsystemserver.models.StayTerm;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignAudienceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignBuildingQuotaRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quản lý đợt đăng ký KTX: tạo, sửa, đóng sớm, hủy, tra cứu chỉ tiêu và các đợt sinh viên được tham gia. */
@Service
public class RegistrationCampaignService {
    /** Mã nhóm đối tượng áp dụng cho mọi khóa (dữ liệu cũ / đợt không giới hạn khóa). */
    public static final String ALL_AUDIENCE = "ALL";
    /** Trạng thái đơn đang giữ chỉ tiêu: số "đã đăng ký" của đợt trên giao diện đếm theo nhóm này. */
    public static final List<RegistrationStatus> OCCUPYING_STATUSES =
            List.of(RegistrationStatus.PENDING_PAYMENT, RegistrationStatus.PAID, RegistrationStatus.APPROVED);
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    /** RB03: kết thúc đăng ký trước 00:00 ngày kết thúc kỳ ít nhất 24 giờ (giờ Việt Nam). */
    static final int MIN_HOURS_BEFORE_TERM_END = 24;
    private static final Duration START_TOLERANCE = Duration.ofMinutes(5);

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
    private final StayTermService stayTermService;
    private final TermGenderService termGenderService;
    private final TermBedPolicy termBedPolicy;

    /** Tạo dịch vụ đợt đăng ký. */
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
            StudentCohortResolver cohortResolver,
            StayTermService stayTermService,
            TermGenderService termGenderService,
            TermBedPolicy termBedPolicy) {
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
        this.stayTermService = stayTermService;
        this.termGenderService = termGenderService;
        this.termBedPolicy = termBedPolicy;
    }

    /** Tạo đợt đăng ký (sinh mã, lưu nhóm đối tượng và chỉ tiêu theo tòa). */
    @Transactional
    public RegistrationCampaignResponse create(RegistrationCampaignSaveRequest request) {
        ValidatedCampaign validated = validate(request, null, null);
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

    /** Cập nhật đợt đăng ký (kiểm tra phiên bản; hạn chế sửa khi đã có đơn). */
    @Transactional
    public RegistrationCampaignResponse update(String id, RegistrationCampaignSaveRequest request) {
        RegistrationCampaign campaign = findForUpdate(id);
        requireVersion(campaign, request);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (campaign.getCancelledAt() != null || campaign.getClosedEarlyAt() != null
                || !now.isBefore(campaign.getRegistrationEnd())) {
            throw new ApiException(HttpStatus.CONFLICT, "Chỉ có thể sửa đợt chưa hủy và chưa đóng");
        }
        if (registrationRepository.existsByCampaign_Id(id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Đợt đã có đơn đăng ký, không thể sửa cấu hình");
        }
        ValidatedCampaign validated = validate(request, id, campaign.getRegistrationStart());
        String oldName = campaign.getName();
        apply(campaign, request, validated);
        campaign.setUpdatedAt(now);
        audienceRepository.deleteByCampaign_Id(id);
        audienceRepository.flush();
        buildingQuotaRepository.deleteByCampaign_Id(id);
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

    /** Đóng sớm đợt đang mở. */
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

    /** Hủy đợt chưa có đơn đăng ký. */
    @Transactional
    public RegistrationCampaignResponse cancel(String id) {
        RegistrationCampaign campaign = findForUpdate(id);
        if (registrationRepository.existsByCampaign_Id(id)) {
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

    /** Chi tiết đợt kèm chỉ tiêu đã dùng. */
    @Transactional(readOnly = true)
    public RegistrationCampaignResponse details(String id) {
        return toResponse(findOrThrow(id));
    }

    /** Thống kê lượt đăng ký: tổng của đợt, theo từng khóa, theo từng tòa (kèm giường trống thực tế theo tầng). */
    @Transactional(readOnly = true)
    public RegistrationCampaignStatsResponse stats(String id) {
        RegistrationCampaign campaign = findOrThrow(id);
        Usage usage = usageOf(campaign.getId());

        List<CohortUsage> cohorts = audienceRepository.findByCampaign_IdOrderByRegistrationStartAsc(id).stream()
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
        Map<String, Integer> quotas = buildingQuotaRepository.findByCampaign_Id(id).stream()
                .collect(Collectors.toMap(
                        quota -> quota.getBuilding().getId(), RegistrationCampaignBuildingQuota::getQuota));
        Map<String, Map<String, Long>> freeByFloor = freeBedsByFloor(buildings.stream().map(Building::getId).toList());
        // Giới tính tầng theo kỳ của đợt (kỳ chưa bắt đầu có thể đặt khác giới tính hiện tại).
        TermGenders termGenders = termGenderService.forCampaign(campaign);

        List<BuildingUsage> buildingUsages = buildings.stream()
                .map(building -> {
                    Map<String, Long> floorsFree = freeByFloor.getOrDefault(building.getId(), Map.of());
                    List<FloorUsage> floors = floorRepository.findByBuildingId(building.getId()).stream()
                            .map(floor -> new FloorUsage(
                                    floor.getId(), floor.getName(),
                                    termGenders.of(floor) != null ? termGenders.of(floor).toWireValue() : null,
                                    floorsFree.getOrDefault(floor.getId(), 0L)))
                            .sorted(Comparator.comparing(FloorUsage::floorName))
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

    /** Tìm đợt đăng ký theo từ khóa và trạng thái. */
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
            if (request.stayTermId() != null && !request.stayTermId().isBlank()) {
                String stayTermId = request.stayTermId().trim();
                spec = spec.and((root, query, cb) -> cb.equal(root.get("stayTerm").get("id"), stayTermId));
            }
            if (request.status() != null && !request.status().isBlank()
                    && !"ALL".equalsIgnoreCase(request.status())) {
                String filterStatus = request.status().trim().toUpperCase(Locale.ROOT);
                spec = spec.and(statusSpecification(filterStatus, now));
            }
        }
        String sortBy = request == null ? null : request.sortBy();
        String sortDirection = request == null ? null : request.sortDirection();
        var plan = computedSort(now).plan(spec, page, size, sortBy, sortDirection,
                () -> ListSort.resolve(sortBy, sortDirection, Map.of(
                        "code", "code",
                        "name", "name",
                        "registrationTime", "registrationStart",
                        "stayTerm", "stayStartDate",
                        "quota", "totalQuota"),
                        Sort.by(Sort.Direction.DESC, "registrationStart")));
        return PageResponse.from(campaignRepository.findAll(plan.specification(), plan.pageable()).map(this::toResponse));
    }

    /**
     * Cột tính toán của bảng đợt đăng ký: số lượt đang chiếm suất và trạng thái suy ra tại {@code now}
     * (sắp mở → đang mở → đã đóng → đã hủy).
     */
    private ComputedSort<RegistrationCampaign> computedSort(OffsetDateTime now) {
        return new ComputedSort<RegistrationCampaign>()
                .with("registered", (root, query, cb) -> {
                    var sub = query.subquery(Long.class);
                    var registration = sub.from(Registration.class);
                    return sub.select(cb.count(registration)).where(
                            cb.equal(registration.get("campaign"), root),
                            registration.get("status").in(OCCUPYING_STATUSES));
                })
                .with("status", (root, query, cb) -> cb.<Integer>selectCase()
                        .when(cb.isNotNull(root.get("cancelledAt")), 3)
                        .when(cb.or(cb.isNotNull(root.get("closedEarlyAt")),
                                cb.lessThanOrEqualTo(root.get("registrationEnd"), now)), 2)
                        .when(cb.greaterThan(root.get("registrationStart"), now), 0)
                        .otherwise(1));
    }

    // ---- Dùng chung với RegistrationService / RegistrationCampaignService ----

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

    /** Số chỗ đã dùng/đang chờ của đợt: tổng, theo khóa, theo tòa. */
    record Usage(QuotaUsage total, Map<String, long[]> byCohort, Map<String, long[]> byBuilding) {
        /** Số chỗ đã dùng của khóa. */
        long cohortUsed(String cohort) {
            return byCohort.getOrDefault(cohort, new long[2])[0];
        }

        /** Số chỗ đang chờ thanh toán của khóa. */
        long cohortPending(String cohort) {
            return byCohort.getOrDefault(cohort, new long[2])[1];
        }

        /** Số chỗ đã dùng của tòa. */
        long buildingUsed(String buildingId) {
            return byBuilding.getOrDefault(buildingId, new long[2])[0];
        }

        /** Số chỗ đang chờ thanh toán của tòa. */
        long buildingPending(String buildingId) {
            return byBuilding.getOrDefault(buildingId, new long[2])[1];
        }
    }

    /** Chỉ tiêu kèm số đã dùng, đang chờ và còn lại (không giới hạn thì null). */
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

    /** Điều kiện lọc đợt theo trạng thái tính tại thời điểm hiện tại. */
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

    /** Kiểm tra dữ liệu đợt (thời gian, nhóm đối tượng, chỉ tiêu, không chồng đợt khác); sai thì 400/409. */
    private ValidatedCampaign validate(
            RegistrationCampaignSaveRequest request, String selfId, OffsetDateTime currentStart) {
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
        // Khi sửa mà giữ nguyên thời gian bắt đầu cũ (vd. đợt đang mở) thì không kiểm tra quá khứ.
        boolean startUnchanged = currentStart != null
                && request.registrationStart().truncatedTo(ChronoUnit.MINUTES)
                        .isEqual(currentStart.truncatedTo(ChronoUnit.MINUTES));
        if (!startUnchanged
                && request.registrationStart().isBefore(OffsetDateTime.now(ZoneOffset.UTC).minus(START_TOLERANCE))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thời gian bắt đầu đăng ký không được ở quá khứ");
        }
        if (request.registrationEnd().isBefore(request.registrationStart())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thời gian kết thúc đăng ký phải sau hoặc bằng thời gian bắt đầu");
        }
        if (request.totalQuota() == null || request.totalQuota() < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Chỉ tiêu phải lớn hơn 0");
        }
        if (request.stayTermId() == null || request.stayTermId().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Vui lòng chọn kỳ lưu trú cho đợt");
        }
        StayTerm term = stayTermService.findOrThrow(request.stayTermId());
        LocalDate stayStart = request.stayStartDate() != null ? request.stayStartDate() : term.getStartDate();
        BigDecimal stayMonths = validateStayTerm(request, term, stayStart);
        Map<Building, Integer> buildingQuotas = validateBuildings(request, stayStart, selfId);
        List<RegistrationCampaignAudienceRequest> audiences = validateAudiences(request);
        validateNoConflictingWindow(request, term, buildingQuotas.keySet(), audiences, selfId);
        return new ValidatedCampaign(buildingQuotas, audiences, stayMonths, term, stayStart);
    }

    /**
     * RB01–RB03 theo kỳ: ngày bắt đầu ở của đợt nằm trong kỳ, thời gian ở còn ít nhất 1 tháng; mở đăng ký trước hoặc
     * trong kỳ, kết thúc đăng ký trước ngày cuối kỳ ít nhất 24 giờ.
     */
    static BigDecimal validateStayTerm(RegistrationCampaignSaveRequest request, StayTerm term, LocalDate stayStart) {
        if (!term.contains(stayStart) || !stayStart.isBefore(term.getEndDate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Ngày bắt đầu ở của đợt phải nằm trong kỳ " + term.getName() + " ("
                            + term.getStartDate().format(DATE_FORMAT) + " – " + term.getEndDate().format(DATE_FORMAT)
                            + ")", "RB01", null);
        }
        BigDecimal months = StayPeriodCalculator.monthsInclusive(stayStart, term.getEndDate());
        if (months.compareTo(BigDecimal.ONE) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Từ ngày bắt đầu ở đến hết kỳ phải còn ít nhất 1 tháng", "RB02", null);
        }
        OffsetDateTime latestRegistrationEnd = term.getEndDate().atStartOfDay(VIETNAM_ZONE)
                .minusHours(MIN_HOURS_BEFORE_TERM_END).toOffsetDateTime();
        if (request.registrationEnd().isAfter(latestRegistrationEnd)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Phải kết thúc đăng ký trước ngày kết thúc kỳ ít nhất 24 giờ", "RB03", null);
        }
        return months;
    }

    /**
     * Trong cùng một kỳ, hai đợt chưa hủy không được mở đăng ký cùng lúc cho cùng khóa và cùng tòa (khóa "Tất cả" giao
     * mọi khóa; phạm vi toàn KTX giao mọi tòa) để sinh viên không phải chọn giữa hai đợt.
     */
    private void validateNoConflictingWindow(
            RegistrationCampaignSaveRequest request, StayTerm term, Collection<Building> selected,
            List<RegistrationCampaignAudienceRequest> audiences, String selfId) {
        Set<String> scope = selected.stream().map(Building::getId).collect(Collectors.toSet());
        Set<String> codes = audiences.stream().map(RegistrationCampaignAudienceRequest::audienceCode)
                .collect(Collectors.toSet());
        for (RegistrationCampaign other : campaignRepository.findActiveByStayTerm(term.getId())) {
            if (other.getId().equals(selfId)) {
                continue;
            }
            OffsetDateTime otherEnd = other.getClosedEarlyAt() != null
                    ? other.getClosedEarlyAt() : other.getRegistrationEnd();
            boolean windowsOverlap = other.getRegistrationStart().isBefore(request.registrationEnd())
                    && request.registrationStart().isBefore(otherEnd);
            if (!windowsOverlap || !scopesIntersect(scope, other)) {
                continue;
            }
            Set<String> otherCodes = other.getAudiences().stream()
                    .map(RegistrationCampaignAudience::getAudienceCode).collect(Collectors.toSet());
            boolean audienceOverlap = codes.contains(ALL_AUDIENCE) || otherCodes.contains(ALL_AUDIENCE)
                    || otherCodes.stream().anyMatch(codes::contains);
            if (audienceOverlap) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Đợt " + other.getCode() + " cùng kỳ " + term.getName()
                                + " đang mở đăng ký trùng thời gian cho cùng khóa và tòa",
                        "CAMPAIGN_WINDOW_CONFLICT", null, Map.of("conflictingCodes", List.of(other.getCode())));
            }
        }
    }

    /** Phạm vi tòa (rỗng = toàn KTX) có giao với phạm vi của đợt {@code other} không. */
    static boolean scopesIntersect(Set<String> buildingIds, RegistrationCampaign other) {
        if (buildingIds.isEmpty() || other.getScopeType() != RegistrationCampaignScopeType.SELECTED_BUILDINGS) {
            return true;
        }
        return other.getSelectedBuildings().stream().anyMatch(building -> buildingIds.contains(building.getId()));
    }

    /** CB01: ngày bắt đầu kỳ 29–31 làm phần ngày lẻ lệch, chỉ cảnh báo. */
    static List<String> warningsOf(LocalDate stayStartDate) {
        if (stayStartDate != null && stayStartDate.getDayOfMonth() > 28) {
            return List.of("Nên chọn ngày bắt đầu kỳ từ ngày 1 đến 28 để số tháng tính chính xác");
        }
        return List.of();
    }

    /** Trạng thái kỳ lưu trú theo ngày Việt Nam: NOT_STARTED | IN_TERM | ENDED; null với đợt cũ. */
    static String stayStatus(RegistrationCampaign campaign, LocalDate today) {
        if (!campaign.hasStayTerm()) {
            return null;
        }
        if (today.isBefore(campaign.getStayStartDate())) return "NOT_STARTED";
        return today.isAfter(campaign.getStayEndDate()) ? "ENDED" : "IN_TERM";
    }

    /** Đợt kế tiếp của {@code campaign}: kỳ bắt đầu từ ngày kết thúc kỳ hiện tại trở đi, phạm vi tòa trùng, chưa hủy. */
    public Optional<RegistrationCampaign> findNextCampaign(RegistrationCampaign campaign) {
        if (!campaign.hasStayTerm()) {
            return Optional.empty();
        }
        Set<String> scope = campaign.getScopeType() == RegistrationCampaignScopeType.SELECTED_BUILDINGS
                ? campaign.getSelectedBuildings().stream().map(Building::getId)
                        .collect(Collectors.toSet())
                : Set.of();
        return campaignRepository.findStayTermStartingFrom(campaign.getStayEndDate()).stream()
                .filter(other -> !other.getId().equals(campaign.getId()))
                .filter(other -> scopesIntersect(scope, other))
                .min(Comparator.comparing(RegistrationCampaign::getStayStartDate));
    }

    /**
     * Tham số gợi ý cho đợt kỳ sau (Bảng 8): kỳ mới nối tiếp kỳ hiện tại với cùng độ dài; mở đăng ký trước kỳ 30
     * ngày (đã qua thì từ giờ kế tiếp), đóng trước kỳ 2 ngày; khóa, phạm vi tòa, hướng dẫn sao chép từ đợt hiện tại.
     */
    @Transactional(readOnly = true)
    public NextCampaignSuggestionResponse nextSuggestion(String id) {
        RegistrationCampaign campaign = findOrThrow(id);
        if (campaign.getStayTerm() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "Đợt chưa gắn kỳ lưu trú để gợi ý đợt kỳ sau");
        }
        StayTerm nextTerm = stayTermService.nextOf(campaign.getStayTerm())
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT,
                        "Chưa có kỳ lưu trú sau " + campaign.getStayTerm().getName()
                                + ", hãy tạo kỳ ở màn hình Kỳ lưu trú trước", "NEXT_STAY_TERM_MISSING", null));
        LocalDate newStart = nextTerm.getStartDate();
        LocalDate newEnd = nextTerm.getEndDate();

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime registrationStart = newStart.minusDays(30).atStartOfDay(VIETNAM_ZONE).toOffsetDateTime();
        if (registrationStart.isBefore(now)) {
            registrationStart = now.atZoneSameInstant(VIETNAM_ZONE).truncatedTo(ChronoUnit.HOURS)
                    .plusHours(1).toOffsetDateTime();
        }
        OffsetDateTime registrationEnd = newStart.minusDays(2).atTime(23, 59).atZone(VIETNAM_ZONE).toOffsetDateTime();
        if (!registrationEnd.isAfter(registrationStart)) {
            registrationEnd = registrationStart.plusDays(1);
        }

        List<String> buildingIds = campaign.getScopeType() == RegistrationCampaignScopeType.SELECTED_BUILDINGS
                ? campaign.getSelectedBuildings().stream().map(Building::getId).toList()
                : activeBuildingIds();
        Map<String, Long> freeBeds = freeBedsByBuilding(buildingIds, null, newStart);
        long capacity = freeBeds.values().stream().mapToLong(Long::longValue).sum();
        List<RegistrationCampaignBuildingQuotaRequest> buildingQuotas =
                campaign.getScopeType() == RegistrationCampaignScopeType.SELECTED_BUILDINGS
                        ? buildingQuotaRepository.findByCampaign_Id(id).stream()
                                .map(quota -> new RegistrationCampaignBuildingQuotaRequest(
                                        quota.getBuilding().getId(),
                                        (int) Math.min(quota.getQuota(),
                                                freeBeds.getOrDefault(quota.getBuilding().getId(), 0L))))
                                .toList()
                        : List.of();
        // Chọn tòa: chỉ tiêu đợt không được vượt tổng chỉ tiêu các tòa.
        long suggested = buildingQuotas.isEmpty() ? capacity
                : buildingQuotas.stream().mapToLong(RegistrationCampaignBuildingQuotaRequest::quota).sum();
        int totalQuota = (int) Math.max(1, suggested);

        Duration shift = Duration.between(campaign.getRegistrationStart(), registrationStart);
        OffsetDateTime windowStart = registrationStart;
        OffsetDateTime windowEnd = registrationEnd;
        List<RegistrationCampaignAudienceRequest> audiences = audienceRepository
                .findByCampaign_IdOrderByRegistrationStartAsc(id).stream()
                .map(audience -> {
                    OffsetDateTime start = max(audience.getRegistrationStart().plus(shift), windowStart);
                    OffsetDateTime end = min(audience.getRegistrationEnd().plus(shift), windowEnd);
                    if (!end.isAfter(start)) {
                        start = windowStart;
                        end = windowEnd;
                    }
                    return new RegistrationCampaignAudienceRequest(
                            audience.getAudienceCode(), start, end, null, null,
                            Math.min(audience.getQuota() != null ? audience.getQuota() : totalQuota, totalQuota));
                })
                .toList();
        RegistrationCampaignSaveRequest suggestion = new RegistrationCampaignSaveRequest(
                "Đợt đăng ký " + nextTerm.getName(),
                registrationStart, registrationEnd, campaign.getCheckInInstructions(), totalQuota,
                campaign.getScopeType(), campaign.getSelectedBuildings().stream().map(Building::getId).toList(),
                audiences, campaign.getDescription(), null, buildingQuotas, newStart, newEnd, nextTerm.getId());
        return new NextCampaignSuggestionResponse(
                campaign.getId(), campaign.getCode(), suggestion, capacity,
                registrationRepository.countByCampaign_IdAndStatusIn(id, OCCUPYING_STATUSES));
    }

    /** Thời điểm muộn hơn. */
    private static OffsetDateTime max(OffsetDateTime left, OffsetDateTime right) {
        return left.isAfter(right) ? left : right;
    }

    /** Thời điểm sớm hơn. */
    private static OffsetDateTime min(OffsetDateTime left, OffsetDateTime right) {
        return left.isBefore(right) ? left : right;
    }

    /** Id các tòa đang hoạt động. */
    private List<String> activeBuildingIds() {
        return buildingRepository.findAll().stream()
                .filter(building -> building.getStatus() == BuildingStatus.ACTIVE)
                .map(Building::getId)
                .toList();
    }

    /** Số giường còn trống theo tòa đang hoạt động cho đợt bắt đầu ở ngày {@code stayStart} (null = hiện tại). */
    @Transactional(readOnly = true)
    public CampaignFreeBedsResponse freeBeds(LocalDate stayStart) {
        List<Building> buildings = buildingRepository.findAll().stream()
                .filter(building -> building.getStatus() == BuildingStatus.ACTIVE)
                .sorted(Comparator.comparing(Building::getName))
                .toList();
        Map<String, Long> freeBeds =
                freeBedsByBuilding(buildings.stream().map(Building::getId).toList(), null, stayStart);
        return new CampaignFreeBedsResponse(buildings.stream()
                .map(building -> new BuildingFreeBeds(
                        building.getId(), building.getName(), freeBeds.getOrDefault(building.getId(), 0L)))
                .toList());
    }

    /**
     * Giường còn trống cho đợt theo [buildingId → số giường], cùng định nghĩa với giường sinh viên chọn được khi đăng
     * ký: giường Trống ở phòng không bảo trì, cộng giường đang có người/giữ chỗ nhưng hết hạn ở trước ngày bắt đầu ở
     * ({@link TermBedPolicy}). Không trừ chỉ tiêu của đợt khác, chỉ trừ giường đã có đơn.
     */
    private Map<String, Long> freeBedsByBuilding(
            Collection<String> buildingIds, String campaignId, LocalDate stayStart) {
        Map<String, Long> result = new HashMap<>();
        freeBedsByFloor(buildingIds).forEach((buildingId, floors) ->
                result.put(buildingId, floors.values().stream().mapToLong(Long::longValue).sum()));
        Set<String> preBookable = stayStart == null
                ? Set.of() : termBedPolicy.preBookableBeds(campaignId, stayStart).keySet();
        if (!preBookable.isEmpty()) {
            for (Object[] row : bedRepository.findLocations(preBookable)) {
                String buildingId = (String) row[4];
                if (buildingIds.contains(buildingId)) {
                    result.merge(buildingId, 1L, Long::sum);
                }
            }
        }
        return result;
    }

    /**
     * Phạm vi toàn KTX: tổng chỉ tiêu ≤ số giường trống của mọi tòa đang hoạt động. Phạm vi chọn tòa: mỗi tòa có
     * chỉ tiêu riêng (1..số giường trống của tòa) và tổng chỉ tiêu các tòa phải đủ cho tổng chỉ tiêu của đợt.
     */
    private Map<Building, Integer> validateBuildings(
            RegistrationCampaignSaveRequest request, LocalDate stayStart, String selfId) {
        RegistrationCampaignScopeType scope = request.scopeType() == null
                ? RegistrationCampaignScopeType.ALL_BUILDINGS : request.scopeType();
        List<RegistrationCampaignBuildingQuotaRequest> items =
                request.buildingQuotas() == null ? List.of() : request.buildingQuotas();
        if (scope == RegistrationCampaignScopeType.ALL_BUILDINGS) {
            if (!items.isEmpty() || (request.selectedBuildingIds() != null && !request.selectedBuildingIds().isEmpty())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Phạm vi toàn KTX không cần danh sách tòa");
            }
            long freeBeds = freeBedsByBuilding(activeBuildingIds(), selfId, stayStart).values().stream()
                    .mapToLong(Long::longValue).sum();
            if (request.totalQuota() > freeBeds) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Chỉ tiêu (" + request.totalQuota()
                        + ") vượt quá số giường còn trống của KTX (" + freeBeds + ")");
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
        Map<String, Long> freeBedsByBuilding = freeBedsByBuilding(ids, selfId, stayStart);
        Map<Building, Integer> result = new LinkedHashMap<>();
        long sum = 0;
        for (RegistrationCampaignBuildingQuotaRequest item : items) {
            Building building = buildings.get(item.buildingId());
            long freeBeds = freeBedsByBuilding.getOrDefault(building.getId(), 0L);
            if (item.quota() == null || item.quota() < 1) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Chỉ tiêu của " + building.getName() + " phải lớn hơn 0");
            }
            if (item.quota() > freeBeds) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Chỉ tiêu của " + building.getName() + " ("
                        + item.quota() + ") vượt quá số giường còn trống của tòa (" + freeBeds + ")");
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
            // Đợt theo kỳ lưu trú: nhận phòng từ ngày bắt đầu ở, không còn thời gian nhận phòng của khóa.
            if (audience.quota() == null || audience.quota() < 1 || audience.quota() > request.totalQuota()) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Chỉ tiêu của khóa " + code + " phải từ 1 đến chỉ tiêu của đợt (" + request.totalQuota() + ")");
            }
            result.add(new RegistrationCampaignAudienceRequest(
                    code, audience.registrationStart(), audience.registrationEnd(), null, null, audience.quota()));
        }
        if (codes.contains(ALL_AUDIENCE) && codes.size() > 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Nhóm \"Tất cả\" (ALL) không dùng chung với các khóa cụ thể");
        }
        return result;
    }

    /** Gán dữ liệu đã kiểm tra vào đợt. */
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
        campaign.setStayTerm(validated.stayTerm());
        campaign.setStayStartDate(validated.stayStart());
        campaign.setStayEndDate(validated.stayTerm().getEndDate());
        campaign.setStayMonths(validated.stayMonths());
    }

    /** Thay danh sách nhóm đối tượng của đợt. */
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

    /** Thay chỉ tiêu theo tòa của đợt. */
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

    /** Đợt trả về cho BQL kèm nhóm đối tượng, chỉ tiêu và mức sử dụng. */
    private RegistrationCampaignResponse toResponse(RegistrationCampaign campaign) {
        List<RegistrationCampaignAudienceRequest> audiences = audienceRepository
                .findByCampaign_IdOrderByRegistrationStartAsc(campaign.getId()).stream()
                .map(audience -> new RegistrationCampaignAudienceRequest(
                        audience.getAudienceCode(), audience.getRegistrationStart(),
                        audience.getRegistrationEnd(), audience.getCheckInStart(),
                        audience.getCheckInEnd(), audience.getQuota()))
                .toList();
        List<RegistrationCampaignBuildingQuotaResponse> buildingQuotas = buildingQuotaRepository
                .findByCampaign_Id(campaign.getId()).stream()
                .map(quota -> new RegistrationCampaignBuildingQuotaResponse(
                        quota.getBuilding().getId(), quota.getBuilding().getName(), quota.getQuota()))
                .toList();
        return new RegistrationCampaignResponse(
                campaign.getId(), campaign.getCode(), campaign.getName(),
                campaign.getRegistrationStart(), campaign.getRegistrationEnd(),
                campaign.getCheckInInstructions(), campaign.getTotalQuota(), campaign.getScopeType(),
                campaign.getSelectedBuildings().stream().map(Building::getId).toList(), audiences,
                campaign.getDescription(), status(campaign, OffsetDateTime.now(ZoneOffset.UTC)),
                registrationRepository.countByCampaign_IdAndStatusIn(campaign.getId(), OCCUPYING_STATUSES),
                registrationRepository.existsByCampaign_Id(campaign.getId()),
                campaign.getCreatedBy(), campaign.getCreatedAt(), campaign.getUpdatedAt(),
                campaign.getClosedEarlyAt(), campaign.getCancelledAt(), campaign.getVersion(),
                buildingQuotas, campaign.getStayStartDate(), campaign.getStayEndDate(), campaign.getStayMonths(),
                stayStatus(campaign, LocalDate.now(VIETNAM_ZONE)), warningsOf(campaign.getStayStartDate()),
                campaign.getStayTerm() != null ? campaign.getStayTerm().getId() : null,
                campaign.getStayTerm() != null ? campaign.getStayTerm().getCode() : null,
                campaign.getStayTerm() != null ? campaign.getStayTerm().getName() : null);
    }

    /** Trạng thái đợt tại thời điểm cho trước: CANCELLED, CLOSED, UPCOMING hoặc OPEN. */
    static String status(RegistrationCampaign campaign, OffsetDateTime now) {
        if (campaign.getCancelledAt() != null) return "CANCELLED";
        if (campaign.getClosedEarlyAt() != null || !now.isBefore(campaign.getRegistrationEnd())) return "CLOSED";
        return now.isBefore(campaign.getRegistrationStart()) ? "UPCOMING" : "OPEN";
    }

    /** Đợt theo id; không thấy thì 404. */
    private RegistrationCampaign findOrThrow(String id) {
        return campaignRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy đợt đăng ký"));
    }

    /** Đợt theo id, khóa ghi; không thấy thì 404. */
    private RegistrationCampaign findForUpdate(String id) {
        return campaignRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy đợt đăng ký"));
    }

    /** Báo lỗi 409 nếu phiên bản gửi lên khác phiên bản hiện tại. */
    private void requireVersion(RegistrationCampaign campaign, RegistrationCampaignSaveRequest request) {
        if (request == null || request.version() == null || request.version() != campaign.getVersion()) {
            throw new ApiException(HttpStatus.CONFLICT, "Đợt đã thay đổi, vui lòng tải lại trước khi lưu");
        }
    }

    /** Mã đợt mới không trùng theo năm. */
    private String generateCode() {
        String year = String.valueOf(LocalDate.now(VIETNAM_ZONE).getYear()).substring(2);
        String code;
        do {
            code = "DK" + year + UUID.randomUUID().toString().replace("-", "")
                    .substring(0, 8).toUpperCase(Locale.ROOT);
        } while (campaignRepository.existsByCode(code));
        return code;
    }

    /** Dữ liệu đợt đã kiểm tra: chỉ tiêu theo tòa, nhóm đối tượng, số tháng ở. */
    private record ValidatedCampaign(
            Map<Building, Integer> buildingQuotas,
            List<RegistrationCampaignAudienceRequest> audiences,
            BigDecimal stayMonths,
            StayTerm stayTerm,
            LocalDate stayStart) {}

    /** Các đợt sinh viên hiện tại được tham gia theo khóa và trạng thái từng đợt. */
    @Transactional(readOnly = true)
    public StudentRegistrationCampaignStateResponse current() {
        Student student = currentUserService.getCurrentStudent();
        String cohort = cohortResolver.cohortOf(student);
        Gender gender = cohortResolver.genderOf(student);
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);

        List<StudentCampaignOptionResponse> options = new ArrayList<>();
        campaignRepository.findOpen(now).forEach(campaign -> options.add(option(campaign, "OPEN", cohort, now)));
        List<RegistrationCampaign> upcoming = campaignRepository.findUpcoming(now);
        upcoming.forEach(campaign -> options.add(option(campaign, "UPCOMING", cohort, now)));

        StudentCampaignOptionResponse firstEligible =
                options.stream().filter(StudentCampaignOptionResponse::eligible).findFirst().orElse(null);
        StudentCampaignOptionResponse firstOpen =
                options.stream().filter(item -> "OPEN".equals(item.state())).findFirst().orElse(null);

        String state;
        String message;
        StudentRegistrationCampaignResponse primary;
        if (firstEligible != null) {
            state = "OPEN";
            message = null;
            primary = firstEligible.campaign();
        } else if (firstOpen != null) {
            state = "NOT_ELIGIBLE";
            message = firstOpen.reason();
            primary = firstOpen.campaign();
        } else if (!upcoming.isEmpty()) {
            RegistrationCampaign next = upcoming.get(0);
            state = "UPCOMING";
            message = "Chưa tới đợt đăng ký, đợt đăng ký gần nhất bắt đầu từ ngày "
                    + formatDate(next.getRegistrationStart()) + " đến ngày " + formatDate(next.getRegistrationEnd());
            primary = options.get(options.size() - upcoming.size()).campaign();
        } else {
            state = "NONE";
            message = "Hiện chưa có đợt đăng ký KTX nào";
            primary = null;
        }
        return new StudentRegistrationCampaignStateResponse(
                state, message, primary, options, cohort, cohortResolver.yearOfStudy(cohort),
                gender != null ? gender.toWireValue() : null);
    }

    /** Một đợt hiển thị cho sinh viên kèm khung thời gian của khóa. */
    private StudentCampaignOptionResponse option(
            RegistrationCampaign campaign, String state, String cohort, OffsetDateTime now) {
        List<RegistrationCampaignAudience> audiences =
                audienceRepository.findByCampaign_IdOrderByRegistrationStartAsc(campaign.getId());
        RegistrationCampaignAudience audience = matchAudience(audiences, cohort);
        RegistrationCampaignService.Usage usage = usageOf(campaign.getId());
        long totalRemaining = Math.max(0, campaign.getTotalQuota() - usage.total().used());
        Long cohortRemaining = audience == null ? null
                : RegistrationCampaignService.ALL_AUDIENCE.equals(audience.getAudienceCode())
                        ? totalRemaining
                        : Math.max(0, audience.getQuota() - usage.cohortUsed(audience.getAudienceCode()));

        String reason = null;
        if (audience == null) {
            reason = cohort == null
                    ? "Hồ sơ của bạn chưa có năm nhập học, vui lòng liên hệ BQL để cập nhật trước khi đăng ký"
                    : "Đợt đăng ký này chỉ dành cho khóa "
                            + RegistrationCampaignService.describeCohorts(audiences)
                            + " (khóa của bạn: " + cohort + ")";
        } else if (now.isBefore(audience.getRegistrationStart())) {
            reason = label(audience) + " mở đăng ký từ " + formatDateTime(audience.getRegistrationStart());
        } else if (!now.isBefore(audience.getRegistrationEnd())) {
            reason = "Thời gian đăng ký của " + label(audience).toLowerCase() + " đã kết thúc";
        } else if (totalRemaining <= 0) {
            reason = "Đợt đăng ký đã đủ chỉ tiêu";
        } else if (cohortRemaining != null && cohortRemaining <= 0) {
            reason = label(audience) + " đã hết lượt đăng ký";
        }

        List<BuildingRemaining> buildings = buildingQuotaRepository.findByCampaign_Id(campaign.getId()).stream()
                .map(quota -> new BuildingRemaining(
                        quota.getBuilding().getId(), quota.getBuilding().getName(), quota.getQuota(),
                        Math.max(0L, quota.getQuota() - usage.buildingUsed(quota.getBuilding().getId()))))
                .toList();

        return new StudentCampaignOptionResponse(
                toResponse(campaign, audiences), state, "OPEN".equals(state) && reason == null, reason,
                audience != null ? toAudience(audience) : null, cohortRemaining, totalRemaining, buildings);
    }

    /** Khóa của sinh viên, hoặc nhóm "ALL" nếu đợt mở cho mọi khóa. */
    static RegistrationCampaignAudience matchAudience(List<RegistrationCampaignAudience> audiences, String cohort) {
        RegistrationCampaignAudience all = null;
        for (RegistrationCampaignAudience audience : audiences) {
            if (RegistrationCampaignService.ALL_AUDIENCE.equalsIgnoreCase(audience.getAudienceCode())) {
                all = audience;
            } else if (cohort != null && cohort.equals(audience.getAudienceCode())) {
                return audience;
            }
        }
        return all;
    }

    /** Nhãn nhóm đối tượng: "Đợt đăng ký" hoặc "Khóa …". */
    private static String label(RegistrationCampaignAudience audience) {
        return RegistrationCampaignService.ALL_AUDIENCE.equals(audience.getAudienceCode())
                ? "Đợt đăng ký" : "Khóa " + audience.getAudienceCode();
    }

    /** Ngày theo giờ Việt Nam. */
    private String formatDate(OffsetDateTime value) {
        return value.atZoneSameInstant(VIETNAM_ZONE).format(DATE_FORMAT);
    }

    /** Ngày giờ theo giờ Việt Nam. */
    private String formatDateTime(OffsetDateTime value) {
        return value.atZoneSameInstant(VIETNAM_ZONE).format(DATE_TIME_FORMAT);
    }

    /** Nhóm đối tượng trả về cho sinh viên. */
    private static StudentRegistrationCampaignAudienceResponse toAudience(RegistrationCampaignAudience audience) {
        return new StudentRegistrationCampaignAudienceResponse(
                audience.getAudienceCode(), audience.getRegistrationStart(), audience.getRegistrationEnd(),
                audience.getCheckInStart(), audience.getCheckInEnd(), audience.getQuota());
    }

    /** Đợt trả về cho sinh viên kèm nhóm đối tượng. */
    private StudentRegistrationCampaignResponse toResponse(
            RegistrationCampaign campaign, List<RegistrationCampaignAudience> audiences) {
        return new StudentRegistrationCampaignResponse(
                campaign.getId(), campaign.getCode(), campaign.getName(),
                campaign.getRegistrationStart(), campaign.getRegistrationEnd(),
                campaign.getCheckInInstructions(), campaign.getScopeType(),
                campaign.getSelectedBuildings().stream().map(Building::getId).toList(),
                audiences.stream().map(RegistrationCampaignService::toAudience).toList(),
                campaign.getDescription(), campaign.getTotalQuota(),
                campaign.getStayStartDate(), campaign.getStayEndDate(), campaign.getStayMonths());
    }
}
