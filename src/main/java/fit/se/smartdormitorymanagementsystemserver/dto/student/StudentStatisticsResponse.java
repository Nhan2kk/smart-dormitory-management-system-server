package fit.se.smartdormitorymanagementsystemserver.dto.student;

import java.util.Map;

/**
 * @param residencyCounts số sinh viên theo trạng thái lưu trú (khóa = giá trị residencyStatus, đủ 6 trạng thái của
 *     StudentResidencyResolver) — đếm bằng đúng điều kiện lọc của danh sách nên luôn khớp khi bấm lọc.
 */
public record StudentStatisticsResponse(
        long totalStudents, long maleCount, long femaleCount, Map<String, Long> residencyCounts) {}
