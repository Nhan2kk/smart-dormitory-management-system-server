package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.building.TermFloorGenderResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.building.TermGenderStayTermResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.StayTerm;
import fit.se.smartdormitorymanagementsystemserver.models.StayTermFloorGender;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StayTermFloorGenderRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StayTermRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Phân khu nam/nữ theo kỳ lưu trú.
 * <ul>
 *   <li>Mỗi kỳ chưa bắt đầu có thể đặt giới tính riêng cho từng tầng; tầng không đặt thì theo giới tính mặc định
 *   (giới tính hiện tại của tầng).</li>
 *   <li>Đăng ký vào đợt thuộc kỳ nào thì kiểm tra theo giới tính của kỳ đó, nên đổi giới tính cho kỳ sau được ngay
 *   cả khi tầng còn người ở kỳ hiện tại.</li>
 *   <li>Khi kỳ bắt đầu, hệ thống chép giới tính của kỳ sang giới tính hiện tại của tầng ({@link #applyStartedTerms}).
 *   Từ đó kỳ dùng giới tính hiện tại của tầng như mọi luồng khác.</li>
 * </ul>
 */
@Service
public class TermGenderService {
    private static final Logger log = LoggerFactory.getLogger(TermGenderService.class);
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String DEFAULT = "default";

    private final StayTermFloorGenderRepository overrideRepository;
    private final StayTermRepository termRepository;
    private final FloorRepository floorRepository;
    private final BuildingRepository buildingRepository;
    private final RegistrationRepository registrationRepository;
    private final StudentCohortResolver cohortResolver;
    private final RegistrationCampaignRepository campaignRepository;

    /** Tạo dịch vụ giới tính theo kỳ. */
    public TermGenderService(
            StayTermFloorGenderRepository overrideRepository,
            StayTermRepository termRepository,
            FloorRepository floorRepository,
            BuildingRepository buildingRepository,
            RegistrationRepository registrationRepository,
            StudentCohortResolver cohortResolver,
            RegistrationCampaignRepository campaignRepository) {
        this.overrideRepository = overrideRepository;
        this.termRepository = termRepository;
        this.floorRepository = floorRepository;
        this.buildingRepository = buildingRepository;
        this.registrationRepository = registrationRepository;
        this.cohortResolver = cohortResolver;
        this.campaignRepository = campaignRepository;
    }

    // ── Tra giới tính ──────────────────────────────────────────────────────

    /** Giới tính tầng áp dụng khi đăng ký vào đợt (theo kỳ của đợt). */
    @Transactional(readOnly = true)
    public TermGenders forCampaign(RegistrationCampaign campaign) {
        return campaign == null ? TermGenders.NONE : forTerm(campaign.getStayTerm());
    }

    /** Như {@link #forCampaign}, theo id đợt; id rỗng hoặc không thấy đợt thì không theo kỳ. */
    @Transactional(readOnly = true)
    public TermGenders forCampaignId(String campaignId) {
        if (campaignId == null || campaignId.isBlank()) {
            return TermGenders.NONE;
        }
        return campaignRepository.findById(campaignId.trim()).map(this::forCampaign).orElse(TermGenders.NONE);
    }

    /** Giới tính tầng trong kỳ; kỳ đã bắt đầu (hoặc không có kỳ) thì dùng giới tính hiện tại của tầng. */
    @Transactional(readOnly = true)
    public TermGenders forTerm(StayTerm term) {
        if (term == null || started(term)) {
            return TermGenders.NONE;
        }
        Map<String, Gender> overrides = new HashMap<>();
        overrideRepository.findByTermId(term.getId())
                .forEach(row -> overrides.put(row.getFloor().getId(), row.getGender()));
        return new TermGenders(term.getId(), overrides);
    }

    /** Kỳ đã bắt đầu (tính theo giờ Việt Nam). */
    static boolean started(StayTerm term) {
        return !today().isBefore(term.getStartDate());
    }

    // ── Quản lý giới tính theo kỳ ──────────────────────────────────────────

    /** Các kỳ chưa bắt đầu, sớm nhất trước. */
    @Transactional(readOnly = true)
    public List<TermGenderStayTermResponse> upcomingTerms() {
        LocalDate today = today();
        return termRepository.findAll(Sort.by("startDate")).stream()
                .filter(term -> term.getStartDate().isAfter(today))
                .map(term -> new TermGenderStayTermResponse(
                        term.getId(), term.getCode(), term.getName(), term.getStartDate(), term.getEndDate()))
                .toList();
    }

    /** Giới tính các tầng của tòa trong kỳ. */
    @Transactional(readOnly = true)
    public TermFloorGenderResponse get(String stayTermId, String buildingId) {
        StayTerm term = findTerm(stayTermId);
        Building building = findBuilding(buildingId);
        return toResponse(term, building);
    }

    /**
     * Đặt giới tính các tầng của tòa cho kỳ chưa bắt đầu. {@code genderByFloorId}: "male" | "female" | "none" (không
     * phân khu) | "default" (theo giới tính mặc định). Kiểm tra hết trước khi lưu: tầng đã có đơn của kỳ mà sinh viên
     * khác giới tính mới thì không đổi được. Không kiểm tra người đang ở kỳ hiện tại.
     */
    @Transactional
    public TermFloorGenderResponse update(
            String stayTermId, String buildingId, Map<String, String> genderByFloorId, String actor) {
        StayTerm term = findTerm(stayTermId);
        if (started(term)) {
            throw new ApiException(HttpStatus.CONFLICT,
                    term.getName() + " đã bắt đầu, giới tính đang áp dụng chỉnh ở phần phân khu hiện tại của tòa",
                    "STAY_TERM_STARTED", null);
        }
        Building building = findBuilding(buildingId);
        Map<String, Floor> floors = floorRepository.findByBuildingId(building.getId()).stream()
                .collect(Collectors.toMap(Floor::getId, Function.identity()));
        Map<String, StayTermFloorGender> existing = overrideRepository
                .findByTermIdAndBuildingId(term.getId(), building.getId()).stream()
                .collect(Collectors.toMap(row -> row.getFloor().getId(), Function.identity()));

        // Tầng → giá trị mới; inherit = theo mặc định (xóa dòng của kỳ).
        Map<Floor, Choice> changes = new LinkedHashMap<>();
        genderByFloorId.forEach((floorId, value) -> {
            Floor floor = floors.get(floorId);
            if (floor == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Tầng không thuộc tòa " + building.getName());
            }
            changes.put(floor, Choice.parse(value));
        });

        Map<Floor, Gender> newEffective = new LinkedHashMap<>();
        changes.forEach((floor, choice) -> newEffective.put(floor, choice.inherit() ? floor.getGender() : choice.gender()));
        List<String> blocked = mismatchedFloors(term.getId(), newEffective);
        if (!blocked.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT,
                    String.join(", ", blocked) + " đã có sinh viên khác giới tính đăng ký cho " + term.getName()
                            + ", không thể đổi giới tính của kỳ",
                    "TERM_GENDER_CONFLICT", null);
        }

        changes.forEach((floor, choice) -> {
            StayTermFloorGender row = existing.get(floor.getId());
            if (choice.inherit()) {
                if (row != null) {
                    overrideRepository.delete(row);
                }
                return;
            }
            if (row == null) {
                row = new StayTermFloorGender();
                row.setStayTerm(term);
                row.setFloor(floor);
                row.setCreatedBy(actor);
            }
            row.setGender(choice.gender());
            overrideRepository.save(row);
        });
        overrideRepository.flush();
        return toResponse(term, building);
    }

    /**
     * Chặn đổi giới tính mặc định của tầng khi có đơn ở kỳ chưa bắt đầu (kỳ không đặt giới tính riêng cho tầng, tức
     * đang theo mặc định) mà sinh viên khác giới tính mới. Trả về tên các kỳ bị ảnh hưởng; rỗng = đổi được.
     */
    @Transactional(readOnly = true)
    public List<String> upcomingConflicts(Floor floor, Gender newGender) {
        if (floor.getId() == null || newGender == null) {
            return List.of();
        }
        LocalDate today = today();
        Set<String> overriddenTerms = overrideRepository.findUpcomingByFloorId(floor.getId(), today).stream()
                .map(row -> row.getStayTerm().getId())
                .collect(Collectors.toSet());
        Set<String> terms = new LinkedHashSet<>();
        for (Registration registration : registrationRepository.findInUpcomingTermsOnFloor(
                floor.getId(), today, TermBedPolicy.HOLDING_STATUSES)) {
            StayTerm term = registration.getCampaign().getStayTerm();
            if (!overriddenTerms.contains(term.getId()) && mismatch(registration, newGender)) {
                terms.add(term.getName());
            }
        }
        return List.copyOf(terms);
    }

    /** Xóa giới tính theo kỳ của tầng (trước khi xóa tầng). */
    @Transactional
    public void deleteForFloor(String floorId) {
        overrideRepository.deleteByFloorId(floorId);
    }

    /** Xóa giới tính theo kỳ của kỳ (trước khi xóa kỳ). */
    @Transactional
    public void deleteForTerm(String stayTermId) {
        overrideRepository.deleteByTermId(stayTermId);
    }

    // ── Áp vào giới tính hiện tại khi kỳ bắt đầu ──────────────────────────

    /**
     * Kỳ đã tới ngày bắt đầu: chép giới tính của kỳ sang giới tính hiện tại của tầng (không chặn khi tầng còn người,
     * vì đây là phân khu đã chốt cho kỳ mới) rồi đồng bộ giới tính cấp tòa. Idempotent: dòng đã chép có
     * {@code appliedAt}. Trả về số tầng đã đổi.
     */
    @Transactional
    public int applyStartedTerms(LocalDate today) {
        List<StayTermFloorGender> due = overrideRepository.findDueToApply(today);
        if (due.isEmpty()) {
            return 0;
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Set<Building> buildings = new LinkedHashSet<>();
        int changed = 0;
        // Theo ngày bắt đầu kỳ tăng dần: kỳ mới hơn ghi đè kỳ cũ nếu cùng chạy một lượt.
        for (StayTermFloorGender row : due) {
            Floor floor = row.getFloor();
            if (floor.getGender() != row.getGender()) {
                log.info("Áp giới tính kỳ {} cho tầng {}: {} → {}", row.getStayTerm().getCode(), floor.getId(),
                        floor.getGender(), row.getGender());
                floor.setGender(row.getGender());
                floorRepository.save(floor);
                buildings.add(floor.getBuilding());
                changed++;
            }
            row.setAppliedAt(now);
            overrideRepository.save(row);
        }
        buildings.forEach(this::syncBuildingGender);
        return changed;
    }

    /** Mọi tầng cùng nam/nữ → tòa nam/nữ; ngược lại → phân khu theo từng tầng. */
    private void syncBuildingGender(Building building) {
        List<Gender> genders = floorRepository.findByBuildingId(building.getId()).stream()
                .map(Floor::getGender).distinct().toList();
        Gender gender = genders.size() == 1 ? genders.get(0) : null;
        if (building.getGender() != gender) {
            building.setGender(gender);
            buildingRepository.save(building);
        }
    }

    // ── Nội bộ ─────────────────────────────────────────────────────────────

    /** Tên các tầng có đơn của kỳ mà sinh viên khác giới tính mới (giới tính null = không phân khu, không chặn). */
    private List<String> mismatchedFloors(String termId, Map<Floor, Gender> newEffective) {
        Map<String, Floor> restricted = new HashMap<>();
        newEffective.forEach((floor, gender) -> {
            if (gender != null) {
                restricted.put(floor.getId(), floor);
            }
        });
        if (restricted.isEmpty()) {
            return List.of();
        }
        Set<String> blocked = new LinkedHashSet<>();
        for (Registration registration : registrationRepository.findInTermOnFloors(
                termId, restricted.keySet(), TermBedPolicy.HOLDING_STATUSES)) {
            Floor floor = restricted.get(registration.getBed().getRoom().getFloor().getId());
            if (floor != null && mismatch(registration, newEffective.get(floor))) {
                blocked.add(floor.getName());
            }
        }
        return new ArrayList<>(blocked);
    }

    /** Sinh viên của đơn khác giới tính {@code gender} (chưa có giới tính cũng tính là không khớp). */
    private boolean mismatch(Registration registration, Gender gender) {
        return cohortResolver.genderOf(registration.getStudent()) != gender;
    }

    /** Giới tính các tầng của tòa trong kỳ kèm số đơn của kỳ trên từng tầng. */
    private TermFloorGenderResponse toResponse(StayTerm term, Building building) {
        List<Floor> floors = floorRepository.findByBuildingId(building.getId()).stream()
                .sorted(Comparator.comparing(Floor::getName))
                .toList();
        Map<String, StayTermFloorGender> overrides = overrideRepository
                .findByTermIdAndBuildingId(term.getId(), building.getId()).stream()
                .collect(Collectors.toMap(row -> row.getFloor().getId(), Function.identity()));
        Map<String, Long> registrations = floors.isEmpty() ? Map.of()
                : registrationRepository.findInTermOnFloors(term.getId(),
                                floors.stream().map(Floor::getId).toList(), TermBedPolicy.HOLDING_STATUSES)
                        .stream()
                        .collect(Collectors.groupingBy(
                                registration -> registration.getBed().getRoom().getFloor().getId(),
                                Collectors.counting()));
        boolean started = started(term);
        List<TermFloorGenderResponse.Item> items = floors.stream().map(floor -> {
            StayTermFloorGender row = overrides.get(floor.getId());
            // Kỳ đã bắt đầu: giới tính của kỳ đã chép sang tầng, giới tính áp dụng là giới tính hiện tại.
            Gender effective = row == null || started ? floor.getGender() : row.getGender();
            return new TermFloorGenderResponse.Item(
                    floor.getId(), floor.getName(), wire(floor.getGender()),
                    row == null ? null : row.getGender() == null ? "none" : wire(row.getGender()),
                    wire(effective),
                    registrations.getOrDefault(floor.getId(), 0L).intValue());
        }).toList();
        return new TermFloorGenderResponse(term.getId(), term.getName(), term.getStartDate(), term.getEndDate(),
                started, building.getId(), building.getName(), items);
    }

    private StayTerm findTerm(String id) {
        return termRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy kỳ lưu trú"));
    }

    private Building findBuilding(String id) {
        return buildingRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy tòa"));
    }

    private static String wire(Gender gender) {
        return gender == null ? null : gender.toWireValue();
    }

    private static LocalDate today() {
        return LocalDate.now(VIETNAM_ZONE);
    }

    /** Giá trị chọn cho tầng trong kỳ: theo mặc định, hoặc nam/nữ/không phân khu (gender null). */
    private record Choice(boolean inherit, Gender gender) {
        static Choice parse(String value) {
            String normalized = value == null ? DEFAULT : value.trim().toLowerCase(Locale.ROOT);
            if (normalized.isEmpty() || DEFAULT.equals(normalized)) {
                return new Choice(true, null);
            }
            if ("none".equals(normalized)) {
                return new Choice(false, null);
            }
            Gender gender = Gender.parse(normalized);
            if (gender == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "gender phải là male, female, none hoặc default");
            }
            return new Choice(false, gender);
        }
    }
}
