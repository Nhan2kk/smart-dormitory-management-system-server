package fit.se.smartdormitorymanagementsystemserver.dto.stayterm;

import fit.se.smartdormitorymanagementsystemserver.enums.StayTermType;
import java.time.LocalDate;

/**
 * Tạo/sửa kỳ lưu trú. academicYear dạng "yyyy-yyyy"; name để trống thì BE tự đặt theo loại kỳ và năm học;
 * version bắt buộc khi sửa.
 */
public record StayTermSaveRequest(
        String academicYear,
        StayTermType termType,
        String name,
        LocalDate startDate,
        LocalDate endDate,
        String description,
        Long version) {}
