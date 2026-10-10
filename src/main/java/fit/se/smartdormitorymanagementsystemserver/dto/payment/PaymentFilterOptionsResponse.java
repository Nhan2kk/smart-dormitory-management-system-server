package fit.se.smartdormitorymanagementsystemserver.dto.payment;

import java.util.List;

/** Giá trị lọc lấy từ chính dữ liệu thanh toán: các tòa đang có khoản thu. */
public record PaymentFilterOptionsResponse(List<String> buildings) {}
