package fit.se.smartdormitorymanagementsystemserver.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Giải phóng giường của các yêu cầu trả phòng đã duyệt khi sinh viên đã qua ngày trả phòng dự kiến. */
@Component
public class RoomCheckoutScheduler {
    private static final Logger log = LoggerFactory.getLogger(RoomCheckoutScheduler.class);

    private final RoomCheckoutRequestService roomCheckoutRequestService;

    /** Tạo bộ lập lịch xử lý trả phòng. */
    public RoomCheckoutScheduler(RoomCheckoutRequestService roomCheckoutRequestService) {
        this.roomCheckoutRequestService = roomCheckoutRequestService;
    }

    /** Mỗi giờ (giờ Việt Nam) — đủ để giường được trả trong vòng 1 giờ sau nửa đêm ngày kế tiếp. */
    @Scheduled(cron = "${app.room-checkout.finalize-cron:0 5 * * * *}", zone = "Asia/Ho_Chi_Minh")
    public void finalizeDueCheckouts() {
        try {
            int finalized = roomCheckoutRequestService.finalizeDueCheckouts();
            if (finalized > 0) {
                log.info("Đã giải phóng giường cho {} yêu cầu trả phòng đến hạn", finalized);
            }
        } catch (RuntimeException exception) {
            log.error("Không thể xử lý các yêu cầu trả phòng đến hạn", exception);
        }
    }
}
