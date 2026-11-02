package fit.se.smartdormitorymanagementsystemserver.enums;

/** Lý do giao dịch SePay cần BQL xem xét (sai số tiền, không thấy mã, đã thanh toán...). */
public enum SepayReviewReason { AMOUNT_MISMATCH, CODE_NOT_FOUND, NO_CODE, REGISTRATION_NOT_PENDING, ALREADY_PAID, BILL_NOT_PAYABLE }
