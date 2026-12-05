package fit.se.smartdormitorymanagementsystemserver.enums;

/** Loại kỳ lưu trú trong một năm học. */
public enum StayTermType {
    /** Cả năm học (thường 01/08 → 31/05). */
    FULL_YEAR("CN", "Năm học"),
    /** Học kỳ 1. */
    SEMESTER_1("HK1", "Học kỳ 1"),
    /** Học kỳ 2. */
    SEMESTER_2("HK2", "Học kỳ 2"),
    /** Học kỳ hè. */
    SUMMER("HE", "Học kỳ hè");

    private final String shortCode;
    private final String label;

    StayTermType(String shortCode, String label) {
        this.shortCode = shortCode;
        this.label = label;
    }

    /** Hậu tố mã kỳ (CN, HK1, HK2, HE). */
    public String shortCode() {
        return shortCode;
    }

    /** Tên hiển thị tiếng Việt của loại kỳ. */
    public String label() {
        return label;
    }
}
