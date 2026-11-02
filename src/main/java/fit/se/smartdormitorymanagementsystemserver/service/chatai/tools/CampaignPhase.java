package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import java.time.OffsetDateTime;

/** Giai đoạn hiện tại của một đợt đăng ký, suy ra từ mốc thời gian đã cấu hình (không lưu trong DB). */
enum CampaignPhase {
    OPEN,
    UPCOMING,
    CLOSED,
    CANCELLED;

    /** Giai đoạn của đợt đăng ký tại thời điểm cho trước (sắp mở, đang mở, đã đóng, đã hủy...). */
    static CampaignPhase of(RegistrationCampaign campaign, OffsetDateTime now) {
        if (campaign.getCancelledAt() != null) return CANCELLED;
        boolean ended = campaign.getRegistrationEnd() != null && !campaign.getRegistrationEnd().isAfter(now);
        if (campaign.getClosedEarlyAt() != null || ended) return CLOSED;
        if (campaign.getRegistrationStart() == null
                || campaign.getRegistrationEnd() == null
                || campaign.getRegistrationStart().isAfter(now)) {
            return UPCOMING;
        }
        return OPEN;
    }
}
