package fit.se.smartdormitorymanagementsystemserver.service.excel;

/**
 * Các cột của file mẫu nhập sinh viên. FE nhận cột theo tên tiêu đề (bỏ dấu, bỏ "*", bỏ phần
 * trong ngoặc) nên khi đổi tên cột phải đổi cả bảng ánh xạ ở FE
 * ({@code features/students/utils/student-import.ts}).
 */
public enum StudentImportColumn {
    STUDENT_CODE("Mã sinh viên *", 16, true, "Chữ và số, tối đa 30 ký tự; không trùng sinh viên đã có", "22000123"),
    FULL_NAME("Họ và tên *", 26, true, "Tối đa 150 ký tự", "Nguyễn Văn An"),
    GENDER("Giới tính *", 11, true, "Chọn Nam, Nữ hoặc Khác", "Nam"),
    DATE_OF_BIRTH("Ngày sinh (dd/mm/yyyy)", 14, false, "Ngày/tháng/năm, ví dụ 05/09/2004", "05/09/2004"),
    CCCD("CCCD", 16, false, "9 hoặc 12 chữ số", "079204001234"),
    EMAIL("Email", 28, false, "Địa chỉ email hợp lệ", "an.nv@example.edu.vn"),
    PHONE("Số điện thoại", 14, false, "10–11 số, bắt đầu bằng 0", "0901234567"),
    ADDRESS("Địa chỉ thường trú", 32, false, "Tối đa 255 ký tự", "12 Nguyễn Trãi, Quận 5, TP.HCM"),
    FACULTY("Khoa", 22, false, "Tối đa 150 ký tự", "Công nghệ thông tin"),
    MAJOR("Ngành", 22, false, "Tối đa 150 ký tự", "Kỹ thuật phần mềm"),
    CLASS_NAME("Lớp", 14, false, "Tối đa 100 ký tự", "DHKTPM18A"),
    COURSE("Khóa học", 12, false, "Tối đa 50 ký tự", "2022-2026"),
    NOTES("Ghi chú", 28, false, "Tối đa 1000 ký tự", "");

    private final String header;
    private final int width;
    private final boolean required;
    private final String rule;
    private final String example;

    /** Cột nhập sinh viên với tiêu đề, độ rộng, bắt buộc, quy tắc và ví dụ. */
    StudentImportColumn(String header, int width, boolean required, String rule, String example) {
        this.header = header;
        this.width = width;
        this.required = required;
        this.rule = rule;
        this.example = example;
    }

    /** Tiêu đề cột. */
    public String header() {
        return header;
    }

    /** Độ rộng cột (ký tự). */
    public int width() {
        return width;
    }

    /** Cột bắt buộc nhập. */
    public boolean required() {
        return required;
    }

    /** Quy tắc nhập của cột. */
    public String rule() {
        return rule;
    }

    /** Giá trị ví dụ. */
    public String example() {
        return example;
    }
}
