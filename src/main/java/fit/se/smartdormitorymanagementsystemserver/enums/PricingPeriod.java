package fit.se.smartdormitorymanagementsystemserver.enums;

public enum PricingPeriod {
    SIX_MONTHS(6),
    ONE_YEAR(12);

    private final int months;

    PricingPeriod(int months) {
        this.months = months;
    }

    public int getMonths() {
        return months;
    }

    public String toWireValue() {
        return this == SIX_MONTHS ? "6months" : "1year";
    }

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
