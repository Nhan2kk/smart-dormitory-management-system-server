package fit.se.smartdormitorymanagementsystemserver.dto.building;

import java.time.LocalDate;

/** Kỳ lưu trú chưa bắt đầu, chọn được khi đặt giới tính theo kỳ. */
public record TermGenderStayTermResponse(
        String id, String code, String name, LocalDate startDate, LocalDate endDate) {}
