package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Cấu hình nhắc hạn đợt đăng ký (bảng campaign_reminder_configurations). */
@Data
@Entity
@Table(name = "campaign_reminder_configurations")
public class CampaignReminderConfiguration {
    @Id
    @Column(length = 30, nullable = false, updatable = false)
    private String id;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "campaign_reminder_milestones", joinColumns = @JoinColumn(name = "configuration_id"))
    @OrderColumn(name = "display_order")
    @Column(name = "days_before", nullable = false)
    private List<Integer> daysBefore = new ArrayList<>();

    /** Admin lưu cấu hình gần nhất; null khi hệ thống tự tạo cấu hình mặc định. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by", columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User updatedBy;

    /** Id người cập nhật (đọc từ quan hệ, không nạp entity). */
    public String updatedById() {
        return updatedBy == null ? null : updatedBy.getId();
    }
}
