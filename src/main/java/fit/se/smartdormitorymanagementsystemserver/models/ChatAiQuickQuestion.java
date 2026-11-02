package fit.se.smartdormitorymanagementsystemserver.models;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Data;

/** Câu hỏi gợi ý của chat AI. */
@Data
@Embeddable
public class ChatAiQuickQuestion {
    @Column(name = "question_id", length = 60, nullable = false)
    private String id;

    @Column(name = "text_key", length = 300, nullable = false)
    private String textKey;
}
