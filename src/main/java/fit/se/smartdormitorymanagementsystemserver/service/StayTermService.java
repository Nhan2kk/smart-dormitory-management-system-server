package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.stayterm.StayTermResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.stayterm.StayTermSaveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.stayterm.StayTermSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.StayTermType;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.StayTerm;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StayTermFloorGenderRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StayTermRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quản lý kỳ lưu trú theo năm học/học kỳ. Các kỳ không trùng, không cắt nhau (được liền nhau); kỳ đã có đợt đăng
 * ký thì không xóa được và không được sửa ngày làm đợt nằm ngoài kỳ.
 */
@Service
public class StayTermService {
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Pattern ACADEMIC_YEAR = Pattern.compile("^(\\d{4})-(\\d{4})$");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final StayTermRepository termRepository;
    private final RegistrationCampaignRepository campaignRepository;
    private final CurrentUserService currentUserService;
    private final AuditLogService auditLogService;
    private final StayTermFloorGenderRepository floorGenderRepository;

    /** Tạo dịch vụ kỳ lưu trú. */
    public StayTermService(
            StayTermRepository termRepository,
            RegistrationCampaignRepository campaignRepository,
            CurrentUserService currentUserService,
            AuditLogService auditLogService,
            StayTermFloorGenderRepository floorGenderRepository) {
        this.termRepository = termRepository;
        this.campaignRepository = campaignRepository;
        this.currentUserService = currentUserService;
        this.auditLogService = auditLogService;
        this.floorGenderRepository = floorGenderRepository;
    }

    /** Tìm kỳ theo từ khóa, năm học, trạng thái; phân trang. */
    @Transactional(readOnly = true)
    public PageResponse<StayTermResponse> search(StayTermSearchRequest request) {
        int page = request != null && request.page() != null ? request.page() : 0;
        int size = request != null && request.size() != null ? request.size() : 20;
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trang hoặc số dòng không hợp lệ");
        }
        LocalDate today = LocalDate.now(VIETNAM_ZONE);
        Specification<StayTerm> spec = (root, query, cb) -> cb.conjunction();
        if (request != null) {
            if (request.keyword() != null && !request.keyword().isBlank()) {
                String pattern = "%" + request.keyword().trim().toLowerCase(Locale.ROOT) + "%";
                spec = spec.and((root, query, cb) -> cb.or(
                        cb.like(cb.lower(root.get("code")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern)));
            }
            if (request.academicYear() != null && !request.academicYear().isBlank()) {
                String year = request.academicYear().trim();
                spec = spec.and((root, query, cb) -> cb.equal(root.get("academicYear"), year));
            }
            String status = request.status() == null ? "ALL" : request.status().trim().toUpperCase(Locale.ROOT);
            spec = switch (status) {
                case "ALL", "" -> spec;
                case "UPCOMING" -> spec.and((root, query, cb) -> cb.greaterThan(root.get("startDate"), today));
                case "IN_TERM" -> spec.and((root, query, cb) -> cb.and(
                        cb.lessThanOrEqualTo(root.get("startDate"), today),
                        cb.greaterThanOrEqualTo(root.get("endDate"), today)));
                case "ENDED" -> spec.and((root, query, cb) -> cb.lessThan(root.get("endDate"), today));
                default -> throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái lọc không hợp lệ");
            };
        }
        Sort sort = ListSort.resolve(
                request == null ? null : request.sortBy(), request == null ? null : request.sortDirection(),
                Map.of("code", "code", "name", "name", "academicYear", "academicYear", "startDate", "startDate",
                        "endDate", "endDate"),
                Sort.by(Sort.Direction.DESC, "startDate"));
        return PageResponse.from(termRepository.findAll(spec, PageRequest.of(page, size, sort))
                .map(term -> toResponse(term, today)));
    }

    /** Chi tiết một kỳ. */
    @Transactional(readOnly = true)
    public StayTermResponse details(String id) {
        return toResponse(findOrThrow(id), LocalDate.now(VIETNAM_ZONE));
    }

    /** Tạo kỳ lưu trú mới. */
    @Transactional
    public StayTermResponse create(StayTermSaveRequest request) {
        Validated validated = validate(request, null);
        StayTerm term = new StayTerm();
        term.setCreatedBy(currentUserService.getCurrentUser().getUsername());
        apply(term, request, validated);
        term = termRepository.saveAndFlush(term);
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.REGISTRATION_CATEGORY, "TAO_KY_LUU_TRU", "Tạo kỳ lưu trú", "STAY_TERM",
                term.getId(), term.getName(), null,
                Map.of("code", term.getCode(), "startDate", term.getStartDate().toString(),
                        "endDate", term.getEndDate().toString()),
                currentUserService.getCurrentUser(), Map.of());
        return toResponse(term, LocalDate.now(VIETNAM_ZONE));
    }

    /** Sửa kỳ lưu trú (kiểm tra phiên bản; đợt đã gắn kỳ phải còn nằm trong kỳ). */
    @Transactional
    public StayTermResponse update(String id, StayTermSaveRequest request) {
        StayTerm term = findOrThrow(id);
        if (request == null || request.version() == null || request.version() != term.getVersion()) {
            throw new ApiException(HttpStatus.CONFLICT, "Kỳ lưu trú đã được người khác cập nhật, vui lòng tải lại");
        }
        Validated validated = validate(request, id);
        List<Object[]> range = campaignRepository.findStayRangeOfTerm(id);
        if (!range.isEmpty() && range.get(0)[0] != null) {
            LocalDate earliest = (LocalDate) range.get(0)[0];
            LocalDate latest = (LocalDate) range.get(0)[1];
            if (earliest.isBefore(request.startDate()) || latest.isAfter(request.endDate())) {
                throw new ApiException(HttpStatus.CONFLICT,
                        "Kỳ đã có đợt đăng ký ở từ " + earliest.format(DATE_FORMAT) + " đến "
                                + latest.format(DATE_FORMAT) + "; ngày của kỳ phải bao trọn khoảng này");
            }
        }
        Map<String, Object> before = Map.of("startDate", term.getStartDate().toString(),
                "endDate", term.getEndDate().toString(), "name", term.getName());
        apply(term, request, validated);
        termRepository.saveAndFlush(term);
        campaignRepository.findActiveByStayTerm(id).forEach(campaign -> {
            if (!term.getEndDate().equals(campaign.getStayEndDate())) {
                campaign.setStayEndDate(term.getEndDate());
                campaign.setStayMonths(StayPeriodCalculator.monthsInclusive(
                        campaign.getStayStartDate(), term.getEndDate()));
            }
        });
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.REGISTRATION_CATEGORY, "SUA_KY_LUU_TRU", "Sửa kỳ lưu trú", "STAY_TERM", id,
                term.getName(), before,
                Map.of("startDate", term.getStartDate().toString(), "endDate", term.getEndDate().toString(),
                        "name", term.getName()),
                currentUserService.getCurrentUser(), Map.of());
        return toResponse(term, LocalDate.now(VIETNAM_ZONE));
    }

    /** Xóa kỳ chưa có đợt đăng ký nào. */
    @Transactional
    public void delete(String id) {
        StayTerm term = findOrThrow(id);
        if (campaignRepository.countByStayTerm_Id(id) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Kỳ đã có đợt đăng ký, không thể xóa");
        }
        campaignRepository.detachDeletedFromStayTerm(id);
        floorGenderRepository.deleteByTermId(id);
        termRepository.delete(term);
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.REGISTRATION_CATEGORY, "XOA_KY_LUU_TRU", "Xóa kỳ lưu trú", "STAY_TERM", id,
                term.getName(), Map.of("code", term.getCode()), null, currentUserService.getCurrentUser(), Map.of());
    }

    /** Kỳ theo id; không có thì 404. */
    @Transactional(readOnly = true)
    public StayTerm findOrThrow(String id) {
        if (id == null || id.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thiếu mã kỳ lưu trú");
        }
        return termRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy kỳ lưu trú"));
    }

    /** Kỳ bắt đầu ngay sau kỳ {@code term} (kỳ kế tiếp), nếu có. */
    @Transactional(readOnly = true)
    public java.util.Optional<StayTerm> nextOf(StayTerm term) {
        return termRepository.findFirstByStartDateAfterOrderByStartDateAsc(term.getEndDate());
    }

    /** Trạng thái kỳ theo ngày Việt Nam: UPCOMING | IN_TERM | ENDED. */
    static String status(StayTerm term, LocalDate today) {
        if (today.isBefore(term.getStartDate())) {
            return "UPCOMING";
        }
        return today.isAfter(term.getEndDate()) ? "ENDED" : "IN_TERM";
    }

    /** Tên mặc định theo loại kỳ: "Năm học 2026-2027", "Học kỳ 1 năm học 2026-2027", "Học kỳ hè 2027". */
    static String defaultName(StayTermType type, String academicYear) {
        return switch (type) {
            case FULL_YEAR -> "Năm học " + academicYear;
            case SUMMER -> "Học kỳ hè " + academicYear.substring(5);
            default -> type.label() + " năm học " + academicYear;
        };
    }

    private record Validated(String academicYear, String code, BigDecimal months) {}

    /** Kiểm tra năm học, ngày kỳ (≥ 1 tháng, nằm quanh năm học) và không trùng/cắt kỳ khác. */
    private Validated validate(StayTermSaveRequest request, String selfId) {
        if (request == null || request.academicYear() == null || request.academicYear().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Vui lòng nhập năm học");
        }
        String academicYear = request.academicYear().trim();
        Matcher matcher = ACADEMIC_YEAR.matcher(academicYear);
        if (!matcher.matches() || Integer.parseInt(matcher.group(2)) != Integer.parseInt(matcher.group(1)) + 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Năm học phải có dạng yyyy-yyyy liên tiếp, vd 2026-2027");
        }
        if (request.termType() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Vui lòng chọn loại kỳ");
        }
        if (request.name() != null && request.name().trim().length() > 255) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tên kỳ không được vượt quá 255 ký tự");
        }
        if (request.startDate() == null || request.endDate() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Vui lòng nhập ngày bắt đầu và ngày kết thúc kỳ");
        }
        if (!request.endDate().isAfter(request.startDate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ngày kết thúc kỳ phải sau ngày bắt đầu kỳ");
        }
        BigDecimal months = StayPeriodCalculator.monthsInclusive(request.startDate(), request.endDate());
        if (months.compareTo(BigDecimal.ONE) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Kỳ lưu trú phải dài ít nhất 1 tháng");
        }
        int firstYear = Integer.parseInt(matcher.group(1));
        if (request.startDate().getYear() < firstYear || request.endDate().getYear() > firstYear + 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ngày của kỳ phải nằm trong năm học " + academicYear);
        }
        termRepository.findByAcademicYearAndTermType(academicYear, request.termType())
                .filter(other -> !other.getId().equals(selfId))
                .ifPresent(other -> {
                    throw new ApiException(HttpStatus.CONFLICT,
                            "Năm học " + academicYear + " đã có kỳ " + request.termType().label() + " (" + other.getCode() + ")");
                });
        List<StayTerm> overlapping = termRepository.findOverlapping(request.startDate(), request.endDate(), selfId);
        if (!overlapping.isEmpty()) {
            StayTerm other = overlapping.get(0);
            throw new ApiException(HttpStatus.CONFLICT,
                    "Kỳ lưu trú trùng với " + other.getName() + " (" + other.getStartDate().format(DATE_FORMAT)
                            + " – " + other.getEndDate().format(DATE_FORMAT) + ")",
                    "STAY_TERM_OVERLAP", null, Map.of("overlappingCodes",
                            overlapping.stream().map(StayTerm::getCode).toList()));
        }
        String code = "KLT-" + academicYear + "-" + request.termType().shortCode();
        return new Validated(academicYear, code, months);
    }

    private static void apply(StayTerm term, StayTermSaveRequest request, Validated validated) {
        term.setAcademicYear(validated.academicYear());
        term.setTermType(request.termType());
        term.setCode(validated.code());
        term.setName(request.name() == null || request.name().isBlank()
                ? defaultName(request.termType(), validated.academicYear()) : request.name().trim());
        term.setStartDate(request.startDate());
        term.setEndDate(request.endDate());
        term.setDescription(request.description());
    }

    private StayTermResponse toResponse(StayTerm term, LocalDate today) {
        return new StayTermResponse(
                term.getId(), term.getCode(), term.getName(), term.getAcademicYear(), term.getTermType(),
                term.getStartDate(), term.getEndDate(),
                StayPeriodCalculator.monthsInclusive(term.getStartDate(), term.getEndDate()),
                status(term, today), campaignRepository.countByStayTerm_Id(term.getId()), term.getDescription(),
                term.getCreatedBy(), term.getCreatedAt(), term.getUpdatedAt(), term.getVersion());
    }
}
