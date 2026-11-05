package fit.se.smartdormitorymanagementsystemserver.dto.regulation;

import java.util.List;

/** Danh mục nội quy cho sinh viên: tổng số văn bản đã công bố và số văn bản đã công bố của từng danh mục. */
public record StudentRegulationCategoriesResponse(long total, List<RegulationCategoryResponse> categories) {}
