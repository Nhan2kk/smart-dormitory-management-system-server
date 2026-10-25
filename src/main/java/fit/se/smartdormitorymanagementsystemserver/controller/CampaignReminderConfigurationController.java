package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.service.CampaignReminderConfigurationService;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/management/registration-campaigns/reminder-configuration")
@PreAuthorize("hasRole('ADMIN') or (hasRole('EMPLOYEE') and hasAuthority('dot_dang_ky.quan_ly'))")
public class CampaignReminderConfigurationController {
    private final CampaignReminderConfigurationService service;

    public CampaignReminderConfigurationController(CampaignReminderConfigurationService service) {
        this.service = service;
    }

    public record ConfigurationResponse(List<Integer> daysBefore) {}
    public record ConfigurationRequest(List<BigDecimal> daysBefore) {}

    @PostMapping
    public ConfigurationResponse current() {
        return new ConfigurationResponse(service.getDaysBefore());
    }

    @PostMapping("/update")
    public ConfigurationResponse update(@RequestBody ConfigurationRequest request) {
        return new ConfigurationResponse(service.save(request.daysBefore()));
    }
}
