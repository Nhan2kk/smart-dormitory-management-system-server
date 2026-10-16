package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.stereotype.Component;

/**
 * Đồng hồ dùng chung cho các phép so sánh thời gian của điện nước phòng (hạn gửi báo cáo, mốc đã tới
 * hay chưa). Mặc định là giờ hệ thống; test cố định được thời điểm bằng {@link #fixAt}.
 */
@Component
public class RoomUtilityClock {
  private Clock clock = Clock.systemUTC();

  /** Thời điểm hiện tại. */
  public Instant now() {
    return clock.instant();
  }

  /** Chỉ dùng trong test: cố định thời điểm hiện tại. */
  void fixAt(Instant at) {
    clock = Clock.fixed(at, ZoneOffset.UTC);
  }
}
