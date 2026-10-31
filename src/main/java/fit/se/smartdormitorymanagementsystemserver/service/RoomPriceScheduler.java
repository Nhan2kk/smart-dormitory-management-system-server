package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.RoomPriceChangeStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RoomPriceChange;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomPriceChangeRepository;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Áp các lịch đổi giá đã đến hạn. Ngoài lần chạy 00:05 hằng ngày còn chạy bù định kỳ để không bỏ sót lịch
 * khi server khởi động lại sau mốc giờ đó; {@link RoomTypeService#applyScheduled} bảo đảm chỉ áp một lần.
 */
@Component
public class RoomPriceScheduler {
    private static final Logger log = LoggerFactory.getLogger(RoomPriceScheduler.class);

    private final RoomPriceChangeRepository changes;
    private final RoomTypeService pricing;

    public RoomPriceScheduler(RoomPriceChangeRepository changes, RoomTypeService pricing) {
        this.changes = changes;
        this.pricing = pricing;
    }

    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Ho_Chi_Minh")
    @Scheduled(fixedDelayString = "${app.room-pricing.catch-up-ms:60000}", initialDelayString = "10000")
    public void applyDue() {
        LocalDate today = LocalDate.now(RoomTypeService.VN);
        for (RoomPriceChange change : changes.findByStatusAndEffectiveFromLessThanEqualOrderByEffectiveFromAscCreatedAtAsc(
                RoomPriceChangeStatus.SCHEDULED, today)) {
            try {
                pricing.applyScheduled(change.getId());
            } catch (RuntimeException e) {
                log.error("Không áp dụng được lịch giá {}", change.getId(), e);
            }
        }
    }
}
