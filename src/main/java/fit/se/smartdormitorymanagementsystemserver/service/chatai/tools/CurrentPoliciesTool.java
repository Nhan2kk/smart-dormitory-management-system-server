package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.SchedulePreview;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilitySchedule;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityScheduleRepository;
import fit.se.smartdormitorymanagementsystemserver.service.CampaignReminderConfigurationService;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationService;
import fit.se.smartdormitorymanagementsystemserver.service.RoomTransferRequestService;
import fit.se.smartdormitorymanagementsystemserver.service.SupportMaintenanceRequestService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataSources;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolOutput;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolParameter;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.BillMilestoneCalculator;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityPolicy;
import fit.se.smartdormitorymanagementsystemserver.service.roomutility.RoomUtilityScheduleService;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Quy định linh động đang được cấu hình trong hệ thống (không nằm trong tài liệu nội quy): lịch chốt và hạn đóng
 * điện nước, đợt đăng ký đang mở/sắp mở, các thời hạn thanh toán/tất toán. Ban quản lý đổi cấu hình thì câu trả
 * lời đổi theo ngay vì mọi giá trị đều đọc trực tiếp từ database/cấu hình đang chạy.
 */
@Component
public class CurrentPoliciesTool extends PublicDataChatAiTool {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy").withZone(VIETNAM);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int MAX_CAMPAIGNS = 10;
    private static final int QUERY_TIMEOUT_MS = 3000;

    /** Chủ đề người hỏi quan tâm; "tat_ca" trả mọi nhóm. */
    private enum Topic {
        DIEN_NUOC, DANG_KY, THANH_TOAN, TAT_CA;

        /** Chủ đề quy định từ tham số; bỏ trống là tất cả. */
        static Topic parse(String value) {
            return value == null ? TAT_CA : valueOf(value.toUpperCase());
        }

        /** Chủ đề này có gồm chủ đề cho trước không (ALL gồm mọi chủ đề). */
        boolean includes(Topic topic) {
            return this == TAT_CA || this == topic;
        }
    }

    private final RoomUtilityScheduleService utilitySchedules;
    private final RoomUtilityScheduleRepository utilityScheduleVersions;
    private final RegistrationService registrations;
    private final RoomTransferRequestService roomTransfers;
    private final SupportMaintenanceRequestService maintenance;
    private final CampaignReminderConfigurationService campaignReminders;
    private final EntityManager entityManager;

    /** Khởi tạo công cụ với các thành phần phụ thuộc do Spring cung cấp. */
    public CurrentPoliciesTool(
            ChatAiDataShaper shaper,
            DatabaseQueryReader reader,
            RoomUtilityScheduleService utilitySchedules,
            RoomUtilityScheduleRepository utilityScheduleVersions,
            RegistrationService registrations,
            RoomTransferRequestService roomTransfers,
            SupportMaintenanceRequestService maintenance,
            CampaignReminderConfigurationService campaignReminders,
            EntityManager entityManager) {
        super(shaper, reader);
        this.utilitySchedules = utilitySchedules;
        this.utilityScheduleVersions = utilityScheduleVersions;
        this.registrations = registrations;
        this.roomTransfers = roomTransfers;
        this.maintenance = maintenance;
        this.campaignReminders = campaignReminders;
        this.entityManager = entityManager;
    }

    /** Tên công cụ gửi cho model. */
    @Override
    public String name() {
        return "quy_dinh_hien_hanh";
    }

    /** Mô tả công cụ gửi cho model (khi nào dùng, trả về gì). */
    @Override
    public String description() {
        return "Quy định và thời hạn ĐANG CẤU HÌNH trong hệ thống (có thể thay đổi theo thời gian, không có trong "
                + "tài liệu nội quy): ngày/giờ chốt chỉ số điện nước, hạn đóng tiền điện nước, ân hạn và mức xử lý "
                + "khi chậm đóng, mốc của kỳ này và kỳ sau, lịch mới sắp áp dụng; số đợt đăng ký KTX đang mở/sắp "
                + "mở với thời gian bắt đầu/kết thúc đăng ký và kỳ lưu trú; hạn thanh toán đơn đăng ký, hạn tất "
                + "toán khi chuyển phòng, số ngày tự xác nhận yêu cầu bảo trì. Giá "
                + "điện nước dùng bieu_gia_dien_nuoc; đơn đăng ký của chính sinh viên dùng xem_dang_ky_ktx.";
    }

    /** Nguồn dữ liệu (bật/tắt ở trang cấu hình chat AI) của công cụ. */
    @Override
    public String dataSourceId() {
        return ChatAiDataSources.POLICY_DATA;
    }

    /** Tham số model được truyền khi gọi công cụ. */
    @Override
    public List<ChatAiToolParameter> parameters() {
        return List.of(ChatAiToolParameter.oneOf(
                "chu_de",
                "Nhóm quy định: dien_nuoc (chốt số, hạn đóng điện nước), dang_ky (đợt đăng ký KTX), thanh_toan "
                        + "(các thời hạn thanh toán/tất toán), tat_ca.",
                List.of("dien_nuoc", "dang_ky", "thanh_toan", "tat_ca")));
    }

    /**
     * Thực thi công cụ: quy định và thời hạn ĐANG CẤU HÌNH trong hệ thống (có thể thay đổi theo thời gian, không có trong tài liệu nội quy): ngày/giờ chốt chỉ số điện nước, hạn đóng tiền điện nước, ân hạn và mức xử lý khi chậm đóng, mốc của kỳ này và kỳ sau, lịch mới sắp áp dụng.
     */
    @Override
    public ChatAiToolOutput execute(ChatAiToolArguments arguments) {
        Topic topic = Topic.parse(arguments.text("chu_de"));
        Map<String, Object> data = new LinkedHashMap<>();
        List<Map<String, Object>> rows = new ArrayList<>();
        data.put("now", DATE_TIME.format(Instant.now()));
        if (topic.includes(Topic.DIEN_NUOC)) data.put("utility", utilityPolicy(rows));
        if (topic.includes(Topic.DANG_KY)) data.put("registration", registrationCampaigns(rows));
        if (topic.includes(Topic.THANH_TOAN)) data.put("deadlines", deadlines(rows));
        return ChatAiToolOutput.of(shaper.tree(data), reader.table("policies", rows, rows.size()));
    }

    // ---------------------------------------------------------------- Điện nước

    /** Chính sách điện nước đang áp dụng: ngày/giờ chốt, hạn đóng, ân hạn, mốc kỳ này/kỳ sau. */
    private Map<String, Object> utilityPolicy(List<Map<String, Object>> rows) {
        Instant now = Instant.now();
        RoomUtilitySchedule active = utilitySchedules.activeAt(now).orElse(null);
        RoomUtilityPolicy policy = RoomUtilityPolicy.of(active);
        YearMonth thisMonth = YearMonth.now(BillMilestoneCalculator.ZONE);
        SchedulePreview current = utilitySchedules.example(policy, thisMonth);
        SchedulePreview next = utilitySchedules.example(policy, thisMonth.plusMonths(1));

        Map<String, Object> utility = new LinkedHashMap<>();
        utility.put("configured", active != null);
        utility.put("effectiveFrom", active == null ? null : DATE_TIME.format(active.getEffectiveFrom()));
        utility.put("rule", describe(policy));
        utility.put("closeDay", policy.closeDay());
        utility.put("closeHour", policy.closeHour());
        utility.put("paymentDaysAfterClose", policy.dueDayOfMonth() == null ? policy.paymentDays() : null);
        utility.put("dueDayOfMonth", policy.dueDayOfMonth());
        utility.put("dueTime", String.format("%02d:%02d", policy.dueHour(), policy.dueMinute()));
        utility.put("lateIssueRule", lateIssueRule(policy));
        utility.put("gracePeriodDays", policy.gracePeriodDays());
        utility.put("suspensionEnabled", policy.suspensionEnabled());
        utility.put("disciplineOverdueDays", policy.disciplineOverdueDays());
        utility.put("disciplineViolationCount", policy.disciplineViolationCount());
        utility.put("disciplineWindowMonths", policy.disciplineWindowMonths());
        utility.put("thisPeriod", milestones(current));
        utility.put("nextPeriod", milestones(next));
        utility.put("upcomingChanges", upcomingUtilityVersions(now));

        rows.add(row("Điện nước", "Quy định hiện hành", describe(policy)));
        rows.add(row("Điện nước", "Hóa đơn phát hành trễ", lateIssueRule(policy)));
        rows.add(row("Điện nước", "Chốt chỉ số tháng " + current.month(), DATE_TIME.format(current.closeAt())));
        rows.add(row("Điện nước", "Hạn đóng kỳ tháng " + current.month(), DATE_TIME.format(current.dueAt())));
        rows.add(row("Điện nước", "Hết ân hạn kỳ tháng " + current.month(), format(current.graceEndsAt())));
        rows.add(row("Điện nước", "Chốt chỉ số tháng " + next.month(), DATE_TIME.format(next.closeAt())));
        rows.add(row("Điện nước", "Hạn đóng kỳ tháng " + next.month(), DATE_TIME.format(next.dueAt())));
        return utility;
    }

    /** Các mốc (chốt, hạn đóng, hết ân hạn) của một kỳ điện nước. */
    private static Map<String, Object> milestones(SchedulePreview preview) {
        Map<String, Object> milestones = new LinkedHashMap<>();
        milestones.put("month", preview.month());
        milestones.put("closeAt", format(preview.closeAt()));
        milestones.put("dueSoonAt", format(preview.dueSoonAt()));
        milestones.put("dueAt", format(preview.dueAt()));
        milestones.put("finalWarningAt", format(preview.finalWarningAt()));
        milestones.put("graceEndsAt", format(preview.graceEndsAt()));
        milestones.put("disciplineAt", format(preview.disciplineAt()));
        return milestones;
    }

    /** Lịch đã được lưu nhưng chưa tới ngày hiệu lực: sinh viên cần biết trước khi lịch đổi. */
    private List<Map<String, Object>> upcomingUtilityVersions(Instant now) {
        return utilityScheduleVersions.findByEffectiveFromAfterOrderByEffectiveFromAsc(now).stream()
                .filter(version -> !RoomUtilityPolicy.DEFAULT_SCHEDULE_ID.equals(version.getId()))
                .map(version -> {
                    Map<String, Object> change = new LinkedHashMap<>();
                    change.put("effectiveFrom", DATE_TIME.format(version.getEffectiveFrom()));
                    change.put("rule", describe(RoomUtilityPolicy.of(version)));
                    return change;
                })
                .toList();
    }

    /** "chốt chỉ số 00:00 ngày 1 hằng tháng, hạn đóng 23:59, 9 ngày sau ngày chốt, ân hạn 5 ngày". */
    private static String describe(RoomUtilityPolicy policy) {
        String close = String.format("chốt chỉ số %02d:00 %s hằng tháng", policy.closeHour(), dayText(policy.closeDay()));
        String due = policy.dueDayOfMonth() == null
                ? String.format("hạn đóng %02d:%02d, %d ngày sau ngày chốt",
                        policy.dueHour(), policy.dueMinute(), policy.paymentDays())
                : String.format("hạn đóng %02d:%02d %s", policy.dueHour(), policy.dueMinute(),
                        dayText(policy.dueDayOfMonth()));
        return close + ", " + due + ", ân hạn " + policy.gracePeriodDays() + " ngày";
    }

    /** Hóa đơn phát hành trễ (thiếu số công tơ) được tính hạn lại từ ngày phát hành. */
    private static String lateIssueRule(RoomUtilityPolicy policy) {
        int days = policy.minPaymentDays() == null ? policy.paymentDays() : policy.minPaymentDays();
        return "Hóa đơn phát hành trễ có hạn đóng " + days + " ngày kể từ ngày phát hành";
    }

    /** Ngày trong tháng dạng chữ (ngày cuối tháng hiển thị riêng). */
    private static String dayText(int day) {
        return day >= 31 ? "ngày cuối tháng" : "ngày " + day;
    }

    // ---------------------------------------------------------------- Đợt đăng ký

    /** Các đợt đăng ký đang mở và sắp mở kèm thời gian. */
    private Map<String, Object> registrationCampaigns(List<Map<String, Object>> rows) {
        OffsetDateTime now = OffsetDateTime.now(VIETNAM);
        List<RegistrationCampaign> campaigns = entityManager
                .createQuery("select c from RegistrationCampaign c where c.cancelledAt is null "
                        + "order by c.registrationStart", RegistrationCampaign.class)
                .setHint("jakarta.persistence.query.timeout", QUERY_TIMEOUT_MS)
                .getResultList();
        List<RegistrationCampaign> open = byPhase(campaigns, CampaignPhase.OPEN, now);
        List<RegistrationCampaign> upcoming = byPhase(campaigns, CampaignPhase.UPCOMING, now);

        Map<String, Object> registration = new LinkedHashMap<>();
        registration.put("openCount", open.size());
        registration.put("upcomingCount", upcoming.size());
        registration.put("open", open.stream().limit(MAX_CAMPAIGNS).map(this::campaign).toList());
        registration.put("upcoming", upcoming.stream().limit(MAX_CAMPAIGNS).map(this::campaign).toList());
        if (reader.caller().role() != UserRole.STUDENT) {
            // Mốc nhắc BQL tạo đợt kỳ sau chỉ có ý nghĩa với cán bộ.
            registration.put("nextCampaignReminderDaysBefore", campaignReminders.getDaysBefore());
        }

        rows.add(row("Đăng ký KTX", "Số đợt đang mở", String.valueOf(open.size())));
        rows.add(row("Đăng ký KTX", "Số đợt sắp mở", String.valueOf(upcoming.size())));
        for (RegistrationCampaign campaign : open.stream().limit(MAX_CAMPAIGNS).toList()) {
            rows.add(row("Đăng ký KTX", "Đợt " + campaign.getName() + " kết thúc đăng ký",
                    format(campaign.getRegistrationEnd())));
        }
        for (RegistrationCampaign campaign : upcoming.stream().limit(MAX_CAMPAIGNS).toList()) {
            rows.add(row("Đăng ký KTX", "Đợt " + campaign.getName() + " bắt đầu đăng ký",
                    format(campaign.getRegistrationStart())));
        }
        return registration;
    }

    /** Lọc đợt đăng ký theo giai đoạn. */
    private static List<RegistrationCampaign> byPhase(
            List<RegistrationCampaign> campaigns, CampaignPhase phase, OffsetDateTime now) {
        return campaigns.stream().filter(campaign -> CampaignPhase.of(campaign, now) == phase).toList();
    }

    /** Thông tin rút gọn của một đợt đăng ký. */
    private Map<String, Object> campaign(RegistrationCampaign campaign) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("code", campaign.getCode());
        item.put("name", campaign.getName());
        item.put("registrationStart", format(campaign.getRegistrationStart()));
        item.put("registrationEnd", format(campaign.getRegistrationEnd()));
        item.put("stayStartDate", campaign.getStayStartDate() == null ? null : DATE.format(campaign.getStayStartDate()));
        item.put("stayEndDate", campaign.getStayEndDate() == null ? null : DATE.format(campaign.getStayEndDate()));
        item.put("stayMonths", campaign.getStayMonths());
        item.put("description", campaign.getDescription());
        item.put("checkInInstructions", campaign.getCheckInInstructions());
        return item;
    }

    // ---------------------------------------------------------------- Thời hạn khác

    /** Các thời hạn xử lý đang cấu hình (hoàn tiền, quyết toán...). */
    private Map<String, Object> deadlines(List<Map<String, Object>> rows) {
        Duration payment = registrations.paymentDeadline();
        Map<String, Object> deadlines = new LinkedHashMap<>();
        deadlines.put("registrationPaymentHours", payment.toMinutes() / 60.0);
        deadlines.put("registrationPaymentText", durationText(payment));
        deadlines.put("roomTransferSettlementDays", roomTransfers.settlementDeadlineDays());
        deadlines.put("maintenanceAutoConfirmDays", maintenance.autoConfirmDays());

        rows.add(row("Thanh toán", "Hạn thanh toán sau khi đăng ký KTX", durationText(payment)));
        rows.add(row("Thanh toán", "Hạn tất toán sau khi duyệt chuyển phòng",
                roomTransfers.settlementDeadlineDays() + " ngày"));
        rows.add(row("Bảo trì", "Tự xác nhận hoàn tất yêu cầu bảo trì sau",
                maintenance.autoConfirmDays() + " ngày"));
        return deadlines;
    }

    /** "24 giờ", "30 phút", "3 ngày": đổi sang ngày khi tròn ngày và từ 2 ngày trở lên. */
    private static String durationText(Duration duration) {
        long minutes = duration.toMinutes();
        long minutesPerDay = 24 * 60;
        if (minutes >= 2 * minutesPerDay && minutes % minutesPerDay == 0) return minutes / minutesPerDay + " ngày";
        if (minutes % 60 == 0) return minutes / 60 + " giờ";
        return minutes + " phút";
    }

    /** Một dòng bảng quy định: nhóm, mục, giá trị. */
    private static Map<String, Object> row(String group, String item, String value) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("group", group);
        row.put("item", item);
        row.put("value", value);
        return row;
    }

    /** Thời gian dạng chuỗi giờ Việt Nam. */
    private static String format(TemporalAccessor value) {
        return value == null ? null : DATE_TIME.format(value);
    }
}
