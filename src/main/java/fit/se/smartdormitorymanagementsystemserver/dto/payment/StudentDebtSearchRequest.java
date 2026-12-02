package fit.se.smartdormitorymanagementsystemserver.dto.payment;

/**
 * @param group      outstanding (còn nợ, gồm quá hạn) | overdue | dueSoon | paid | all
 * @param chargeType registration | maintenanceCost | checkoutSettlement | roomTransferSettlement
 * @param sortBy     khóa cột của bảng: item | amount | dueDate | paidAt | status; bỏ trống = thứ tự mặc định
 * @param sortDirection asc | desc
 */
public record StudentDebtSearchRequest(
        Integer page, Integer size, String group, String chargeType, String sortBy, String sortDirection) {

    /** Tạo bộ lọc không kèm sắp xếp theo cột (dùng thứ tự mặc định). */
    public StudentDebtSearchRequest(Integer page, Integer size, String group, String chargeType) {
        this(page, size, group, chargeType, null, null);
    }
}
