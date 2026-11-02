package fit.se.smartdormitorymanagementsystemserver.dto.regulation;

import fit.se.smartdormitorymanagementsystemserver.models.RegulationCategory;

/** Danh mục nội quy kèm số văn bản. */
public record RegulationCategoryResponse(String id, String name, int displayOrder, long documentCount) {
    /** Tạo dữ liệu trả về từ RegulationCategory. */
    public static RegulationCategoryResponse from(RegulationCategory category, long documentCount) {
        return new RegulationCategoryResponse(
                category.getId(), category.getName(), category.getDisplayOrder(), documentCount);
    }
}
