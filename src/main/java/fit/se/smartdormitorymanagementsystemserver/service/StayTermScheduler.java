package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInType;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutRequestType;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.CampaignTermReminder;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.CampaignTermReminderRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomCheckoutRequestRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.security.PermissionCodes;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tác vụ hệ thống của kỳ lưu trú cố định (chạy mỗi giờ, mọi bước đều
 * idempotent):
 * <ol>
 * <li>Kỳ tới ngày bắt đầu: giới tính tầng đặt riêng cho kỳ thành giới tính hiện tại của tầng.</li>
 * <li>Bàn giao giường cho đơn tới ngày bắt đầu ở (mục 7.2).</li>
 * <li>Nhắc chưa nhận phòng sau 7 ngày kể từ ngày bắt đầu ở, một lần (mục
 * 8).</li>
 * <li>Nhắc admin tạo đợt kỳ sau theo các mốc cấu hình (mặc định 45/30/14 ngày), nhắc bù mốc gần nhất (mục
 * 5.1).</li>
 * <li>Trước 14 ngày hết kỳ: tạo yêu cầu trả phòng Hết kỳ (mục 11.1).</li>
 * <li>Còn 3 ngày hết kỳ: nhắc sinh viên dọn phòng, thanh toán nợ.</li>
 * </ol>
 */
@Component
public class StayTermScheduler {
    private final EntityReferenceResolver references;
    private static final Logger log = LoggerFactory.getLogger(StayTermScheduler.class);
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final int TERM_END_REQUEST_DAYS = 14;
    static final int TERM_END_NOTICE_DAYS = 3;
    static final int CHECK_IN_REMINDER_DAYS = 7;

    private final RegistrationRepository registrationRepository;
    private final RegistrationCampaignRepository campaignRepository;
    private final CampaignTermReminderRepository reminderRepository;
    private final CheckInRecordRepository checkInRecordRepository;
    private final RoomCheckoutRequestRepository checkoutRepository;
    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    private final PermissionService permissionService;
    private final RegistrationCampaignService campaignService;
    private final RoomCheckoutRequestService checkoutService;
    private final StayTermHandover handover;
    private final BusinessNotifier notifier;
    private final AuditLogService auditLogService;
    private final TransactionTemplate tx;
    private final CampaignReminderConfigurationService reminderConfiguration;
    private final TermGenderService termGenderService;

    /** Tạo bộ lập lịch kỳ lưu trú. */
    public StayTermScheduler(EntityReferenceResolver references,
            RegistrationRepository registrationRepository,
            RegistrationCampaignRepository campaignRepository,
            CampaignTermReminderRepository reminderRepository,
            CheckInRecordRepository checkInRecordRepository,
            RoomCheckoutRequestRepository checkoutRepository,
            StudentRepository studentRepository,
            UserRepository userRepository,
            PermissionService permissionService,
            RegistrationCampaignService campaignService,
            RoomCheckoutRequestService checkoutService,
            StayTermHandover handover,
            BusinessNotifier notifier,
            AuditLogService auditLogService,
            PlatformTransactionManager transactionManager,
            CampaignReminderConfigurationService reminderConfiguration,
            TermGenderService termGenderService) {
        this.references = references;
        this.registrationRepository = registrationRepository;
        this.campaignRepository = campaignRepository;
        this.reminderRepository = reminderRepository;
        this.checkInRecordRepository = checkInRecordRepository;
        this.checkoutRepository = checkoutRepository;
        this.studentRepository = studentRepository;
        this.userRepository = userRepository;
        this.permissionService = permissionService;
        this.campaignService = campaignService;
        this.checkoutService = checkoutService;
        this.handover = handover;
        this.notifier = notifier;
        this.auditLogService = auditLogService;
        this.tx = new TransactionTemplate(transactionManager);
        this.reminderConfiguration = reminderConfiguration;
        this.termGenderService = termGenderService;
    }

    /**
     * Định kỳ chạy các tác vụ kỳ lưu trú: bàn giao giường, nhắc nhận phòng, nhắc tạo đợt, tạo yêu cầu hết kỳ, nhắc sắp hết kỳ.
     */
    @Scheduled(initialDelayString = "${app.stay-term.initial-delay-ms:10000}", fixedDelayString = "${app.stay-term.scan-ms:30000}")
    public void run() {
        LocalDate today = LocalDate.now(VIETNAM_ZONE);
        step("áp giới tính theo kỳ", () -> termGenderService.applyStartedTerms(today));
        step("bàn giao giường", () -> handOverDueBeds(today));
        step("nhắc nhận phòng", () -> remindPendingCheckIns(today));
        step("nhắc tạo đợt kỳ sau", () -> remindNextCampaigns(today));
        step("tạo yêu cầu Hết kỳ", () -> createTermEndRequests(today));
        step("nhắc còn 3 ngày hết kỳ", () -> noticeTermEnding(today));
    }

    /** Chạy một tác vụ; lỗi chỉ ghi log để không chặn tác vụ khác. */
    private void step(String name, Runnable body) {
        try {
            body.run();
        } catch (RuntimeException exception) {
            log.error("Tác vụ kỳ lưu trú lỗi ({})", name, exception);
        }
    }

    /**
     * Mỗi phần tử một giao dịch riêng: một bản ghi lỗi không chặn các bản ghi khác.
     */
    private <T> void each(List<T> items, Consumer<T> action) {
        for (T item : items) {
            try {
                tx.executeWithoutResult(status -> action.accept(item));
            } catch (RuntimeException exception) {
                log.error("Tác vụ kỳ lưu trú lỗi với {}", item, exception);
            }
        }
    }

    // ---- 1. Bàn giao giường ----

    /** Bàn giao giường cho các đơn đã duyệt đến ngày bắt đầu ở. */
    void handOverDueBeds(LocalDate today) {
        List<String> ids = registrationRepository.findDueForBedHandover(RegistrationStatus.APPROVED, today).stream()
                .map(Registration::getId).toList();
        each(ids, id -> registrationRepository.findLockedById(id).ifPresent(handover::handOver));
    }

    // ---- 2. Nhắc chưa nhận phòng ----

    /** Nhắc sinh viên chưa xác nhận nhận phòng sau số ngày quy định. */
    void remindPendingCheckIns(LocalDate today) {
        // Đọc trong giao dịch: `registration` là quan hệ LAZY, đọc ngoài phiên sẽ lỗi LazyInitializationException.
        List<String> ids = tx.execute(status -> checkInRecordRepository.findByStatusAndCheckInTypeAndRemindedAtIsNull(
                CheckInStatus.PENDING, CheckInType.REGISTRATION).stream()
                .filter(record -> record.getRegistration() != null && record.getRegistration().hasStayTerm()
                        && record.getLockedAt() == null
                        && !today
                                .isBefore(record.getRegistration().getStayStartDate().plusDays(CHECK_IN_REMINDER_DAYS)))
                .map(CheckInRecord::getId)
                .toList());
        each(ids, id -> checkInRecordRepository.findById(id).ifPresent(record -> {
            Registration registration = record.getRegistration();
            String place = handover.placeOf(registration);
            String start = registration.getStayStartDate().format(DATE);
            notifier.student("CHECKIN", record.getId(), "NOT_CHECKED_IN_REMINDER", record.studentId(),
                    "Bạn chưa nhận phòng",
                    "Bạn được nhận phòng " + place + " từ ngày " + start + " nhưng chưa hoàn tất biên bản nhận phòng.",
                    NotifyKind.WARNING, NotificationPriority.NORMAL, "/student/check-in");
            String code = studentRepository.findById(record.studentId())
                    .map(student -> student.getStudentCode() + " - " + student.getFullName())
                    .orElse(record.studentId());
            notifier.staff("CHECKIN", record.getId(), "NOT_CHECKED_IN_REMINDER", "Sinh viên chưa nhận phòng",
                    "Sinh viên " + code + " chưa nhận phòng " + place + " sau 7 ngày kể từ ngày bắt đầu ở " + start
                            + ".",
                    NotifyKind.WARNING, NotificationPriority.NORMAL, "/records");
            record.setRemindedAt(OffsetDateTime.now(ZoneOffset.UTC));
            checkInRecordRepository.save(record);
            system("NHAC_CHUA_NHAN_PHONG", "Nhắc sinh viên chưa nhận phòng sau 7 ngày", "CHECK_IN", record.getId(),
                    Map.of("registrationId", registration.getId()));
        }));
    }

    // ---- 3. Nhắc tạo đợt kỳ sau ----

    /**
     * Các mốc tăng dần: chọn mốc gần nhất đã tới; null nếu chưa tới mốc lớn nhất.
     */
    static Integer dueMilestone(long daysLeft, List<Integer> milestones) {
        for (int milestone : milestones) {
            if (daysLeft <= milestone) {
                return milestone;
            }
        }
        return null;
    }

    /** Nhắc BQL tạo đợt đăng ký kỳ sau theo các mốc ngày cấu hình. */
    void remindNextCampaigns(LocalDate today) {
        List<Integer> milestones = reminderConfiguration.getDaysBefore();
        int maxDays = milestones.getLast();
        List<String> ids = campaignRepository.findStayTermEndingBetween(today, today.plusDays(maxDays)).stream()
                .filter(campaign -> !today.isBefore(campaign.getStayStartDate()))
                .map(RegistrationCampaign::getId)
                .toList();
        each(ids, id -> campaignRepository.findById(id).ifPresent(campaign -> {
            long daysLeft = ChronoUnit.DAYS.between(today, campaign.getStayEndDate());
            Integer milestone = dueMilestone(daysLeft, milestones);
            if (milestone == null
                    || reminderRepository.existsByCampaign_IdAndKindAndMilestoneLessThanEqual(
                            id, CampaignTermReminder.NEXT_CAMPAIGN, milestone)
                    || campaignService.findNextCampaign(campaign).isPresent()) {
                return;
            }
            CampaignTermReminder reminder = new CampaignTermReminder();
            reminder.setCampaign(references.registrationCampaign(id));
            reminder.setKind(CampaignTermReminder.NEXT_CAMPAIGN);
            reminder.setMilestone(milestone);
            reminderRepository.save(reminder);
            List<String> recipients = campaignManagers().stream().map(User::getId).toList();
            notifier.users("REGISTRATION_CAMPAIGN:" + id + ":NEXT_TERM_" + milestone, recipients,
                    "Chưa có đợt đăng ký kỳ sau",
                    "Kỳ " + campaign.getName() + " kết thúc ngày " + campaign.getStayEndDate().format(DATE) + " (còn "
                            + daysLeft + " ngày) nhưng chưa có đợt đăng ký kỳ sau",
                    NotifyKind.WARNING, NotificationPriority.IMPORTANT,
                    "/registrations/campaigns?nextOf=" + id);
            system("NHAC_TAO_DOT_KY_SAU", "Nhắc tạo đợt đăng ký kỳ sau", "REGISTRATION_CAMPAIGN", id,
                    Map.of("milestone", milestone, "daysLeft", daysLeft));
        }));
    }

    /** Quản trị viên và nhân viên có quyền dot_dang_ky.quan_ly. */
    private List<User> campaignManagers() {
        return userRepository.findByRoleInAndActiveTrue(List.of(UserRole.ADMIN, UserRole.EMPLOYEE)).stream()
                .filter(user -> user.getDeletedAt() == null)
                .filter(user -> user.getRole() == UserRole.ADMIN
                        || permissionService.getEffectivePermissions(user)
                                .contains(PermissionCodes.REGISTRATION_CAMPAIGN_MANAGE))
                .toList();
    }

    // ---- 4. Yêu cầu trả phòng Hết kỳ ----

    /** Tạo yêu cầu trả phòng hết kỳ cho sinh viên không ở tiếp cùng giường. */
    void createTermEndRequests(LocalDate today) {
        for (RegistrationCampaign campaign : campaignRepository.findStayTermEndingBetween(today,
                today.plusDays(TERM_END_REQUEST_DAYS))) {
            List<String> ids = residents(campaign).stream().map(Registration::getId).toList();
            each(ids, id -> registrationRepository.findById(id).ifPresent(registration -> {
                if (renewsSameBed(registration)
                        || checkoutRepository.existsByStudent_IdAndRequestTypeAndExpectedCheckoutDate(
                                registration.studentId(), RoomCheckoutRequestType.TERM_END,
                                registration.getStayEndDate())) {
                    return;
                }
                studentRepository.findById(registration.studentId())
                        .ifPresent(student -> checkoutService.createTermEnd(student, registration.getStayEndDate()));
            }));
        }
    }

    /**
     * Sinh viên đang ở của đợt: đơn Đã duyệt, đã được bàn giao giường, hết hạn ở
     * đúng ngày kết thúc kỳ.
     */
    private List<Registration> residents(RegistrationCampaign campaign) {
        return registrationRepository
                .findByCampaign_IdAndStatusIn(campaign.getId(), List.of(RegistrationStatus.APPROVED))
                .stream()
                .filter(registration -> registration.hasStayTerm() && registration.getBedHandedOverAt() != null)
                .toList();
    }

    /**
     * Đã đăng ký kỳ sau cùng giường: có đơn khác của chính sinh viên trên giường
     * này, bắt đầu sau kỳ hiện tại.
     */
    boolean renewsSameBed(Registration registration) {
        return registrationRepository.findByBedIdAndStatusIn(
                registration.getBed().getId(), TermBedPolicy.HOLDING_STATUSES).stream()
                .anyMatch(other -> !other.getId().equals(registration.getId())
                        && other.studentId().equals(registration.studentId())
                        && other.hasStayTerm()
                        && other.getStayStartDate().isAfter(registration.getStayEndDate()));
    }

    // ---- 5. Còn 3 ngày hết kỳ ----

    /** Thông báo sinh viên khi kỳ ở còn 3 ngày. */
    void noticeTermEnding(LocalDate today) {
        List<String> ids = campaignRepository.findStayTermEndingBetween(today, today.plusDays(TERM_END_NOTICE_DAYS))
                .stream().map(RegistrationCampaign::getId).toList();
        each(ids, id -> campaignRepository.findById(id).ifPresent(campaign -> {
            if (reminderRepository.existsByCampaign_IdAndKindAndMilestone(
                    id, CampaignTermReminder.TERM_END_NOTICE, TERM_END_NOTICE_DAYS)) {
                return;
            }
            CampaignTermReminder reminder = new CampaignTermReminder();
            reminder.setCampaign(references.registrationCampaign(id));
            reminder.setKind(CampaignTermReminder.TERM_END_NOTICE);
            reminder.setMilestone(TERM_END_NOTICE_DAYS);
            reminderRepository.save(reminder);
            String end = campaign.getStayEndDate().format(DATE);
            residents(campaign).stream()
                    .filter(registration -> !renewsSameBed(registration))
                    .forEach(registration -> notifier.student("REGISTRATION", registration.getId(),
                            "TERM_ENDING_3_DAYS", registration.studentId(), "Còn 3 ngày hết kỳ lưu trú",
                            "Kỳ lưu trú kết thúc ngày " + end + ". Vui lòng dọn phòng và thanh toán các khoản còn nợ"
                                    + " trước khi trả phòng.",
                            NotifyKind.WARNING, NotificationPriority.IMPORTANT, "/student/requests"));
            system("NHAC_SAP_HET_KY", "Nhắc sinh viên còn 3 ngày hết kỳ", "REGISTRATION_CAMPAIGN", id, Map.of());
        }));
    }

    /** Ghi nhật ký thao tác của hệ thống. */
    private void system(String action, String description, String targetType, String targetId,
            Map<String, Object> metadata) {
        auditLogService.recordSuccessAfterCommit(AuditLogService.REGISTRATION_CATEGORY, action, description,
                targetType, targetId, targetId, null, null, null, metadata);
    }
}
