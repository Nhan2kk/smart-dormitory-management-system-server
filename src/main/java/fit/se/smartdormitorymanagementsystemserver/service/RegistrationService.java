package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.config.SepayProperties;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.payment.RegistrationPaymentEvent;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.BedAvailabilityDtos.BedAvailabilitySnapshot;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.BedAvailabilityDtos.BedHoldResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationPricePreviewResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationRepresentativeDtos.*;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.PaymentAttemptStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.PricingPeriod;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationCampaignScopeType;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignAudience;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationPaymentAttempt;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.*;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignAudienceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationPaymentAttemptRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.service.payment.RegistrationPaymentPublisher;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.data.domain.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Đăng ký KTX: chọn/giữ giường, tạo đơn, thanh toán, hủy, duyệt/từ chối, hết hạn và tra cứu. */
@Service
public class RegistrationService {
    private final SnapshotLocationResolver locations;

    private static final List<RegistrationStatus> ACTIVE_STATUSES =
            List.of(RegistrationStatus.PENDING_PAYMENT, RegistrationStatus.PAID, RegistrationStatus.APPROVED);
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    /**
     * Cột tính toán của bảng người đại diện: tên người đại diện phòng (tài khoản điện nước phòng) và
     * sinh viên có đang ở giường của phòng hay không (đang ở trước khi tăng dần).
     */
    private static final ComputedSort<Registration> REPRESENTATIVE_SORT = new ComputedSort<Registration>()
            .with("representative", (root, query, cb) -> {
                var sub = query.subquery(String.class);
                var account = sub.from(RoomUtilityAccount.class);
                return sub.select(account.get("representative").get("fullName"))
                        .where(cb.equal(account.get("room"), root.get("bed").get("room")));
            })
            .with("resident", (root, query, cb) -> {
                var sub = query.subquery(Integer.class);
                var bed = sub.from(Bed.class);
                sub.select(cb.literal(1)).where(
                        cb.equal(bed.get("room"), root.get("bed").get("room")),
                        cb.equal(bed.get("status"), BedStatus.OCCUPIED),
                        cb.equal(bed.get("student"), root.get("student")));
                return cb.<Integer>selectCase().when(cb.exists(sub), 0).otherwise(1);
            });

    private final RegistrationRepository registrationRepository;
    private final RegistrationCampaignRepository campaignRepository;
    private final RegistrationCampaignAudienceRepository campaignAudienceRepository;
    private final BuildingRepository buildingRepository;
    private final FloorRepository floorRepository;
    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;
    private final StudentRepository studentRepository;
    private final CurrentUserService currentUserService;
    private final ResidencyRecordService residencyRecordService;
    private final CheckInRecordFactory checkInRecordFactory;
    private final AuditLogService auditLogService;
    private final BusinessNotifier notifier;
    private final DormSettlementService dormSettlementService;
    private final CampaignQuotaPolicy quotaPolicy;
    private final StudentCohortResolver cohortResolver;
    /** Thời gian chờ thanh toán sau khi đăng ký, vd. 24h, 30m, 3m. */
    private final Duration paymentDeadline;
    private final RegistrationPaymentAttemptRepository paymentAttempts;
    private final RegistrationPaymentPublisher paymentPublisher;
    private final SepayProperties sepayProperties;
    private final BedAvailabilityService bedAvailability;
    private final TermBedPolicy termBedPolicy;
    private final TermGenderService termGenderService;
    private final StayTermHandover stayTermHandover;

    private final UserRepository userRepository;
    private final RoomUtilityAccountRepository roomUtilityAccountRepository;
    private final StayTermRepository stayTermRepository;

    /** Thời gian giữ chỗ chờ thanh toán sau khi đăng ký (cấu hình app.registration.payment-deadline). */
    public Duration paymentDeadline() {
        return paymentDeadline;
    }

    /** Tạo dịch vụ đăng ký KTX. */
    public RegistrationService(SnapshotLocationResolver locations,
            RegistrationRepository registrationRepository,
            RegistrationCampaignRepository campaignRepository,
            RegistrationCampaignAudienceRepository campaignAudienceRepository,
            BuildingRepository buildingRepository,
            FloorRepository floorRepository,
            RoomRepository roomRepository,
            BedRepository bedRepository,
            StudentRepository studentRepository,
            CurrentUserService currentUserService,
            ResidencyRecordService residencyRecordService,
            CheckInRecordFactory checkInRecordFactory,
            AuditLogService auditLogService,
            BusinessNotifier notifier,
            DormSettlementService dormSettlementService,
            CampaignQuotaPolicy quotaPolicy,
            StudentCohortResolver cohortResolver,
            RegistrationPaymentAttemptRepository paymentAttempts,
            RegistrationPaymentPublisher paymentPublisher,
            SepayProperties sepayProperties,
            BedAvailabilityService bedAvailability,
            TermBedPolicy termBedPolicy,
            TermGenderService termGenderService,
            StayTermHandover stayTermHandover,
            UserRepository userRepository, RoomUtilityAccountRepository roomUtilityAccountRepository,
            StayTermRepository stayTermRepository,
            @Value("${app.registration.payment-deadline:${app.registration.payment-deadline-hours:24}h}")
                    String paymentDeadline) {
        this.locations = locations;
        this.userRepository = userRepository;
        this.roomUtilityAccountRepository = roomUtilityAccountRepository;
        this.stayTermRepository = stayTermRepository;
        this.registrationRepository = registrationRepository;
        this.campaignRepository = campaignRepository;
        this.campaignAudienceRepository = campaignAudienceRepository;
        this.buildingRepository = buildingRepository;
        this.floorRepository = floorRepository;
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
        this.studentRepository = studentRepository;
        this.currentUserService = currentUserService;
        this.residencyRecordService = residencyRecordService;
        this.checkInRecordFactory = checkInRecordFactory;
        this.auditLogService = auditLogService;
        this.notifier = notifier;
        this.dormSettlementService = dormSettlementService;
        this.quotaPolicy = quotaPolicy;
        this.cohortResolver = cohortResolver;
        this.paymentDeadline = DurationStyle.detectAndParse(paymentDeadline);
        this.paymentAttempts = paymentAttempts;
        this.paymentPublisher = paymentPublisher;
        this.sepayProperties = sepayProperties;
        this.bedAvailability = bedAvailability;
        this.termBedPolicy = termBedPolicy;
        this.termGenderService = termGenderService;
        this.stayTermHandover = stayTermHandover;
    }

    /** Tạo đơn đăng ký cho giường đang giữ (kiểm tra đợt, giới tính, công nợ, đơn trùng) và chờ thanh toán. */
    @Transactional
    public RegistrationResponse create(RegistrationRequest requestDto) {
        Student student = currentUserService.getCurrentStudent();
        // Sinh viên đã trả phòng nhưng còn công nợ chưa được đăng ký lại cho đến khi thanh toán hết.
        dormSettlementService.requireClearedForRegistration(student);

        RegistrationCampaign campaign = lockForRegistration(requestDto.campaignId(), student);
        requireCanRegister(student.getId(), campaign);
        String cohort = cohortResolver.cohortOf(student);
        RegistrationCampaignAudience audience = requireOpenAudience(campaign, cohort);

        Bed bed = requireBedAt(requestDto);
        quotaPolicy.requireAvailable(campaign, audience, bed.getRoom().getBuilding());
        Registration saved = reserve(student, campaign, audience, bed, requestDto.pricingPeriod());
        notifyStudent(saved, "SUBMITTED", "Đăng ký KTX đã được ghi nhận", payBefore(saved), NotifyKind.INFO);
        auditCreated(saved, student);
        return RegistrationResponse.from(locations, saved);
    }

    /**
     * Khóa đợt rồi khóa sinh viên trước khi kiểm tra và tạo đơn: đơn cùng đợt xử lý tuần tự nên không vượt chỉ tiêu, và
     * một sinh viên không có hai đơn ở hai đợt cùng lúc.
     */
    RegistrationCampaign lockForRegistration(String campaignId, Student student) {
        RegistrationCampaign campaign = campaignRepository
                .findByIdForUpdate(campaignId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy đợt đăng ký"));
        studentRepository.lockById(student.getId());
        return campaign;
    }

    /** Giường đã chọn (khóa ghi); tòa/tầng/phòng gửi lên phải khớp vị trí thật của giường. */
    private Bed requireBedAt(RegistrationRequest request) {
        Building building = buildingRepository
                .findById(request.buildingId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy tòa"));
        Floor floor = floorRepository
                .findById(request.floorId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy tầng"));
        if (!floor.getBuilding().getId().equals(building.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tầng không thuộc tòa đã chọn");
        }
        Room room = roomRepository
                .findById(request.roomId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy phòng"));
        if (!room.getFloor().getId().equals(floor.getId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Phòng không thuộc tầng đã chọn");
        }
        return bedRepository
                .findByIdForUpdate(request.bedId())
                .filter(bed -> bed.getRoom().getId().equals(room.getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy giường"));
    }

    /**
     * Tạo đơn chờ thanh toán và giữ giường cho sinh viên (dùng chung cho sinh viên tự đăng ký và nhân viên đăng ký
     * hộ): kiểm tra phạm vi tòa, giới tính và giường. Nơi gọi đang khóa đợt, sinh viên và giường, đã
     * xử lý thời gian đăng ký, điều kiện của sinh viên và chỉ tiêu, và tự gửi thông báo.
     */
    Registration reserve(Student student, RegistrationCampaign campaign, RegistrationCampaignAudience audience,
            Bed bed, String pricingPeriod) {
        Room room = bed.getRoom();
        Floor floor = room.getFloor();
        Building building = floor.getBuilding();
        if (!inScope(campaign, building)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tòa không thuộc phạm vi đợt đăng ký");
        }
        requireGenderMatch(student, floor, campaign);
        // Giường Trống, hoặc (đợt theo kỳ) giường sẽ trống trước ngày bắt đầu kỳ và chưa ai đặt cho đợt này.
        boolean preBooked = bed.getStatus() != BedStatus.AVAILABLE;
        if (preBooked && termBedPolicy.preBookableFrom(bed, campaign) == null) {
            throw new ApiException(HttpStatus.CONFLICT, "Giường đã được chọn bởi sinh viên khác");
        }
        if (registrationRepository.existsByBedIdAndCampaign_IdAndStatusIn(bed.getId(), campaign.getId(), ACTIVE_STATUSES)) {
            throw new ApiException(HttpStatus.CONFLICT, "Giường đã được đặt cho đợt này", "BED_TAKEN", null);
        }
        if (bedAvailability.heldByOther(bed.getId(), student.getId())) {
            throw new ApiException(HttpStatus.CONFLICT, "Giường đang được sinh viên khác chọn", "BED_HELD", null);
        }

        Registration registration = new Registration();
        registration.setStudent(student);
        registration.setCampaign(campaign);
        registration.setCohort(audience.getAudienceCode());
        registration.setBuilding(building);
        registration.setFloor(floor);

        registration.setBed(bed);
        if (campaign.hasStayTerm()) {
            // Kỳ lưu trú cố định: số tiền chốt ngay lúc gửi đăng ký (thanh toán sau vẫn giữ số tiền này).
            PricePreview price = pricePreview(campaign, room, today());
            registration.setStayStartDate(price.stayStartDate());
            registration.setStayEndDate(price.stayEndDate());
            registration.setTotalMonths(price.totalMonths());
            registration.setBilledMonths(price.billedMonths());
            registration.setMonthlyPrice(price.monthlyPrice());
            registration.setTotalAmount(price.totalAmount());
        } else {
            PricingPeriod period = parsePricingPeriod(pricingPeriod);
            registration.setPricingPeriod(period);
            // Chốt luôn giá tháng lúc đăng ký: đổi giá tòa/tầng/phòng sau này không làm đổi tiền của đơn đã tạo.
            registration.setMonthlyPrice(room.getPrice() != null ? room.getPrice() : BigDecimal.ZERO);
            registration.setTotalAmount(computeTotalAmount(room, period));
        }
        registration.setStatus(RegistrationStatus.PENDING_PAYMENT);
        registration.setPaymentDeadline(OffsetDateTime.now(ZoneOffset.UTC).plus(paymentDeadline));
        Registration saved = registrationRepository.save(registration);

        // Đặt trước giường đang có người: không đổi trạng thái giường, bàn giao vào ngày bắt đầu ở.
        if (!preBooked) {
            bed.setStatus(BedStatus.RESERVED);
            bed.setStudent(student);
            bedRepository.save(bed);
        }
        bedAvailability.consume(student.getId(), bed.getId());
        return saved;
    }

    /** Tòa thuộc phạm vi đợt đăng ký. */
    static boolean inScope(RegistrationCampaign campaign, Building building) {
        return campaign.getScopeType() != RegistrationCampaignScopeType.SELECTED_BUILDINGS
                || campaign.getSelectedBuildings().stream()
                        .anyMatch(selected -> selected.getId().equals(building.getId()));
    }

    /** Câu nhắc hạn thanh toán trong thông báo, vd "Vui lòng thanh toán trước 10:30 05/12/2026.". */
    static String payBefore(Registration registration) {
        return "Vui lòng thanh toán trước " + registration.getPaymentDeadline()
                .atZoneSameInstant(VIETNAM_ZONE)
                .format(DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")) + ".";
    }

    /** Ghi nhật ký tạo đơn; {@code actor} là sinh viên hoặc nhân viên đăng ký hộ. */
    void auditCreated(Registration registration, User actor) {
        auditRegistration(
                "TAO_DANG_KY_KTX",
                "Tạo đăng ký ký túc xá",
                registration,
                null,
                registrationState(registration),
                actor,
                Map.of("studentId", registration.studentId()));
    }

    /**
     * Sinh viên bấm chọn giường: giữ tạm để người khác không chọn trùng (gọi lại để gia hạn). Chỉ giữ được giường
     * còn trống, phòng không bảo trì, tầng đúng giới tính và khi sinh viên chưa có đăng ký đang hoạt động.
     */
    @Transactional(readOnly = true)
    public BedHoldResponse holdBed(String bedId, boolean renew) {
        return holdBed(bedId, renew, null);
    }

    /** {@code campaignId}: đợt đang đăng ký — đợt theo kỳ cho giữ cả giường đặt trước được. */
    @Transactional(readOnly = true)
    public BedHoldResponse holdBed(String bedId, boolean renew, String campaignId) {
        Student student = currentUserService.getCurrentStudent();
        RegistrationCampaign campaign = campaignId == null || campaignId.isBlank() ? null
                : campaignRepository.findById(campaignId).orElse(null);
        requireCanRegister(student.getId(), campaign);
        Bed bed = bedRepository.findById(bedId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy giường"));
        boolean selectable = bed.getStatus() == BedStatus.AVAILABLE
                || termBedPolicy.preBookableFrom(bed, campaign) != null;
        if (!selectable || bed.getRoom().getStatus() == RoomStatus.MAINTENANCE
                || (campaign != null && registrationRepository.existsByBedIdAndCampaign_IdAndStatusIn(
                        bed.getId(), campaign.getId(), ACTIVE_STATUSES))) {
            throw new ApiException(HttpStatus.CONFLICT, "Giường đã được chọn bởi sinh viên khác", "BED_TAKEN", null);
        }
        requireGenderMatch(student, bed.getRoom().getFloor(), campaign);
        return bedAvailability.hold(student.getId(), bed.getId(), renew);
    }

    /** Bỏ giữ giường của sinh viên hiện tại. */
    public void releaseBedHold() {
        bedAvailability.release(currentUserService.getCurrentStudent().getId());
    }

    /** Ảnh chụp giường chọn được, không theo đợt. */
    @Transactional(readOnly = true)
    public BedAvailabilitySnapshot availability() {
        return availability(null);
    }

    /**
     * Ảnh chụp giường chọn được; với đợt theo kỳ, cộng thêm giường đặt trước được (kèm ngày trống) và đếm giường theo
     * giới tính của kỳ.
     */
    @Transactional(readOnly = true)
    public BedAvailabilitySnapshot availability(String campaignId) {
        Student student = currentUserService.getCurrentStudent();
        RegistrationCampaign campaign = campaignId == null || campaignId.isBlank() ? null
                : campaignRepository.findById(campaignId).orElse(null);
        return bedAvailability.snapshot(
                student.getId(), cohortResolver.genderOf(student), termBedPolicy.preBookableBeds(campaign),
                termGenderService.forCampaign(campaign));
    }

    /**
     * Xem trước kỳ lưu trú và số tiền trước khi gửi đăng ký (không lưu): số tháng phải đóng theo quy tắc 15 ngày,
     * cách tính và số tiền = giá tháng của phòng × số tháng phải đóng.
     */
    @Transactional(readOnly = true)
    public RegistrationPricePreviewResponse previewPrice(String campaignId, String roomId) {
        currentUserService.getCurrentStudent();
        RegistrationCampaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy đợt đăng ký"));
        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy phòng"));
        if (!campaign.hasStayTerm()) {
            throw new ApiException(HttpStatus.CONFLICT, "Đợt đăng ký không có kỳ lưu trú cố định");
        }
        PricePreview price = pricePreview(campaign, room, today());
        return new RegistrationPricePreviewResponse(
                campaign.getId(), room.getId(), campaign.getStayStartDate(), campaign.getStayEndDate(),
                price.stayStartDate(), price.totalMonths(), price.billedMonths(), price.monthlyPrice(),
                price.totalAmount(), price.beforeTerm(), price.explanation(), today());
    }

    /** Xem trước giá: ngày ở, số tháng, số tháng tính tiền, đơn giá, tổng tiền và diễn giải. */
    record PricePreview(
            LocalDate stayStartDate, LocalDate stayEndDate, BigDecimal totalMonths, BigDecimal billedMonths,
            BigDecimal monthlyPrice, BigDecimal totalAmount, boolean beforeTerm, String explanation) {}

    /** Tính giá theo kỳ ở của đợt và ngày đăng ký. */
    static PricePreview pricePreview(RegistrationCampaign campaign, Room room, LocalDate registrationDate) {
        LocalDate termStart = campaign.getStayStartDate();
        LocalDate termEnd = campaign.getStayEndDate();
        BigDecimal totalMonths = StayPeriodCalculator.monthsInclusive(termStart, termEnd);
        BigDecimal billed = StayPeriodCalculator.monthsToCharge(termStart, termEnd, registrationDate);
        BigDecimal price = room.getPrice() != null ? room.getPrice() : BigDecimal.ZERO;
        boolean beforeTerm = !registrationDate.isAfter(termStart);
        LocalDate stayStart = beforeTerm ? termStart : registrationDate;
        return new PricePreview(stayStart, termEnd, totalMonths, billed, price,
                price.multiply(billed).setScale(0, RoundingMode.HALF_UP), beforeTerm,
                explain(stayStart, termEnd, beforeTerm, totalMonths));
    }

    /** Vd "20/09→20/01 = 4 tháng; 20/01→hết 31/01 = 12 ngày lẻ (tính 0,5 tháng)". */
    static String explain(LocalDate start, LocalDate end, boolean beforeTerm, BigDecimal totalMonths) {
        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        if (beforeTerm) {
            return "Đăng ký trước hoặc đúng ngày bắt đầu kỳ: đóng cả kỳ " + formatMonths(totalMonths) + " tháng";
        }
        LocalDate endExclusive = end.plusDays(1);
        long full = ChronoUnit.MONTHS.between(start, endExclusive);
        LocalDate pivot = start.plusMonths(full);
        long days = ChronoUnit.DAYS.between(pivot, endExclusive);
        String text = start.format(format) + "→" + pivot.format(format) + " = " + full + " tháng";
        if (days > 0) {
            text += "; " + pivot.format(format) + "→hết " + end.format(format) + " = " + days + " ngày lẻ (tính "
                    + (days <= 15 ? "0,5" : "1") + " tháng)";
        }
        return text;
    }

    /** Số tháng dạng chuỗi dùng dấu phẩy thập phân. */
    static String formatMonths(BigDecimal months) {
        return months.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    /** Ngày hôm nay theo giờ Việt Nam. */
    static LocalDate today() {
        return LocalDate.now(VIETNAM_ZONE);
    }

    /**
     * Sinh viên còn đơn đang chờ thanh toán / đã thanh toán thì không đăng ký thêm. Đơn Đã duyệt chỉ chặn khi đợt mới
     * không phải đợt kế tiếp: được đăng ký đợt có ngày bắt đầu kỳ ≥ ngày hết hạn ở hiện tại (gia hạn), tối đa 1 đơn
     * mỗi đợt.
     */
    void requireCanRegister(String studentId, RegistrationCampaign campaign) {
        for (Registration active : registrationRepository.findByStudent_IdAndStatusIn(studentId, ACTIVE_STATUSES)) {
            if (campaign != null && active.getCampaign() != null
                    && active.getCampaign().getId().equals(campaign.getId())) {
                throw new ApiException(HttpStatus.CONFLICT, "Đã có đăng ký trong đợt này", "ALREADY_REGISTERED", null);
            }
            if (campaign != null && campaign.getStayTerm() != null && active.getCampaign() != null
                    && active.getCampaign().getStayTerm() != null
                    && active.getCampaign().getStayTerm().getId().equals(campaign.getStayTerm().getId())) {
                throw new ApiException(HttpStatus.CONFLICT, "Đã có đăng ký trong kỳ lưu trú "
                        + campaign.getStayTerm().getName(), "ALREADY_REGISTERED_IN_TERM", null);
            }
            LocalDate expiry = TermBedPolicy.expiryOf(active);
            boolean renewal = active.getStatus() == RegistrationStatus.APPROVED
                    && campaign != null && campaign.hasStayTerm()
                    && expiry != null && !campaign.getStayStartDate().isBefore(expiry);
            if (!renewal) {
                throw new ApiException(HttpStatus.CONFLICT, "Đã có 1 đăng ký KTX đang hoạt động");
            }
        }
    }

    /** Đơn đăng ký mới nhất của sinh viên (đã cập nhật hết hạn nếu quá hạn thanh toán); null nếu chưa có đơn. */
    @Transactional
    public RegistrationResponse getMine() {
        Student student = currentUserService.getCurrentStudent();
        Registration registration = registrationRepository
                .findFirstByStudent_IdOrderByCreatedAtDesc(student.getId())
                .orElse(null);
        // Chưa có đơn là trạng thái bình thường của sinh viên mới: trả null (200, body rỗng) thay vì 404.
        if (registration == null) {
            return null;
        }
        registration = registrationRepository.findLockedById(registration.getId()).orElseThrow();
        expireIfNeeded(registration);
        return RegistrationResponse.from(locations, registration);
    }

    /** Only a verified SePay transaction may reach this path. Caller holds the registration row lock. */
    public void confirmPaidBySepay(Registration registration, RegistrationPaymentAttempt attempt, long transactionId) {
        if (registration.getStatus() != RegistrationStatus.PENDING_PAYMENT) {
            throw new ApiException(HttpStatus.CONFLICT, "Đăng ký không ở trạng thái chờ thanh toán");
        }
        RegistrationStatus beforeStatus = registration.getStatus();
        registration.setStatus(RegistrationStatus.PAID);
        registration.setPaidAt(attempt.getPaidAt());
        Registration saved = finalizeApproval(registration, "SePay " + attempt.getPaymentCode(), null);
        auditRegistration(
                "THANH_TOAN_DANG_KY_KTX",
                "Thanh toán đăng ký ký túc xá",
                saved,
                Map.of("status", beforeStatus.name()),
                registrationState(saved),
                null,
                Map.of("amount", saved.getTotalAmount(), "sepayTransactionId", transactionId,
                        "paymentCode", attempt.getPaymentCode()));
    }

    /** Sinh viên hủy đơn đang chờ thanh toán; trả giường và ghi nhật ký. */
    @Transactional
    public RegistrationResponse cancel(String id) {
        Student student = currentUserService.getCurrentStudent();
        Registration registration = findLockedOrThrow(id);
        if (!registration.studentId().equals(student.getId())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy đăng ký");
        }
        if (registration.getStatus() != RegistrationStatus.PENDING_PAYMENT
                && registration.getStatus() != RegistrationStatus.PAID) {
            throw new ApiException(HttpStatus.CONFLICT, "Chỉ có thể hủy đăng ký khi chưa thanh toán thành công");
        }
        RegistrationStatus beforeStatus = registration.getStatus();
        releaseBed(registration);
        registration.setStatus(RegistrationStatus.CANCELLED);
        expirePaymentAttempts(registration);
        Registration saved = registrationRepository.save(registration);
        publishPaymentState(saved, "CANCELLED");
        String place = placeOf(saved);
        notifyStudent(saved, "CANCELLED", "Đăng ký KTX đã được hủy",
                "Bạn đã hủy đăng ký KTX (" + place + "). Giường đã được trả lại.", NotifyKind.INFO);
        notifyStaff(saved, "CANCELLED", "Sinh viên đã hủy đăng ký KTX",
                "Sinh viên đã hủy đơn đăng ký " + saved.getId() + " (" + place + "). Giường đã được trả lại.",
                NotifyKind.INFO);
        // Hủy báo cả BQL (thao tác có ghi nhật ký bên dưới).
        auditRegistration(
                "HUY_DANG_KY_KTX",
                "Hủy đăng ký ký túc xá",
                saved,
                Map.of("status", beforeStatus.name()),
                registrationState(saved),
                student,
                Map.of());
        return RegistrationResponse.from(locations, saved);
    }

    /** Chi tiết đơn; sinh viên chỉ xem đơn của mình. */
    @Transactional(readOnly = true)
    public RegistrationResponse getById(String id) {
        Registration registration = findOrThrow(id);
        var user = currentUserService.getCurrentUser();
        if (!registration.studentId().equals(user.getId())) {
            currentUserService.requireStaff();
        }
        return RegistrationResponse.from(locations, registration);
    }

    /** Danh sách đơn theo trạng thái cho nhân viên. */
    @Transactional(readOnly = true)
    public PageResponse<RegistrationResponse> search(int page, int size, String status) {
        currentUserService.requireStaff();
        validatePage(page, size);
        RegistrationStatus parsedStatus = parseStatusOrNull(status);
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        var currentCampaignIds = campaignRepository.findOpen(OffsetDateTime.now(ZoneOffset.UTC))
                .stream().map(RegistrationCampaign::getId).toList();
        Specification<Registration> specification = (root, query, cb) -> currentCampaignIds.isEmpty()
                ? cb.disjunction() : root.get("campaign").get("id").in(currentCampaignIds);
        if (parsedStatus != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("status"), parsedStatus));
        }
        var result = registrationRepository.findAll(specification, pageable);
        locations.prefetch(result.getContent().stream().map(Registration::getLocationSnapshot).toList());
        return PageResponse.from(result.map(value -> RegistrationResponse.from(locations, value)));
    }

    /** Hoàn tất đăng ký ngay khi thanh toán thành công — không còn cần nhân viên xét duyệt: gán
     * giường, cập nhật hồ sơ sinh viên, sinh hồ sơ lưu trú và biên bản nhận phòng để sinh viên vào
     * thẳng /student/check-in. */
    private Registration finalizeApproval(Registration registration, String note, User processor) {
        if (registration.hasStayTerm()) {
            return finalizeTermApproval(registration, note, processor);
        }
        Bed bed = registration.getBed();
        bed.setStatus(BedStatus.OCCUPIED);
        bedRepository.save(bed);

        residencyRecordService.recordNewStay(
                registration.studentId(),
                registration.getId(),
                locations.building(registration.getLocationSnapshot()),
                locations.floor(registration.getLocationSnapshot()),
                registration.getRoom(),
                registration.getBed());

        registration.setStatus(RegistrationStatus.APPROVED);
        registration.setProcessedNote(note);
        if (processor == null) {
            registration.recordAutomatedProcessing("sepay");
        } else {
            registration.recordProcessing(processor);
        }
        registration.setProcessedAt(OffsetDateTime.now(ZoneOffset.UTC));
        Registration saved = registrationRepository.save(registration);
        notifyPaidToStaff(saved, processor);
        notifyStudent(saved, "APPROVED", "Đăng ký KTX thành công",
                "Bạn có thể tiếp tục thủ tục nhận phòng.", NotifyKind.SUCCESS);

        CheckInRecord checkIn = checkInRecordFactory.createForApprovedRegistration(saved);
        // Hồ sơ sinh viên: vị trí mới + bắt đầu lưu trú từ ngày bắt đầu tính tiền phòng; xoá ngày kết thúc của
        // lần ở trước (nếu không, sinh viên ở lại KTX lần 2 vẫn bị tính là "Đã trả phòng").
        studentRepository.findById(registration.studentId()).ifPresent(student -> {
            StudentPlacement.startStay(
                    student,
                    locations.building(registration.getLocationSnapshot()),
                    locations.floor(registration.getLocationSnapshot()),
                    registration.getRoom(),
                    registration.getBed(),
                    checkIn.getStayStartDate());
            studentRepository.save(student);
        });
        return saved;
    }

    /**
     * Đơn theo kỳ lưu trú sau thanh toán: Đã duyệt; giường giữ Đã giữ chỗ đến ngày bắt đầu ở rồi mới Đang sử dụng
     * (bàn giao do {@link StayTermScheduler}). Đã tới ngày bắt đầu ở thì bàn giao ngay. Gia hạn cùng giường không tạo
     * biên bản nhận phòng mới.
     */
    private Registration finalizeTermApproval(Registration registration, String note, User processor) {
        registration.setStatus(RegistrationStatus.APPROVED);
        registration.setProcessedNote(note);
        if (processor == null) {
            registration.recordAutomatedProcessing("sepay");
        } else {
            registration.recordProcessing(processor);
        }
        registration.setProcessedAt(OffsetDateTime.now(ZoneOffset.UTC));
        Registration saved = registrationRepository.save(registration);
        notifyPaidToStaff(saved, processor);
        boolean sameBedRenewal = isSameBedRenewal(saved);
        String startText = saved.getStayStartDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        notifyStudent(saved, "APPROVED", "Đăng ký KTX thành công",
                sameBedRenewal
                        ? "Bạn tiếp tục ở giường hiện tại cho kỳ mới từ ngày " + startText + "."
                        : "Bạn có thể nhận phòng từ ngày " + startText + ".",
                NotifyKind.SUCCESS);
        if (!sameBedRenewal) {
            checkInRecordFactory.createForApprovedRegistration(saved);
        }
        if (!saved.getStayStartDate().isAfter(today())) {
            stayTermHandover.handOver(saved);
        }
        return saved;
    }

    /** Đơn gia hạn cùng giường: sinh viên đang ở chính giường này với một đơn Đã duyệt khác. */
    boolean isSameBedRenewal(Registration registration) {
        Bed bed = registration.getBed();
        if (!registration.studentId().equals(bed.studentId()) || bed.getStatus() != BedStatus.OCCUPIED) {
            return false;
        }
        return registrationRepository.findByBedIdAndStatusIn(bed.getId(), List.of(RegistrationStatus.APPROVED))
                .stream()
                .anyMatch(other -> !other.getId().equals(registration.getId())
                        && other.studentId().equals(registration.studentId()));
    }

    /**
     * Đợt phải đang mở; sinh viên phải thuộc một khóa của đợt (hoặc đợt mở cho mọi khóa "ALL") và đang trong khung
     * giờ đăng ký riêng của khóa đó. Không thuộc khóa nào → 403 kèm danh sách khóa được phép.
     */
    private RegistrationCampaignAudience requireOpenAudience(RegistrationCampaign campaign, String cohort) {
        if (campaign.getCancelledAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "Đợt đăng ký đã bị hủy");
        }
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        if (campaign.getClosedEarlyAt() != null || !now.isBefore(campaign.getRegistrationEnd())) {
            throw new ApiException(HttpStatus.CONFLICT, "Đợt đăng ký đã đóng");
        }
        if (now.isBefore(campaign.getRegistrationStart())) {
            throw new ApiException(HttpStatus.CONFLICT, "Đợt đăng ký chưa mở");
        }
        RegistrationCampaignAudience audience = requireAudience(campaign, cohort);
        if (now.isBefore(audience.getRegistrationStart())) {
            throw new ApiException(HttpStatus.CONFLICT, "Chưa tới thời gian đăng ký của khóa " + audience.getAudienceCode());
        }
        if (!now.isBefore(audience.getRegistrationEnd())) {
            throw new ApiException(HttpStatus.CONFLICT, "Đã hết thời gian đăng ký của khóa " + audience.getAudienceCode());
        }
        return audience;
    }

    /** Nhóm đối tượng của đợt mà khóa của sinh viên thuộc về (không xét thời gian đăng ký); không thuộc thì 403. */
    RegistrationCampaignAudience requireAudience(RegistrationCampaign campaign, String cohort) {
        List<RegistrationCampaignAudience> audiences =
                campaignAudienceRepository.findByCampaign_IdOrderByRegistrationStartAsc(campaign.getId());
        RegistrationCampaignAudience audience = RegistrationCampaignService.matchAudience(audiences, cohort);
        if (audience == null) {
            if (cohort == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Hồ sơ sinh viên chưa có năm nhập học, vui lòng liên hệ BQL để cập nhật trước khi đăng ký",
                        "COHORT_MISSING", null);
            }
            throw new ApiException(HttpStatus.FORBIDDEN,
                    "Đợt đăng ký này chỉ dành cho khóa " + RegistrationCampaignService.describeCohorts(audiences)
                            + " (khóa của sinh viên: " + cohort + ")",
                    "COHORT_NOT_ELIGIBLE", null);
        }
        return audience;
    }

    /**
     * Tầng đã phân khu nam/nữ thì chỉ sinh viên đúng giới tính được đặt giường. Giới tính tính theo kỳ của đợt: kỳ chưa
     * bắt đầu có thể đặt giới tính riêng cho tầng, khác giới tính hiện tại.
     */
    private void requireGenderMatch(Student student, Floor floor, RegistrationCampaign campaign) {
        Gender floorGender = termGenderService.forCampaign(campaign).of(floor);
        if (floorGender == null) {
            return;
        }
        Gender studentGender = cohortResolver.genderOf(student);
        if (studentGender == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Hồ sơ sinh viên chưa có giới tính, vui lòng liên hệ BQL để cập nhật", "GENDER_MISSING", null);
        }
        if (studentGender != floorGender) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    floor.getName() + " chỉ dành cho sinh viên " + (floorGender == Gender.MALE ? "nam" : "nữ"),
                    "GENDER_MISMATCH", null);
        }
    }

    /** Đơn chờ thanh toán đã quá hạn thì chuyển hết hạn. */
    public void expireIfNeeded(Registration registration) {
        if (registration.getStatus() == RegistrationStatus.PENDING_PAYMENT
                && registration.getPaymentDeadline() != null
                && registration.getPaymentDeadline().plusMinutes(sepayProperties.getExpiryGraceMinutes())
                        .isBefore(OffsetDateTime.now(ZoneOffset.UTC))) {
            expireRegistration(registration);
        }
    }

    /** Định kỳ cho hết hạn các đơn quá hạn thanh toán. */
    @Scheduled(fixedDelayString = "${app.registration.expiry-scan-ms:60000}")
    @Transactional
    public void expireDueRegistrations() {
        var due = registrationRepository.findByStatusAndPaymentDeadlineBefore(
                RegistrationStatus.PENDING_PAYMENT,
                OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(sepayProperties.getExpiryGraceMinutes()),
                PageRequest.of(0, 100));
        for (Registration registration : due) {
            registration = registrationRepository.findLockedById(registration.getId()).orElseThrow();
            expireIfNeeded(registration);
        }
    }

    /** Cho đơn hết hạn: trả giường, hủy lượt thanh toán, thông báo. */
    private void expireRegistration(Registration registration) {
        releaseBed(registration);
        registration.setStatus(RegistrationStatus.EXPIRED);
        expirePaymentAttempts(registration);
        Registration saved = registrationRepository.save(registration);
        notifyStudent(saved, "EXPIRED", "Đăng ký KTX đã hết hạn",
                "Đăng ký hết hạn thanh toán và giường đã được trả lại.", NotifyKind.WARNING);
        publishPaymentState(saved, "EXPIRED");
        auditRegistration("HET_HAN_DANG_KY_KTX", "Đăng ký ký túc xá hết hạn thanh toán", saved,
                Map.of("status", RegistrationStatus.PENDING_PAYMENT.name()), registrationState(saved), null,
                Map.of("paymentDeadline", saved.getPaymentDeadline().toString()));
    }

    /** Đánh dấu hết hạn các lượt thanh toán đang chờ của đơn. */
    private void expirePaymentAttempts(Registration registration) {
        for (var attempt : paymentAttempts.findByRegistration_IdAndStatus(registration.getId(), PaymentAttemptStatus.PENDING)) {
            attempt.setStatus(PaymentAttemptStatus.EXPIRED);
            paymentAttempts.save(attempt);
        }
    }

    /** Đẩy trạng thái thanh toán realtime cho sinh viên. */
    private void publishPaymentState(Registration registration, String state) {
        paymentPublisher.publish(registration.studentId(), new RegistrationPaymentEvent(
                registration.getId(), null, state, registration.getStatus().name(), null,
                registration.getTotalAmount().longValue()));
    }

    /** Báo BQL khi sinh viên thanh toán thành công (webhook); sourceId theo đơn + trạng thái nên webhook lặp không báo trùng. */
    private void notifyPaidToStaff(Registration registration, User processor) {
        if (processor != null) {
            return;
        }
        notifyStaff(registration, "PAID", "Sinh viên đã thanh toán đăng ký KTX",
                "Đơn " + registration.getId() + " (" + placeOf(registration) + ") đã thanh toán "
                        + registration.getTotalAmount().toBigInteger() + " đ.",
                NotifyKind.SUCCESS);
    }

    /** Gửi thông báo về đơn đăng ký cho BQL. */
    private void notifyStaff(Registration registration, String transition, String title, String content,
            NotifyKind kind) {
        notifier.staff("REGISTRATION", registration.getId(), transition, title, content, kind,
                NotificationPriority.NORMAL, "/registrations/applications");
    }

    /** Gửi thông báo về đơn đăng ký cho sinh viên. */
    void notifyStudent(Registration registration, String transition, String title, String content,
            NotifyKind kind) {
        notifier.student("REGISTRATION", registration.getId(), transition, registration.studentId(),
                title, content, kind, NotificationPriority.IMPORTANT, "/student/register-dorm");
    }

    /** Ghi nhật ký thao tác trên đơn sau khi giao dịch commit. */
    private void auditRegistration(
            String action,
            String description,
            Registration registration,
            Object beforeData,
            Object afterData,
            User actor,
            Map<String, Object> metadata) {
        auditLogService.recordSuccessAfterCommit(
                AuditLogService.REGISTRATION_CATEGORY,
                action,
                description,
                "REGISTRATION",
                registration.getId(),
                registration.getId(),
                beforeData,
                afterData,
                actor,
                metadata);
    }

    /** Trạng thái đơn dùng cho nhật ký. */
    private Map<String, Object> registrationState(Registration registration) {
        return Map.of(
                "status", registration.getStatus().name(),
                "studentId", registration.studentId(),
                "campaignId", registration.getCampaign() != null ? registration.getCampaign().getId() : "",
                "buildingId", locations.building(registration.getLocationSnapshot()).getId(),
                "floorId", locations.floor(registration.getLocationSnapshot()).getId(),
                "roomId", registration.getRoom().getId(),
                "bedId", registration.getBed().getId(),
                "pricingPeriod", registration.getPricingPeriod() != null ? registration.getPricingPeriod().name() : "TERM",
                "totalAmount", registration.getTotalAmount());
    }

    /** Vd. "Tòa A · Phòng A102 · Giường 03". */
    String placeOf(Registration registration) {
        return locations.building(registration.getLocationSnapshot()).getName() + " · Phòng " + registration.getRoom().getCode()
                + " · Giường " + registration.getBed().getCode();
    }

    /** Trả giường của đơn về trống (bỏ qua giường đặt trước đang có người). */
    private void releaseBed(Registration registration) {
        Bed bed = registration.getBed();
        // Giường đặt trước (đang có người khác) không thuộc đơn này: không đổi trạng thái.
        if (bed.getStatus() == BedStatus.RESERVED && registration.studentId().equals(bed.studentId())) {
            bed.setStatus(BedStatus.AVAILABLE);
            bed.setStudent(null);
            bedRepository.save(bed);
        }
    }

    /** Tổng tiền = giá phòng × số tháng của gói. */
    private BigDecimal computeTotalAmount(Room room, PricingPeriod pricingPeriod) {
        BigDecimal price = room.getPrice() != null ? room.getPrice() : BigDecimal.ZERO;
        return price.multiply(BigDecimal.valueOf(pricingPeriod.getMonths()));
    }

    /** Đơn theo id; không thấy thì 404. */
    private Registration findOrThrow(String id) {
        return registrationRepository
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy đăng ký"));
    }

    /** Đơn theo id, khóa ghi; không thấy thì 404. */
    private Registration findLockedOrThrow(String id) {
        return registrationRepository.findLockedById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy đăng ký"));
    }

    /** Gói thời gian ở từ chuỗi; sai thì 400. */
    private PricingPeriod parsePricingPeriod(String value) {
        try {
            return PricingPeriod.fromWireValue(value);
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "pricingPeriod không hợp lệ");
        }
    }

    /** Trạng thái lọc; rỗng hoặc all thì không lọc, sai thì 400. */
    private RegistrationStatus parseStatusOrNull(String value) {
        if (value == null || value.isBlank() || value.equalsIgnoreCase("all")) {
            return null;
        }
        try {
            return RegistrationStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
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

  /**
   * Điều kiện lọc danh sách đơn. Từ khóa khớp tên hoặc mã sinh viên. Không chọn đợt = mọi đợt; chọn một đợt (kể cả
   * đợt đã đóng) thì chỉ đơn của đợt đó. {@code withStatus = false} bỏ lọc trạng thái (dùng cho thống kê).
   */
  private Specification<Registration> representativeSpec(Search request, boolean withStatus) {
    return (root, query, cb) -> {
      var predicates = new ArrayList<Predicate>();
      if (has(request.studentName())) {
        var pattern = like(request.studentName());
        var sub = query.subquery(String.class);
        var student = sub.from(Student.class);
        sub.select(student.get("id"))
            .where(
                cb.or(
                    cb.like(cb.lower(student.get("fullName")), pattern, '\\'),
                    cb.like(cb.lower(student.get("studentCode")), pattern, '\\')));
        predicates.add(root.get("student").get("id").in(sub));
      }
      if (has(request.campaign()))
        predicates.add(cb.equal(root.get("campaign").get("id"), request.campaign()));
      if (has(request.stayTerm()))
        predicates.add(cb.equal(root.get("campaign").get("stayTerm").get("id"), request.stayTerm()));
      if (has(request.room()))
        predicates.add(cb.equal(root.get("bed").get("room").get("id"), request.room()));
      if (has(request.building()))
        predicates.add(
            cb.equal(
                root.get("bed").get("room").get("floor").get("building").get("id"),
                request.building()));
      if (withStatus && has(request.status()))
        predicates.add(cb.equal(root.get("status"), parseStatus(request.status())));
      return cb.and(predicates.toArray(Predicate[]::new));
    };
  }

  /** Trạng thái đơn từ chuỗi viết thường; sai thì 400. */
  private static RegistrationStatus parseStatus(String value) {
    try {
      return RegistrationStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái đơn không hợp lệ: " + value);
    }
  }

  /** Số đơn theo từng trạng thái với cùng bộ lọc như danh sách (bỏ lọc trạng thái). */
  @Transactional(readOnly = true)
  public Stats stats(Search request) {
    currentUserService.requireStaff();
    var spec = representativeSpec(request, false);
    var byStatus = new LinkedHashMap<String, Long>();
    long total = 0;
    for (RegistrationStatus status : RegistrationStatus.values()) {
      long count =
          registrationRepository.count(
              spec.and((root, query, cb) -> cb.equal(root.get("status"), status)));
      byStatus.put(status.name().toLowerCase(Locale.ROOT), count);
      total += count;
    }
    return new Stats(total, byStatus);
  }

  /** Danh sách đơn cho BQL theo các bộ lọc (kỳ, đợt, tòa, phòng, trạng thái, từ khóa). */
  @Transactional(readOnly = true)
  public PageResponse<Row> search(Search request) {
    currentUserService.requireStaff();
    Specification<Registration> spec = representativeSpec(request, true);
    var plan =
        REPRESENTATIVE_SORT.plan(
            spec,
            request.page(),
            request.size(),
            request.sortBy(),
            request.sortDirection(),
            () ->
                ListSort.resolve(
                    request.sortBy(),
                    request.sortDirection(),
                    Map.of(
                        "studentCode", "student.studentCode",
                        "studentName", "student.fullName",
                        "campaign", "campaign.code",
                        "stayTerm", "stayStartDate",
                        "room", "bed.room.code",
                        "bed", "bed.code",
                        "status", "status"),
                    Sort.by(Sort.Direction.DESC, "createdAt")));
    var page = registrationRepository.findAll(plan.specification(), plan.pageable());
    var studentMap = new HashMap<String, Student>();
    studentRepository
        .findAllById(page.getContent().stream().map(Registration::studentId).distinct().toList())
        .forEach(s -> studentMap.put(s.getId(), s));
    return PageResponse.from(
        page.map(
            r -> {
              var student = studentMap.get(r.studentId());
              var account = roomUtilityAccountRepository.findById(r.getRoom().getId()).orElse(null);
              String representative = account == null ? null : account.representativeId();
              boolean resident =
                  bedRepository.findByRoom_IdOrderByCodeAsc(r.getRoom().getId()).stream()
                      .anyMatch(
                          b ->
                              b.getStatus() == BedStatus.OCCUPIED
                                  && r.studentId().equals(b.studentId()));
              return new Row(
                  r.getId(),
                  r.studentId(),
                  student == null ? null : student.getStudentCode(),
                  student == null ? r.studentId() : student.getFullName(),
                  r.getCampaign() == null ? null : r.getCampaign().getCode(),
                  r.getCampaign() == null ? null : r.getCampaign().getName(),
                  r.getRoom().getId(),
                  r.getRoom().getCode(),
                  r.getBed().getCode(),
                  r.getStatus().name().toLowerCase(Locale.ROOT),
                  r.getCreatedAt(),
                  representative,
                  representative == null
                      ? null
                      : userRepository
                          .findById(representative)
                          .map(User::getFullName)
                          .orElse(representative),
                  resident,
                  r.getStayStartDate(),
                  r.getStayEndDate(),
                  r.getBilledMonths(),
                  r.getTotalMonths(),
                  r.isBedHandoverPending(),
                  r.getCampaign() == null || r.getCampaign().getStayTerm() == null
                      ? null
                      : r.getCampaign().getStayTerm().getName());
            }));
  }

  /** Lựa chọn bộ lọc: các đợt đang mở trước, sau đó các đợt đã đóng (mới nhất trước, bỏ đợt đã hủy); các phòng. */
  @Transactional(readOnly = true)
  public FilterOptions options() {
    currentUserService.requireStaff();
    var now = OffsetDateTime.now(ZoneOffset.UTC);
    var open = campaignRepository.findOpen(now);
    var openIds = open.stream().map(RegistrationCampaign::getId).collect(java.util.stream.Collectors.toSet());
    var closed = campaignRepository.findAll(Sort.by(Sort.Direction.DESC, "registrationStart")).stream()
        .filter(campaign -> campaign.getCancelledAt() == null && !openIds.contains(campaign.getId()))
        .toList();
    var terms = stayTermRepository.findAll(Sort.by(Sort.Direction.DESC, "startDate"));
    return new FilterOptions(
        java.util.stream.Stream.concat(open.stream(), closed.stream())
            .map(
                campaign ->
                    new CampaignOption(
                        campaign.getId(),
                        campaign.getCode() + " · " + campaign.getName(),
                        campaign.getStayTerm() == null ? null : campaign.getStayTerm().getId()))
            .toList(),
        roomRepository.findRepresentativeFilterOptions().stream()
            .map(r -> new Option((String) r[0], (String) r[1]))
            .toList(),
        terms.stream().map(term -> new Option(term.getId(), term.getName())).toList(),
        defaultStayTerm(terms),
        defaultCampaign(open, closed, now),
        buildingRepository.findAll(Sort.by("name")).stream()
            .map(building -> new Option(building.getId(), building.getName()))
            .toList());
  }

  /**
   * Đợt chọn sẵn ở danh sách đăng ký: đợt đang mở (hạn đăng ký gần nhất trước); không có thì đợt đã kết thúc gần
   * nhất. Đợt chưa tới ngày mở không được chọn sẵn. {@code closed} đã sắp ngày mở đăng ký giảm dần.
   */
  private static String defaultCampaign(
      List<RegistrationCampaign> open, List<RegistrationCampaign> closed, OffsetDateTime now) {
    return open.stream()
        .findFirst()
        .or(() -> closed.stream().filter(campaign -> !campaign.getRegistrationStart().isAfter(now)).findFirst())
        .map(RegistrationCampaign::getId)
        .orElse(null);
  }

  /**
   * Kỳ chọn sẵn ở danh sách đăng ký: kỳ đang diễn ra hôm nay; không có thì kỳ đã kết thúc gần nhất; chưa kỳ nào
   * kết thúc thì kỳ sắp tới gần nhất. {@code terms} đã sắp ngày bắt đầu giảm dần.
   */
  private static String defaultStayTerm(List<StayTerm> terms) {
    LocalDate today = LocalDate.now(VIETNAM_ZONE);
    return terms.stream()
        .filter(term -> term.contains(today))
        .findFirst()
        .or(() -> terms.stream().filter(term -> term.getEndDate().isBefore(today)).findFirst())
        .or(() -> terms.stream().reduce((newer, older) -> older))
        .map(StayTerm::getId)
        .orElse(null);
  }

  /** Chuỗi có nội dung. */
  private boolean has(String value) {
    return value != null && !value.isBlank();
  }

  /** Mẫu LIKE viết thường đã escape ký tự đặc biệt. */
  private String like(String value) {
    return "%"
        + value
            .trim()
            .toLowerCase(Locale.ROOT)
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        + "%";
  }
}
