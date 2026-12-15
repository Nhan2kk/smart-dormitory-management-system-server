package fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign;

import java.time.LocalDate;

/** {@code stayStartDate}: ngày bắt đầu ở của đợt đang tạo/sửa; để trống = chỉ tính giường đang trống hiện tại. */
public record CampaignFreeBedsRequest(LocalDate stayStartDate) {}
