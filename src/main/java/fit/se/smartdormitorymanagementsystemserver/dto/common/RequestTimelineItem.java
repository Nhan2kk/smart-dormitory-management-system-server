package fit.se.smartdormitorymanagementsystemserver.dto.common;

import java.time.OffsetDateTime;

/** Dòng thời gian thô của 1 yêu cầu (chuyển phòng / trả phòng / hỗ trợ & bảo trì) — tính toán từ
 * submittedAt/processedAt/processedBy, không lưu bảng riêng. FE tự map status sang nhãn đa ngôn
 * ngữ (xem STUDENT_FLOWS_FE_INTEGRATION.md mục 5.2). */
public record RequestTimelineItem(String status, OffsetDateTime occurredAt, String actor) {}
