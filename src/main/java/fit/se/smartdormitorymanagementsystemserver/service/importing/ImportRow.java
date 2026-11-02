package fit.se.smartdormitorymanagementsystemserver.service.importing;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;

/** Một dòng dữ liệu FE đã đọc từ file: đọc ô có kiểm tra kiểu, lỗi luôn kèm mã và tên cột. */
public final class ImportRow {
    private static final int MAX_COLUMNS = 40;
    private static final int MAX_CELL_LENGTH = 1500;
    private static final DateTimeFormatter VIETNAMESE_DATE =
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);

    private final Map<String, Object> values;
    private final int rowNumber;

    /** Một dòng dữ liệu nhập kèm số dòng trên file Excel. */
    public ImportRow(Map<String, Object> values, int fallbackRowNumber) {
        this.values = values;
        this.rowNumber = parseRowNumber(values, fallbackRowNumber);
    }

    /** Số dòng gốc trong file (FE gửi kèm); thiếu thì dùng vị trí trong danh sách. */
    public int rowNumber() {
        return rowNumber;
    }

    /** Chặn dòng có cấu trúc lồng nhau hoặc ô quá dài trước khi xử lý nghiệp vụ. */
    public void assertFlat() {
        boolean tooLong = values.size() > MAX_COLUMNS || values.values().stream().anyMatch(value ->
                value instanceof Map<?, ?> || value instanceof List<?>
                        || value != null && value.toString().length() > MAX_CELL_LENGTH);
        if (tooLong) {
            throw invalid("Dòng chứa dữ liệu lồng nhau hoặc giá trị quá dài (tối đa 1500 ký tự/ô)", "INVALID_ROW");
        }
    }

    /** Giá trị chuỗi đã cắt khoảng trắng; không có thì null. */
    public String text(String key) {
        Object value = values.get(key);
        return value == null ? "" : String.valueOf(value).trim();
    }

    /** Giá trị bắt buộc; thiếu thì báo lỗi kèm tên trường. */
    public String required(String key) {
        String value = text(key);
        if (value.isBlank()) throw invalid("Thiếu cột bắt buộc: " + key, "REQUIRED_FIELD", key);
        return value;
    }

    /** Giá trị tùy chọn; rỗng thì null. */
    public String optional(String key) {
        String value = text(key);
        return value.isBlank() ? null : value;
    }

    /** Ngày dạng yyyy-MM-dd hoặc dd/MM/yyyy. */
    public LocalDate date(String key) {
        String value = text(key);
        if (value.isBlank()) return null;
        try {
            return LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDate.parse(value, VIETNAMESE_DATE);
            } catch (DateTimeParseException e) {
                throw invalid("Ngày không hợp lệ tại " + key + ": " + value, "INVALID_DATE", key);
            }
        }
    }

    /** Giá trị số thập phân; sai định dạng thì báo lỗi. */
    public BigDecimal decimal(String key) {
        String value = text(key);
        if (value.isBlank()) return null;
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            throw invalid("Số không hợp lệ tại " + key, "INVALID_NUMBER", key);
        }
    }

    /** Báo lỗi nếu chuỗi dài quá giới hạn. */
    public static void maxLength(String value, int max, String label) {
        if (value != null && value.length() > max) {
            throw invalid(label + " tối đa " + max + " ký tự", "FIELD_TOO_LONG");
        }
    }

    /** Lỗi dữ liệu dòng với mã lỗi. */
    public static ApiException invalid(String message, String code) {
        return new ApiException(HttpStatus.BAD_REQUEST, message, code, null);
    }

    /** Lỗi dữ liệu dòng với mã lỗi và trường gây lỗi. */
    public static ApiException invalid(String message, String code, String field) {
        return new ApiException(HttpStatus.BAD_REQUEST, message, code, null, Map.of("field", field));
    }

    /** Số dòng Excel trong dữ liệu; không có thì dùng số dòng dự phòng. */
    private static int parseRowNumber(Map<String, Object> values, int fallback) {
        Object value = values.get("rowNumber");
        try {
            int number = Integer.parseInt(String.valueOf(value).trim());
            return number >= 1 ? number : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
