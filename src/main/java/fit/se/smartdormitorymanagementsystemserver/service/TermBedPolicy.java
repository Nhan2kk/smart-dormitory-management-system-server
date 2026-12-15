package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Giường chọn được khi đăng ký một đợt có kỳ lưu trú (mục 7.1 đặc tả): giường Trống như hiện tại, hoặc giường đang
 * có người (Đang sử dụng / Đã giữ chỗ) mà mọi người đang giữ có ngày hết hạn ở trước ngày bắt đầu kỳ của đợt và chưa
 * ai đặt giường đó cho đợt này ("đặt trước giường"). Đặt trước không đổi trạng thái giường; giường được bàn giao vào
 * ngày bắt đầu ở.
 */
@Component
public class TermBedPolicy {
    static final List<RegistrationStatus> HOLDING_STATUSES =
            List.of(RegistrationStatus.PENDING_PAYMENT, RegistrationStatus.PAID, RegistrationStatus.APPROVED);
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final RegistrationRepository registrationRepository;

    /** Tạo chính sách giường theo kỳ ở. */
    public TermBedPolicy(RegistrationRepository registrationRepository) {
        this.registrationRepository = registrationRepository;
    }

    /** Ngày hết hạn ở của một đơn: ngày kết thúc kỳ (đơn mới) hoặc ngày thanh toán + 6/12 tháng (đơn cũ). */
    public static LocalDate expiryOf(Registration registration) {
        if (registration.hasStayTerm()) {
            return registration.getStayEndDate();
        }
        var end = ResidencyRecordService.expectedEndOf(registration, null);
        return end == null ? null : end.atZoneSameInstant(VIETNAM_ZONE).toLocalDate();
    }

    /** Giường đặt trước được cho đợt {@code campaign}: [bedId → ngày trống (ngày hết hạn ở muộn nhất + 1)]. */
    public Map<String, LocalDate> preBookableBeds(RegistrationCampaign campaign) {
        if (campaign == null || !campaign.hasStayTerm()) {
            return new HashMap<>();
        }
        return preBookableBeds(campaign.getId(), campaign.getStayStartDate());
    }

    /**
     * Như {@link #preBookableBeds(RegistrationCampaign)} cho đợt bắt đầu ở ngày {@code stayStart}; đợt chưa lưu thì
     * {@code campaignId} là null.
     */
    public Map<String, LocalDate> preBookableBeds(String campaignId, LocalDate stayStart) {
        Map<String, LocalDate> result = new HashMap<>();
        Map<String, List<Registration>> byBed = registrationRepository.findByStatusIn(HOLDING_STATUSES).stream()
                .collect(Collectors.groupingBy(registration -> registration.getBed().getId()));
        byBed.forEach((bedId, holders) -> {
            Bed bed = holders.get(0).getBed();
            LocalDate freeFrom = freeFrom(bed, holders, campaignId, stayStart);
            if (freeFrom != null) {
                result.put(bedId, freeFrom);
            }
        });
        return result;
    }

    /** Ngày giường sẽ trống nếu đặt trước được cho đợt; null nếu không đặt trước được. */
    public LocalDate preBookableFrom(Bed bed, RegistrationCampaign campaign) {
        if (campaign == null || !campaign.hasStayTerm()) {
            return null;
        }
        return freeFrom(bed, registrationRepository.findByBedIdAndStatusIn(bed.getId(), HOLDING_STATUSES),
                campaign.getId(), campaign.getStayStartDate());
    }

    /** Ngày giường đang có người/giữ chỗ sẽ trống trước kỳ của đợt; không đặt trước được thì null. */
    private static LocalDate freeFrom(
            Bed bed, List<Registration> holders, String campaignId, LocalDate stayStart) {
        if (bed.getStatus() != BedStatus.OCCUPIED && bed.getStatus() != BedStatus.RESERVED) {
            return null;
        }
        if (bed.getRoom() != null && bed.getRoom().getStatus() == RoomStatus.MAINTENANCE) {
            return null;
        }
        if (holders.isEmpty()) {
            return null;
        }
        LocalDate latest = null;
        for (Registration holder : holders) {
            if (holder.getCampaign() != null && holder.getCampaign().getId().equals(campaignId)) {
                return null;
            }
            LocalDate expiry = expiryOf(holder);
            if (expiry == null || !expiry.isBefore(stayStart)) {
                return null;
            }
            latest = latest == null || expiry.isAfter(latest) ? expiry : latest;
        }
        return latest.plusDays(1);
    }
}
