package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.CampaignReminderConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu cấu hình nhắc hạn đợt đăng ký (PostgreSQL). */
public interface CampaignReminderConfigurationRepository extends JpaRepository<CampaignReminderConfiguration, String> {}
