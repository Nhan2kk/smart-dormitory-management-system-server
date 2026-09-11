package fit.se.smartdormitorymanagementsystemserver.models.notification;

import lombok.Data;

@Data
public class NotificationAttachment {
    private String name;
    private String url;
    private String contentType;
    private Long size;
}
