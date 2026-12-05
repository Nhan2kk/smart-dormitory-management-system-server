package fit.se.smartdormitorymanagementsystemserver.dto.stayterm;

import fit.se.smartdormitorymanagementsystemserver.enums.StayTermType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Kỳ lưu trú kèm trạng thái theo ngày hiện tại và số đợt đăng ký thuộc kỳ. */
public record StayTermResponse(
        String id,
        String code,
        String name,
        String academicYear,
        StayTermType termType,
        LocalDate startDate,
        LocalDate endDate,
        /** Số tháng của kỳ theo quy tắc 15 ngày. */
        BigDecimal months,
        /** UPCOMING | IN_TERM | ENDED. */
        String status,
        long campaignCount,
        String description,
        String createdBy,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        long version) {}
