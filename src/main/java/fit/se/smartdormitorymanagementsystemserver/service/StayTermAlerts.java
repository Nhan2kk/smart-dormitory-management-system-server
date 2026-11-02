package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.dashboard.AdminDashboardResponse;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomCheckoutRequestRepository;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Thẻ cảnh báo kỳ lưu trú trên bảng điều khiển admin (mục 5.1 và 11.1 đặc tả). */
@Component
public class StayTermAlerts {
    private final CampaignReminderConfigurationService reminderConfiguration;
    private final RegistrationCampaignRepository campaignRepository;
    private final RegistrationCampaignService campaignService;
    private final RoomCheckoutRequestRepository checkoutRepository;

    /** Tạo bộ tổng hợp cảnh báo kỳ lưu trú cho dashboard. */
    public StayTermAlerts(
            RegistrationCampaignRepository campaignRepository,
            RegistrationCampaignService campaignService,
            RoomCheckoutRequestRepository checkoutRepository,
            CampaignReminderConfigurationService reminderConfiguration) {
        this.campaignRepository = campaignRepository;
        this.campaignService = campaignService;
        this.checkoutRepository = checkoutRepository;
        this.reminderConfiguration = reminderConfiguration;
    }

    /** Cảnh báo kỳ lưu trú cho dashboard quản trị tại ngày cho trước. */
    @Transactional(readOnly = true)
    public AdminDashboardResponse.TermAlerts build(LocalDate today) {
        int maxDays = reminderConfiguration.getDaysBefore().getLast();
        List<AdminDashboardResponse.EndingTerm> ending = campaignRepository
                .findStayTermEndingBetween(today, today.plusDays(maxDays)).stream()
                .filter(campaign -> !today.isBefore(campaign.getStayStartDate()))
                .filter(campaign -> campaignService.findNextCampaign(campaign).isEmpty())
                .map(campaign -> new AdminDashboardResponse.EndingTerm(
                        campaign.getId(), campaign.getCode(), campaign.getName(), campaign.getStayEndDate(),
                        ChronoUnit.DAYS.between(today, campaign.getStayEndDate())))
                .toList();
        List<RoomCheckoutRequest> uninspected = checkoutRepository.findUninspectedTermEndDueBy(today.plusYears(5));
        long overdue = uninspected.stream()
                .filter(request -> request.getExpectedCheckoutDate().isBefore(today))
                .count();
        return new AdminDashboardResponse.TermAlerts(ending, uninspected.size(), overdue);
    }
}
