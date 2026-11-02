package fit.se.smartdormitorymanagementsystemserver.service.excel;

import java.util.List;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFRichTextString;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;

/**
 * Vẽ một bảng theo bố cục chung của hệ thống: tiêu đề, dòng mô tả, hàng tiêu đề cột tô màu
 * sidebar, dữ liệu kẻ viền xen kẽ màu, cố định hàng tiêu đề và in ngang vừa khổ giấy.
 *
 * @param <T> kiểu dữ liệu của một dòng
 */
public final class ExcelTableSheet<T> {
    /** Bảng bắt đầu ở hàng thứ 4 (chỉ số 3): hàng 1 tiêu đề, hàng 2 mô tả, hàng 3 để trống. */
    public static final int HEADER_ROW = 3;

    private final XSSFSheet sheet;
    private final ExcelStyleSet styles;
    private final List<ExcelColumn<T>> columns;
    private int rowCount;

    /** Bảng dữ liệu trên một sheet với các cột cho trước. */
    public ExcelTableSheet(XSSFSheet sheet, ExcelStyleSet styles, List<ExcelColumn<T>> columns) {
        this.sheet = sheet;
        this.styles = styles;
        this.columns = columns;
    }

    /** Ghi tiêu đề và phụ đề trải trên các cột. */
    public ExcelTableSheet<T> heading(String title, String subtitle) {
        writeMerged(0, title, styles.title(), 26);
        writeMerged(1, subtitle, styles.subtitle(), 18);
        return this;
    }

    /** Chỉ hàng tiêu đề; hàng 2 để dành cho {@link #noteRow(String)}. */
    public ExcelTableSheet<T> heading(String title) {
        writeMerged(0, title, styles.title(), 26);
        return this;
    }

    /** Dải tiêu đề nền màu chủ đạo: tiêu đề lớn và dòng chữ nhỏ bên dưới trong cùng một ô. */
    public ExcelTableSheet<T> banner(String title, String caption) {
        XSSFRichTextString text = new XSSFRichTextString(title + '\n' + caption);
        text.applyFont(title.length() + 1, text.length(), styles.bannerCaption().getFont());
        writeMerged(0, "", styles.banner(), 46).setCellValue(text);
        return this;
    }

    /** Nhãn "BẮT BUỘC"/"Tùy chọn" ở hàng ngay trên tiêu đề cột (hàng này FE không đọc). */
    public ExcelTableSheet<T> requirementRow(List<Boolean> required) {
        XSSFRow row = sheet.createRow(HEADER_ROW - 1);
        row.setHeightInPoints(16);
        for (int index = 0; index < columns.size(); index++) {
            boolean value = required.get(index);
            XSSFCell cell = row.createCell(index);
            cell.setCellValue(value ? "BẮT BUỘC" : "Tùy chọn");
            cell.setCellStyle(styles.chip(value));
        }
        return this;
    }

    /** Ghi chú hiện khi rê chuột vào tiêu đề cột; chuỗi rỗng thì bỏ qua cột đó. */
    public ExcelTableSheet<T> headerNotes(List<String> notes) {
        XSSFDrawing drawing = sheet.createDrawingPatriarch();
        XSSFRow header = sheet.getRow(HEADER_ROW);
        for (int index = 0; index < columns.size(); index++) {
            String note = notes.get(index);
            if (note == null || note.isBlank()) continue;
            XSSFClientAnchor anchor = drawing.createAnchor(
                    0, 0, 0, 0, index, HEADER_ROW + 1, index + 3, HEADER_ROW + 5);
            XSSFComment comment = drawing.createCellComment(anchor);
            comment.setString(new XSSFRichTextString(note));
            comment.setAuthor("Ký túc xá");
            header.getCell(index).setCellComment(comment);
        }
        return this;
    }

    /** Tô ô "Có" (đỏ đậm) và "Không" (xanh) ở cột {@code columnIndex} của các dòng đã ghi. */
    public ExcelTableSheet<T> requirementColumn(int columnIndex, List<Boolean> required) {
        for (int offset = 0; offset < Math.min(rowCount, required.size()); offset++) {
            sheet.getRow(HEADER_ROW + 1 + offset)
                    .getCell(columnIndex)
                    .setCellStyle(styles.requirement(required.get(offset), offset));
        }
        return this;
    }

    /** Hàng mô tả dạng ghi chú (nền nhạt), dùng cho file mẫu thay cho dòng mô tả thường. */
    public ExcelTableSheet<T> noteRow(String note) {
        writeMerged(1, note, styles.note(), 32);
        return this;
    }

    /** Ghi dòng tên cột và độ rộng cột. */
    public ExcelTableSheet<T> header() {
        XSSFRow row = sheet.createRow(HEADER_ROW);
        row.setHeightInPoints(30);
        for (int index = 0; index < columns.size(); index++) {
            ExcelColumn<T> column = columns.get(index);
            XSSFCell cell = row.createCell(index);
            cell.setCellValue(column.header());
            cell.setCellStyle(styles.header());
            sheet.setColumnWidth(index, column.width() * 256);
        }
        sheet.createFreezePane(0, HEADER_ROW + 1);
        return this;
    }

    /** Ghi các dòng dữ liệu (tô xen kẽ). */
    public ExcelTableSheet<T> rows(List<T> items) {
        rowCount = items.size();
        for (int offset = 0; offset < items.size(); offset++) {
            XSSFRow row = sheet.createRow(HEADER_ROW + 1 + offset);
            row.setHeightInPoints(20);
            T item = items.get(offset);
            for (int index = 0; index < columns.size(); index++) {
                ExcelColumn<T> column = columns.get(index);
                XSSFCell cell = row.createCell(index);
                String value = column.value().apply(item);
                cell.setCellValue(value == null ? "" : value);
                cell.setCellStyle(styles.body(column.align(), offset));
            }
        }
        if (!items.isEmpty()) {
            sheet.setAutoFilter(new CellRangeAddress(
                    HEADER_ROW, HEADER_ROW + items.size(), 0, columns.size() - 1));
        }
        return this;
    }

    /** Kẻ sẵn {@code count} dòng trống đúng định dạng từng cột để người dùng nhập. */
    public ExcelTableSheet<T> blankRows(int count) {
        for (int offset = 0; offset < count; offset++) {
            XSSFRow row = sheet.createRow(HEADER_ROW + 1 + offset);
            row.setHeightInPoints(20);
            for (int index = 0; index < columns.size(); index++) {
                row.createCell(index).setCellStyle(styles.body(columns.get(index).align(), offset));
            }
        }
        return this;
    }

    /** Các dòng lưu ý nền nhạt nằm dưới bảng, cách bảng một hàng trống. */
    public ExcelTableSheet<T> remarks(String title, List<String> lines) {
        int rowIndex = sheet.getLastRowNum() + 2;
        writeMerged(rowIndex++, title, styles.header(), 22);
        for (String line : lines) {
            writeMerged(rowIndex++, "•  " + line, styles.note(), 24);
        }
        return this;
    }

    /** Thiết lập in khổ ngang, vừa chiều rộng trang, lặp dòng tiêu đề. */
    public ExcelTableSheet<T> printLandscape() {
        PrintSetup print = sheet.getPrintSetup();
        print.setLandscape(true);
        print.setPaperSize(PrintSetup.A4_PAPERSIZE);
        print.setFitWidth((short) 1);
        print.setFitHeight((short) 0);
        sheet.setFitToPage(true);
        sheet.setRepeatingRows(new CellRangeAddress(HEADER_ROW, HEADER_ROW, -1, -1));
        sheet.setDisplayGridlines(false);
        sheet.getFooter().setCenter("Trang &P / &N");
        return this;
    }

    /** Ghi một dòng chữ gộp trên toàn bộ các cột. */
    private XSSFCell writeMerged(int rowIndex, String text, CellStyle style, float height) {
        XSSFRow row = sheet.createRow(rowIndex);
        row.setHeightInPoints(height);
        XSSFCell cell = row.createCell(0);
        cell.setCellValue(text);
        cell.setCellStyle(style);
        if (columns.size() > 1) {
            sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, columns.size() - 1));
        }
        return cell;
    }
}
