package fit.se.smartdormitorymanagementsystemserver.dto.registration;

import jakarta.validation.constraints.NotBlank;

/** Đơn đăng ký ở KTX: đợt, giường chọn, thông tin liên hệ. */
public record RegistrationRequest(
        @NotBlank(message = "campaignId không được để trống") String campaignId,
        @NotBlank(message = "buildingId không được để trống") String buildingId,
        @NotBlank(message = "floorId không được để trống") String floorId,
        @NotBlank(message = "roomId không được để trống") String roomId,
        @NotBlank(message = "bedId không được để trống") String bedId,
        /** Chỉ dùng cho đợt cũ (6months | 1year); đợt theo kỳ lưu trú bỏ trống. */
        String pricingPeriod) {}
