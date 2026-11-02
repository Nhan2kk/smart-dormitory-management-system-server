package fit.se.smartdormitorymanagementsystemserver.models.notification;

import lombok.Data;

/** Tệp đính kèm thông báo. */
@Data
public class NotificationAttachment {
    private String name;
    private String url;
    private String contentType;
    private Long size;
}
