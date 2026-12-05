package fit.se.smartdormitorymanagementsystemserver.dto.building;

import java.time.LocalDate;
import java.util.List;

/**
 * Giới tính các tầng của 1 tòa trong 1 kỳ lưu trú. {@code started}: kỳ đã bắt đầu, giới tính của kỳ đã áp vào giới
 * tính hiện tại của tầng và không chỉnh theo kỳ được nữa.
 */
public record TermFloorGenderResponse(
        String stayTermId,
        String stayTermName,
        LocalDate startDate,
        LocalDate endDate,
        boolean started,
        String buildingId,
        String buildingName,
        List<Item> floors) {

    /**
     * {@code defaultGender}: giới tính hiện tại của tầng ("male" | "female" | null). {@code termGender}: giới tính đặt
     * riêng cho kỳ ("male" | "female" | "none"), null = theo mặc định. {@code gender}: giới tính áp dụng trong kỳ.
     * {@code registrations}: số đơn đang giữ chỗ của kỳ trên tầng.
     */
    public record Item(
            String floorId,
            String floorName,
            String defaultGender,
            String termGender,
            String gender,
            int registrations) {}
}
