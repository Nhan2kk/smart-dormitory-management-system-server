package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.CampaignReminderConfiguration;
import fit.se.smartdormitorymanagementsystemserver.repository.CampaignReminderConfigurationRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cấu hình các mốc nhắc sinh viên trước khi kỳ ở của đợt đăng ký kết thúc. */
@Service
public class CampaignReminderConfigurationService {
    static final List<Integer> DEFAULT_DAYS = List.of(14, 30, 45);
    private static final String ID = "DEFAULT";
    private final CampaignReminderConfigurationRepository repository;
    private final AuditLogService audit;
    private final CurrentUserService currentUser;

    /** Tạo dịch vụ cấu hình nhắc. */
    public CampaignReminderConfigurationService(CampaignReminderConfigurationRepository repository,
            AuditLogService audit, CurrentUserService currentUser) {
        this.repository = repository;
        this.audit = audit;
        this.currentUser = currentUser;
    }

    /** Các mốc nhắc (số ngày trước khi hết kỳ), mặc định 14, 30, 45. */
    @Transactional(readOnly = true)
    public List<Integer> getDaysBefore() {
        return repository.findById(ID)
                .map(configuration -> configuration.getDaysBefore().stream().sorted().toList())
                .orElse(DEFAULT_DAYS);
    }

    /** Lưu các mốc nhắc, ghi người cập nhật và nhật ký. */
    @Transactional
    public List<Integer> save(List<BigDecimal> requestedDays) {
        List<Integer> days = validate(requestedDays);
        List<Integer> previous = getDaysBefore();
        CampaignReminderConfiguration configuration = repository.findById(ID)
                .orElseGet(CampaignReminderConfiguration::new);
        configuration.setId(ID);
        configuration.setDaysBefore(new ArrayList<>(days));
        configuration.setUpdatedBy(currentUser.getCurrentUser());
        repository.save(configuration);
        audit.recordSuccessAfterCommit(AuditLogService.REGISTRATION_CATEGORY, "CAU_HINH_NHAC_DOT_KY_SAU",
                "Cấu hình thời gian thông báo đợt đăng ký", "CAMPAIGN_REMINDER_CONFIGURATION", ID,
                "Thời gian nhắc tạo đợt kỳ sau", Map.of("daysBefore", previous), Map.of("daysBefore", days),
                currentUser.getCurrentUser(), Map.of());
        return days;
    }

    /** Kiểm tra 1–10 mốc, mỗi mốc là số nguyên 1–365, không trùng; trả danh sách đã sắp xếp. */
    static List<Integer> validate(List<BigDecimal> requestedDays) {
        if (requestedDays == null || requestedDays.isEmpty() || requestedDays.size() > 10) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Cấu hình phải có từ 1 đến 10 mốc thời gian");
        }
        List<Integer> days;
        try {
            days = requestedDays.stream().map(day -> {
                if (day == null || day.signum() <= 0) throw new ArithmeticException();
                return day.intValueExact();
            }).sorted().toList();
        } catch (ArithmeticException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Số ngày thông báo trước phải là số nguyên dương không vượt quá 2147483647");
        }
        if (new HashSet<>(days).size() != days.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Các mốc thời gian không được trùng số ngày");
        }
        return days;
    }
}
