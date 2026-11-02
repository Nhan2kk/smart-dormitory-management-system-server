package fit.se.smartdormitorymanagementsystemserver.models.notification;

import fit.se.smartdormitorymanagementsystemserver.enums.NotificationAudienceType;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** Đối tượng nhận thông báo. */
@Data
public class NotificationAudience {
    private NotificationAudienceType type;
    private List<String> targetIds = new ArrayList<>();
}
