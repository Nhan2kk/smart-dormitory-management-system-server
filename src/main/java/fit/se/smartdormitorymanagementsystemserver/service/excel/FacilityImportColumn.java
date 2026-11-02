package fit.se.smartdormitorymanagementsystemserver.service.excel;

import java.util.List;

/**
 * Một cột của file mẫu nhập tài sản/phòng/nhân viên. FE nhận cột theo tên tiêu đề (bỏ dấu, bỏ "*",
 * bỏ phần trong ngoặc) nên khi đổi tên cột phải đổi cả bảng ánh xạ ở FE
 * ({@code common/utils/facility-import.ts}).
 *
 * @param choices giá trị cho danh sách chọn trong ô; rỗng nếu cột nhập tự do
 */
public record FacilityImportColumn(
        String header,
        int width,
        ExcelColumn.Align align,
        boolean required,
        String rule,
        String example,
        List<String> choices) {

    /** Cột nhập dạng văn bản kèm quy tắc và ví dụ. */
    public static FacilityImportColumn text(String header, int width, boolean required, String rule, String example) {
        return new FacilityImportColumn(header, width, ExcelColumn.Align.TEXT, required, rule, example, List.of());
    }

    /** Cột nhập dạng số kèm quy tắc và ví dụ. */
    public static FacilityImportColumn number(String header, int width, boolean required, String rule, String example) {
        return new FacilityImportColumn(header, width, ExcelColumn.Align.CENTER, required, rule, example, List.of());
    }

    /** Cột nhập chọn một trong các giá trị (có danh sách chọn trong Excel). */
    public static FacilityImportColumn choice(
            String header, int width, boolean required, String rule, String example, String... choices) {
        return new FacilityImportColumn(
                header, width, ExcelColumn.Align.CENTER, required, rule, example, List.of(choices));
    }
}
