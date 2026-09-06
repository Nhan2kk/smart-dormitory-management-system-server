package fit.se.smartdormitorymanagementsystemserver.dto.regulation;

import fit.se.smartdormitorymanagementsystemserver.models.RegulationCategory;

public record RegulationCategoryResponse(String id, String name, int displayOrder, long documentCount) {
    public static RegulationCategoryResponse from(RegulationCategory category, long documentCount) {
        return new RegulationCategoryResponse(
                category.getId(), category.getName(), category.getDisplayOrder(), documentCount);
    }
}
