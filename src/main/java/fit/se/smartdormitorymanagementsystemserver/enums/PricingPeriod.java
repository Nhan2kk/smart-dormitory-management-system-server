package fit.se.smartdormitorymanagementsystemserver.enums;

/** Kỳ ở KTX dùng để tính giá phòng (6 tháng hoặc 1 năm). */
public enum PricingPeriod {
    SIX_MONTHS(6),
    ONE_YEAR(12);

    private final int months;

    /** Kỳ ở với số tháng tương ứng. */
    PricingPeriod(int months) {
        this.months = months;
    }

    /** Số tháng của kỳ ở. */
    public int getMonths() {
        return months;
    }

    /** Giá trị gửi qua API (dạng camelCase). */
    public String toWireValue() {
        return this == SIX_MONTHS ? "6months" : "1year";
    }

    /** Giá trị enum từ chuỗi API; chuỗi không hợp lệ thì báo lỗi. */
    public static PricingPeriod fromWireValue(String value) {
        if ("6months".equalsIgnoreCase(value)) {
            return SIX_MONTHS;
        }
        if ("1year".equalsIgnoreCase(value)) {
            return ONE_YEAR;
        }
        throw new IllegalArgumentException("Invalid pricing period: " + value);
    }
}
