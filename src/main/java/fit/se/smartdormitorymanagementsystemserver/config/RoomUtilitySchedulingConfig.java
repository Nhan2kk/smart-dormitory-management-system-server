package fit.se.smartdormitorymanagementsystemserver.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/** Keep slow IoT closing and notification delivery from delaying payment deadline scans. */
@Configuration
public class RoomUtilitySchedulingConfig {
  /** Bộ lập lịch riêng 3 luồng cho tác vụ điện nước (chốt kỳ, nhắc hạn), tách khỏi bộ lập lịch chung. */
  @Bean(name = "roomUtilityTaskScheduler", defaultCandidate = false)
  public ThreadPoolTaskScheduler roomUtilityTaskScheduler() {
    var scheduler = new ThreadPoolTaskScheduler();
    scheduler.setPoolSize(3);
    scheduler.setThreadNamePrefix("room-utility-");
    return scheduler;
  }
}
