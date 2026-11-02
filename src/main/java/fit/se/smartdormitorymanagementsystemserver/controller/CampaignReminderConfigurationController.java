package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.service.CampaignReminderConfigurationService;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** API cấu hình lịch nhắc sinh viên trước khi đợt đăng ký KTX kết thúc. */
@RestController
@RequestMapping("/management/registration-campaigns/reminder-configuration")
@PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAuthority('dot_dang_ky.quan_ly'))")
public class CampaignReminderConfigurationController {
    private final CampaignReminderConfigurationService service;

    /** Tạo controller dùng service cấu hình nhắc nhở. */
    public CampaignReminderConfigurationController(CampaignReminderConfigurationService service) {
        this.service = service;
    }

    /** Các mốc nhắc (số ngày trước khi đợt kết thúc). */
    public record ConfigurationResponse(List<Integer> daysBefore) {}
    /** Các mốc nhắc gửi lên (số ngày, phải là số nguyên dương). */
    public record ConfigurationRequest(List<BigDecimal> daysBefore) {}

    /** Các mốc nhắc đang áp dụng. */
    @PostMapping
    public ConfigurationResponse current() {
        return new ConfigurationResponse(service.getDaysBefore());
    }

    /** Lưu các mốc nhắc mới. */
    @PostMapping("/update")
    public ConfigurationResponse update(@RequestBody ConfigurationRequest request) {
        return new ConfigurationResponse(service.save(request.daysBefore()));
    }
}
