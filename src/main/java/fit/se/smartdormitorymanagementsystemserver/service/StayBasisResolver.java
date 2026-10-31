package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.CheckInType;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.ResidencyRecordType;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import fit.se.smartdormitorymanagementsystemserver.repository.CheckInRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.ResidencyRecordRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Căn cứ tính tiền của lần ở hiện tại, dùng chung cho chuyển phòng và trả phòng:
 * <ul>
 *   <li>Đơn theo kỳ lưu trú: tổng = N của đơn, mốc = ngày bắt đầu kỳ của đợt, giá = giá tháng đang áp dụng đã lưu.</li>
 *   <li>Đơn 6/12 tháng: ưu tiên snapshot cư trú/đăng ký; đơn cũ thiếu snapshot dùng tổng tiền đã chốt chia kỳ hạn.</li>
 * </ul>
 */
@Component
public class StayBasisResolver {
    static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final RegistrationRepository registrationRepository;
    private final CheckInRecordRepository checkInRecordRepository;
    private final ResidencyRecordRepository residencyRecordRepository;

    public StayBasisResolver(
            RegistrationRepository registrationRepository,
            CheckInRecordRepository checkInRecordRepository,
            ResidencyRecordRepository residencyRecordRepository) {
        this.registrationRepository = registrationRepository;
        this.checkInRecordRepository = checkInRecordRepository;
        this.residencyRecordRepository = residencyRecordRepository;
    }

    /**
     * @param totalMonths  tổng số tháng của kỳ (N, hoặc 6/12 với đơn cũ)
     * @param periodStart  mốc tính số tháng đã ở
     * @param monthlyPrice giá tháng đã chốt; null chỉ khi không có căn cứ giá lịch sử
     */
    public record StayBasis(
            Registration registration, BigDecimal totalMonths, LocalDate periodStart, BigDecimal monthlyPrice,
            boolean fixedTerm) {}

    public Optional<StayBasis> resolve(String studentId) {
        Optional<Registration> current = currentFixedTermRegistration(studentId);
        if (current.isPresent()) {
            Registration registration = current.get();
            LocalDate periodStart = registration.getCampaign() != null
                            && registration.getCampaign().getStayStartDate() != null
                    ? registration.getCampaign().getStayStartDate()
                    : registration.getStayStartDate();
            BigDecimal monthlyPrice = residencyRecordRepository.findFirstByStudent_IdOrderByEffectiveDateDesc(studentId)
                    .filter(record -> record.getRecordType() != ResidencyRecordType.CHECKOUT)
                    .map(ResidencyRecord::getMonthlyPrice)
                    .orElse(registration.getMonthlyPrice());
            if (monthlyPrice == null) {
                monthlyPrice = registration.getMonthlyPrice();
            }
            return Optional.of(new StayBasis(
                    registration, registration.getTotalMonths(), periodStart, monthlyPrice, true));
        }
        return checkInRecordRepository
                .findFirstByStudent_IdAndCheckInTypeOrderByCreatedAtDesc(studentId, CheckInType.REGISTRATION)
                .filter(checkIn -> checkIn.getRegistration() != null
                        && checkIn.getRegistration().getPricingPeriod() != null
                        && checkIn.getStayStartDate() != null)
                .map(checkIn -> new StayBasis(
                        checkIn.getRegistration(),
                        BigDecimal.valueOf(checkIn.getRegistration().getPricingPeriod().getMonths()),
                        checkIn.getStayStartDate(), legacyMonthlyPrice(studentId, checkIn.getRegistration()), false));
    }

    /**
     * Giá tháng đã chốt của đơn cũ 6/12 tháng: ưu tiên snapshot cư trú gần nhất (chưa trả phòng), rồi snapshot của
     * đơn; đơn rất cũ không có snapshot thì lấy tổng tiền đã chốt chia số tháng của kỳ.
     */
    private BigDecimal legacyMonthlyPrice(String studentId, Registration registration) {
        BigDecimal snapshot = residencyRecordRepository.findFirstByStudent_IdOrderByEffectiveDateDesc(studentId)
                .filter(record -> record.getRecordType() != ResidencyRecordType.CHECKOUT)
                .map(ResidencyRecord::getMonthlyPrice)
                .orElse(registration.getMonthlyPrice());
        if (snapshot != null) return snapshot;
        if (registration.getTotalAmount() == null || registration.getPricingPeriod() == null) return null;
        BigDecimal months = BigDecimal.valueOf(registration.getPricingPeriod().getMonths());
        return registration.getTotalAmount().divide(months, 2, RoundingMode.HALF_UP);
    }

    /**
     * Đơn theo kỳ của lần ở hiện tại: đơn Đã duyệt đã tới ngày bắt đầu ở (mới nhất); chưa có thì đơn Đã duyệt gần nhất
     * (sinh viên chưa tới ngày bắt đầu ở). Đơn kỳ sau chưa bắt đầu không thay đơn kỳ hiện tại.
     */
    public Optional<Registration> currentFixedTermRegistration(String studentId) {
        LocalDate today = LocalDate.now(VIETNAM_ZONE);
        List<Registration> all = registrationRepository
                .findByStudent_IdAndStatusIn(studentId, List.of(RegistrationStatus.APPROVED));
        List<Registration> approved = all.stream().filter(Registration::hasStayTerm).toList();
        boolean legacyStay = all.stream().anyMatch(registration -> registration.getPricingPeriod() != null);
        Comparator<Registration> byStart = Comparator.comparing(Registration::getStayStartDate);
        return approved.stream()
                .filter(registration -> !registration.getStayStartDate().isAfter(today))
                .max(byStart)
                .or(() -> legacyStay ? Optional.empty() : approved.stream().min(byStart));
    }
}
