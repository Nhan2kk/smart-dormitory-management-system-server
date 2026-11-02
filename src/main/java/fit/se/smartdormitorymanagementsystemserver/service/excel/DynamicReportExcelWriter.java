package fit.se.smartdormitorymanagementsystemserver.service.excel;

import fit.se.smartdormitorymanagementsystemserver.dto.export.ReportExportRequest;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Map;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Xuất bảng dữ liệu đang hiển thị (cột/dòng do client gửi) ra Excel có tiêu đề, khối ký tên và thiết lập in.
 * Ghi theo luồng (SXSSF) để xuất được nhiều dòng; quá sức chứa một sheet thì tách sang sheet tiếp theo.
 */
@Service
public class DynamicReportExcelWriter {
    private static final int HEADER_ROW = 5;
    private static final int FIRST_DATA_ROW = 6;
    private static final int MAX_CELL_LENGTH = 32767;
    private static final DateTimeFormatter EXPORTED_AT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final int rowsPerSheet;

    /** Mỗi sheet tối đa 1 triệu dòng dữ liệu. */
    public DynamicReportExcelWriter() {
        this(1_000_000);
    }

    /** Sức chứa sheet nhỏ hơn để kiểm thử việc tách sheet mà không cần dữ liệu một triệu dòng. */
    DynamicReportExcelWriter(int rowsPerSheet) {
        if (rowsPerSheet < 1 || rowsPerSheet > 1_048_559) throw new IllegalArgumentException("Invalid sheet capacity");
        this.rowsPerSheet = rowsPerSheet;
    }

    /**
     * Tạo file Excel từ yêu cầu xuất báo cáo.
     *
     * @param exporter họ tên người xuất, in ở phần chân báo cáo
     * @throws ApiException 400 khi trùng mã cột, có dòng null hoặc ô vượt giới hạn ký tự của Excel
     */
    public byte[] write(ReportExportRequest request, String exporter) {
        var keys = new HashSet<String>();
        for (var column : request.columns()) {
            if (!keys.add(column.key())) throw new ApiException(HttpStatus.BAD_REQUEST, "Mã cột không được trùng");
        }
        var book = new SXSSFWorkbook(100);
        book.setCompressTempFiles(true);
        try (book; var out = new ByteArrayOutputStream()) {
            var styles = new ExcelStyleSet(book.getXSSFWorkbook(), ExcelPalette.fromHex(request.accentColor()));
            CellStyle banner = bannerStyle(book, styles);
            CellStyle numeric = numericStyle(book, styles);
            int totalRows = request.rows().size();
            int sheetCount = Math.max(1, (int) ((totalRows + (long) rowsPerSheet - 1) / rowsPerSheet));
            for (int part = 0; part < sheetCount; part++) {
                int offset = part * rowsPerSheet;
                int rowsInSheet = Math.min(rowsPerSheet, totalRows - offset);
                var sheet = book.createSheet(sheetCount == 1 ? "Báo cáo" : "Báo cáo " + (part + 1));
                writeTitle(sheet, request, styles, banner);
                writeHeader(sheet, request, styles);
                writeRows(sheet, request, styles, numeric, offset, rowsInSheet);
                int footer = rowsInSheet + 8;
                writeFooter(sheet, request.columns().size(), footer, exporter, styles);
                setupPrint(book, part, sheet, request.columns().size(), rowsInSheet, footer);
            }
            book.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Không thể tạo báo cáo Excel", e);
        } finally {
            book.dispose();
        }
    }

    /** Kiểu dòng tiêu đề lớn: như ô tiêu đề cột nhưng chữ Arial 16, đậm, trắng. */
    private static CellStyle bannerStyle(SXSSFWorkbook book, ExcelStyleSet styles) {
        var banner = book.createCellStyle();
        banner.cloneStyleFrom(styles.header());
        var font = book.createFont();
        font.setFontName("Arial");
        font.setFontHeightInPoints((short) 16);
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        banner.setFont(font);
        return banner;
    }

    /** Kiểu ô số: như ô dữ liệu, định dạng {@code #,##0.##}. */
    private static CellStyle numericStyle(SXSSFWorkbook book, ExcelStyleSet styles) {
        var numeric = book.createCellStyle();
        numeric.cloneStyleFrom(styles.body(ExcelColumn.Align.LEFT, 0));
        numeric.setDataFormat(book.createDataFormat().getFormat("#,##0.##"));
        return numeric;
    }

    /** Tiêu đề báo cáo, đơn vị, mã báo cáo và kỳ báo cáo (dòng 0–3). */
    private static void writeTitle(Sheet sheet, ReportExportRequest request, ExcelStyleSet styles, CellStyle banner) {
        int lastColumn = request.columns().size() - 1;
        merged(sheet, 0, 0, lastColumn, request.title(), banner, 36);
        merged(sheet, 1, 0, lastColumn, fallback(request.unit(), "BAN QUẢN LÝ KÝ TÚC XÁ"), styles.header(), 24);
        merged(sheet, 3, 0, lastColumn, "Mã báo cáo: " + fallback(request.reportCode(), "—")
                + "     Kỳ báo cáo: " + fallback(request.period(), "—"), styles.subtitle(), 24);
    }

    /** Dòng tên cột và độ rộng cột (mặc định 24 ký tự). */
    private static void writeHeader(Sheet sheet, ReportExportRequest request, ExcelStyleSet styles) {
        var header = sheet.createRow(HEADER_ROW);
        header.setHeightInPoints(30);
        for (int c = 0; c < request.columns().size(); c++) {
            var column = request.columns().get(c);
            var cell = header.createCell(c);
            cell.setCellValue(column.label());
            cell.setCellStyle(styles.header());
            sheet.setColumnWidth(c, (column.width() == null ? 24 : column.width()) * 256);
        }
    }

    /**
     * Các dòng dữ liệu của sheet. Cột kiểu number ghi dạng số; còn lại ghi dạng văn bản (không tạo công thức,
     * giữ số 0 đầu của mã).
     */
    private static void writeRows(Sheet sheet, ReportExportRequest request, ExcelStyleSet styles, CellStyle numeric,
            int offset, int rowsInSheet) {
        for (int r = 0; r < rowsInSheet; r++) {
            var row = sheet.createRow(r + FIRST_DATA_ROW);
            row.setHeightInPoints(30);
            Map<String, Object> data = request.rows().get(offset + r);
            if (data == null) throw new ApiException(HttpStatus.BAD_REQUEST, "Dòng dữ liệu không hợp lệ");
            for (int c = 0; c < request.columns().size(); c++) {
                var column = request.columns().get(c);
                var value = data.get(column.key());
                var cell = row.createCell(c);
                cell.setCellStyle(styles.body(ExcelColumn.Align.LEFT, r));
                if ("number".equals(column.type()) && value instanceof Number number && Double.isFinite(number.doubleValue())) {
                    cell.setCellValue(number.doubleValue());
                    cell.setCellStyle(numeric);
                } else {
                    String text = value == null ? "" : String.valueOf(value);
                    if (text.length() > MAX_CELL_LENGTH) {
                        throw new ApiException(HttpStatus.BAD_REQUEST, "Nội dung ô vượt quá giới hạn Excel");
                    }
                    cell.setCellValue(text);
                }
            }
        }
    }

    /** Thông tin người xuất, ngày xuất và khối ký tên ở cuối sheet. */
    private static void writeFooter(Sheet sheet, int count, int footer, String exporter, ExcelStyleSet styles) {
        int lastColumn = count - 1;
        merged(sheet, footer, 0, lastColumn, "THÔNG TIN XUẤT BÁO CÁO", styles.title(), 28);
        merged(sheet, footer + 1, 0, lastColumn, "Họ và tên người xuất: " + exporter, styles.subtitle(), 24);
        merged(sheet, footer + 2, 0, lastColumn, "Ngày xuất: "
                + ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")).format(EXPORTED_AT), styles.subtitle(), 24);
        int signatureStart = count <= 2 ? 0 : count / 2;
        merged(sheet, footer + 4, signatureStart, lastColumn, "NGƯỜI XUẤT BÁO CÁO", styles.title(), 28);
        merged(sheet, footer + 5, signatureStart, lastColumn, "(Ký và ghi rõ họ tên)", styles.subtitle(), 24);
        merged(sheet, footer + 8, signatureStart, lastColumn, exporter, styles.subtitle(), 24);
    }

    /** Cố định dòng tiêu đề cột, bật lọc, lặp tiêu đề khi in, khổ A4 vừa một trang ngang (ngang khi nhiều hơn 5 cột). */
    private static void setupPrint(SXSSFWorkbook book, int part, Sheet sheet, int count, int rowsInSheet, int footer) {
        sheet.createFreezePane(0, FIRST_DATA_ROW);
        sheet.setAutoFilter(new CellRangeAddress(HEADER_ROW, HEADER_ROW + rowsInSheet, 0, count - 1));
        sheet.setRepeatingRows(new CellRangeAddress(HEADER_ROW, HEADER_ROW, -1, -1));
        sheet.getPrintSetup().setLandscape(count > 5);
        sheet.getPrintSetup().setPaperSize(PrintSetup.A4_PAPERSIZE);
        sheet.getPrintSetup().setFitWidth((short) 1);
        sheet.getPrintSetup().setFitHeight((short) 0);
        sheet.setFitToPage(true);
        sheet.setHorizontallyCenter(true);
        book.setPrintArea(part, 0, count - 1, 0, footer + 8);
    }

    /** Giá trị nếu có nội dung, không thì giá trị thay thế. */
    private static String fallback(String value, String other) {
        return value == null || value.isBlank() ? other : value;
    }

    /** Ghi một dòng chữ trải trên các cột [start, end] (gộp ô khi nhiều hơn một cột) với chiều cao cho trước. */
    private static void merged(Sheet sheet, int rowIndex, int start, int end, String text, CellStyle style, int height) {
        var row = sheet.createRow(rowIndex);
        row.setHeightInPoints(height);
        for (int i = start; i <= end; i++) {
            var cell = row.createCell(i);
            cell.setCellStyle(style);
            if (i == start) cell.setCellValue(text);
        }
        if (end > start) sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, start, end));
    }
}
