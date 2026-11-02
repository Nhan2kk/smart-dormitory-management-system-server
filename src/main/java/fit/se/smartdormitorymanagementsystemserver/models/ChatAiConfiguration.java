package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

/** Cấu hình trợ lý chat AI (bảng chat_ai_configurations). */
@Data
@Entity
@Table(name = "chat_ai_configurations")
public class ChatAiConfiguration {
    @Id
    @Column(length = 30, nullable = false, updatable = false)
    private String id;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "regulations_only", nullable = false)
    private boolean regulationsOnly;

    @Column(name = "allow_out_of_scope", nullable = false)
    private boolean allowOutOfScope;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "chat_ai_data_sources", joinColumns = @JoinColumn(name = "configuration_id"))
    @OrderColumn(name = "display_order")
    private List<ChatAiDataSourceSetting> dataSources = new ArrayList<>();

    @Column(name = "welcome_message", length = 300, nullable = false)
    private String welcomeMessage;

    @Column(name = "fallback_message", length = 300, nullable = false)
    private String fallbackMessage;

    @Column(length = 20, nullable = false)
    private String tone;

    @Column(length = 5, nullable = false)
    private String language;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "chat_ai_quick_questions", joinColumns = @JoinColumn(name = "configuration_id"))
    @OrderColumn(name = "display_order")
    private List<ChatAiQuickQuestion> quickQuestions = new ArrayList<>();

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** Admin lưu cấu hình gần nhất; null khi hệ thống tự tạo cấu hình mặc định. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by", columnDefinition = "varchar(36)")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private User updatedBy;

    /** Trước khi lưu: ghi thời điểm cập nhật. */
    @PrePersist
    @PreUpdate
    void updateTimestamp() {
        updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    /** Id người cập nhật (đọc từ quan hệ, không nạp entity). */
    public String updatedById() {
        return updatedBy == null ? null : updatedBy.getId();
    }
}
