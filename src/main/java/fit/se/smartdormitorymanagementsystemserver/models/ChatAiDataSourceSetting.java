package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Data;

/** Nguồn dữ liệu được bật cho chat AI. */
@Data
@Embeddable
public class ChatAiDataSourceSetting {
    @Column(name = "source_id", length = 30, nullable = false)
    private String id;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;
}
