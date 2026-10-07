package fit.se.smartdormitorymanagementsystemserver.service.excel;

import java.util.function.Function;

/**
 * Một cột trong bảng Excel: tiêu đề, độ rộng (số ký tự) và cách lấy giá trị từ dòng dữ liệu.
 *
 * @param <T> kiểu dữ liệu của một dòng
 */
public record ExcelColumn<T>(String header, int width, Align align, Function<T, String> value) {

    public enum Align {
        LEFT,
        CENTER,
        /** Ô định dạng chữ: giữ số 0 đầu, không để Excel tự đổi sang số hoặc ngày. */
        TEXT
    }

    public static <T> ExcelColumn<T> left(String header, int width, Function<T, String> value) {
        return new ExcelColumn<>(header, width, Align.LEFT, value);
    }

    public static <T> ExcelColumn<T> center(String header, int width, Function<T, String> value) {
        return new ExcelColumn<>(header, width, Align.CENTER, value);
    }

    public static <T> ExcelColumn<T> text(String header, int width, Function<T, String> value) {
        return new ExcelColumn<>(header, width, Align.TEXT, value);
    }
}
