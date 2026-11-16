package fit.se.smartdormitorymanagementsystemserver.dto.student;

import java.util.List;

/** Lựa chọn cho bộ lọc danh sách sinh viên, lấy đủ từ toàn bộ hồ sơ (không phân trang). */
public record StudentFilterOptionsResponse(List<String> faculties, List<String> courses) {}
