package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifySourceType;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.NotifyRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Tới ngày sinh nhật thì tạo thông báo chúc mừng cho người đó (mọi tài khoản đang hoạt động).
 * Mỗi người chỉ nhận một lời chúc mỗi năm.
 */
@Component
public class BirthdayGreetingScheduler {
    private static final Logger log = LoggerFactory.getLogger(BirthdayGreetingScheduler.class);
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    static final String TITLE = "Chúc mừng sinh nhật! 🎂";

    private final UserRepository userRepository;
    private final NotifyRepository notifyRepository;
    private final NotifyService notifyService;

    /** Tạo tác vụ chúc mừng sinh nhật. */
    public BirthdayGreetingScheduler(
            UserRepository userRepository, NotifyRepository notifyRepository, NotifyService notifyService) {
        this.userRepository = userRepository;
        this.notifyRepository = notifyRepository;
        this.notifyService = notifyService;
    }

    /** Đúng 0h ngày mới gửi lời chúc; các giờ sau trong ngày chỉ gửi bù cho ai chưa nhận (vd. lúc 0h server đang tắt). */
    @Scheduled(cron = "0 0 * * * *", zone = "Asia/Ho_Chi_Minh")
    public void run() {
        LocalDate today = LocalDate.now(VIETNAM_ZONE);
        List<User> users = userRepository.findActiveByBirthday(today.getMonthValue(), today.getDayOfMonth());
        for (User user : users) {
            String eventId = "BIRTHDAY:" + today.getYear() + ":" + user.getId();
            if (notifyRepository.existsBySourceTypeAndSourceIdAndRecipientId(
                    NotifySourceType.SYSTEM, eventId, user.getId())) {
                continue;
            }
            try {
                notifyService.createSystemNotify(eventId, TITLE, content(user), NotifyKind.SUCCESS,
                        NotificationPriority.NORMAL, null, false, List.of(user));
            } catch (RuntimeException exception) {
                log.warn("Không gửi được lời chúc sinh nhật cho {}", user.getId(), exception);
            }
        }
    }

    /** Nội dung lời chúc. */
    static String content(User user) {
        return "Chúc " + user.getFullName() + " sinh nhật vui vẻ !!!";
    }
}
