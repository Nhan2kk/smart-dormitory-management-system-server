package fit.se.smartdormitorymanagementsystemserver.dto.registration;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Xem trước số tiền đăng ký theo kỳ lưu trú (chưa lưu): kỳ của đợt, ngày bắt đầu ở của sinh viên, số tháng của kỳ
 * (N), số tháng phải đóng, cách tính và số tiền = giá tháng × số tháng phải đóng.
 */
public record RegistrationPricePreviewResponse(
        String campaignId,
        String roomId,
        LocalDate termStartDate,
        LocalDate termEndDate,
        LocalDate stayStartDate,
        BigDecimal totalMonths,
        BigDecimal billedMonths,
        BigDecimal monthlyPrice,
        BigDecimal totalAmount,
        /** true = đăng ký trước/đúng ngày bắt đầu kỳ (đóng cả kỳ). */
        boolean beforeTerm,
        String explanation,
        LocalDate registrationDate) {

    /** Đợt đăng ký và phòng cần xem trước giá. */
    public record Request(String campaignId, String roomId) {}
}
