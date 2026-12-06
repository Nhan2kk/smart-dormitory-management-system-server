package fit.se.smartdormitorymanagementsystemserver.dto.notification;

import fit.se.smartdormitorymanagementsystemserver.enums.NotificationAudienceType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Lấy nhãn hiển thị của các đối tượng nhận đã chọn (vd. khi gửi lại hoặc sửa thông báo cũ). */
public record NotificationTargetResolveRequest(
        @NotNull NotificationAudienceType type,
        @NotNull @Size(max = 1000) List<String> ids) {
}
