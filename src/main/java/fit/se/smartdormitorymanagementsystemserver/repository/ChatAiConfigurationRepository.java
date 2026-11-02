package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.ChatAiConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu cấu hình trợ lý chat AI (PostgreSQL). */
public interface ChatAiConfigurationRepository extends JpaRepository<ChatAiConfiguration, String> {}
