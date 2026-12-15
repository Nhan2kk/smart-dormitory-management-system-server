package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

/**
 * Tham số gợi ý cho đợt đăng ký kỳ sau (Bảng 8 đặc tả): {@code suggestion} có cùng dạng với body tạo đợt để FE điền
 * sẵn form; kèm số liệu tham khảo của đợt hiện tại.
 */
public record NextCampaignSuggestionResponse(
        String sourceCampaignId,
        String sourceCampaignCode,
        RegistrationCampaignSaveRequest suggestion,
        /** Số giường còn trống cho kỳ sau trong phạm vi tòa (mức tối đa của chỉ tiêu). */
        long bedCapacity,
        /** Số đơn đang chiếm suất của đợt hiện tại, để tham khảo. */
        long currentRegisteredCount) {}
