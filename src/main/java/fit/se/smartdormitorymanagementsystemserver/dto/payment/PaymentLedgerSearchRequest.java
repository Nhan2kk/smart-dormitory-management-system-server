package fit.se.smartdormitorymanagementsystemserver.dto.payment;

/**
 * Bộ lọc chung cho tab Khoản phải thu và tab Giao dịch thanh toán.
 *
 * @param status     paid | unpaid | overdue (chỉ dùng cho khoản phải thu)
 * @param chargeType registration | maintenanceCost | checkoutSettlement | roomTransferSettlement
 * @param method     transfer | cash | other (chỉ dùng cho giao dịch)
 * @param dateFrom   yyyy-MM-dd theo giờ Việt Nam; khoản phải thu lọc theo ngày tạo, giao dịch theo ngày thanh toán
 * @param sortBy     khóa cột bảng để sắp xếp; bỏ trống thì mới nhất trước
 */
public record PaymentLedgerSearchRequest(
        Integer page,
        Integer size,
        String keyword,
        String status,
        String chargeType,
        String building,
        String method,
        String dateFrom,
        String dateTo,
        String sortBy,
        String sortDirection) {}
