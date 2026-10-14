package fit.se.smartdormitorymanagementsystemserver.service.excel;

import fit.se.smartdormitorymanagementsystemserver.dto.export.ReportExportRequest;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.*;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class DynamicReportExcelWriter {
    private final int rowsPerSheet;
    public DynamicReportExcelWriter() { this(1_000_000); }
    // A smaller window allows testing rollover without creating a million-row fixture.
    DynamicReportExcelWriter(int rowsPerSheet) {
        if (rowsPerSheet < 1 || rowsPerSheet > 1_048_559) throw new IllegalArgumentException("Invalid sheet capacity");
        this.rowsPerSheet = rowsPerSheet;
    }
    public byte[] write(ReportExportRequest request, String exporter) {
        int count = request.columns().size();
        var keys = new HashSet<String>();
        for (var column : request.columns()) {
            if (!keys.add(column.key())) throw new ApiException(HttpStatus.BAD_REQUEST, "Mã cột không được trùng");
        }
        var book = new SXSSFWorkbook(100);
        book.setCompressTempFiles(true);
        try (book; var out = new ByteArrayOutputStream()) {
            var styles = new ExcelStyleSet(book.getXSSFWorkbook(), ExcelPalette.fromHex(request.accentColor()));
            var banner = book.createCellStyle();
            banner.cloneStyleFrom(styles.header());
            var font = book.createFont(); font.setFontName("Arial"); font.setFontHeightInPoints((short)16);
            font.setBold(true); font.setColor(IndexedColors.WHITE.getIndex()); banner.setFont(font);
            var numeric = book.createCellStyle(); numeric.cloneStyleFrom(styles.body(ExcelColumn.Align.LEFT, 0));
            numeric.setDataFormat(book.createDataFormat().getFormat("#,##0.##"));
            int totalRows = request.rows().size();
            int sheetCount = Math.max(1, (int) ((totalRows + (long) rowsPerSheet - 1) / rowsPerSheet));
            for (int part = 0; part < sheetCount; part++) {
                int offset = part * rowsPerSheet;
                int rowsInSheet = Math.min(rowsPerSheet, totalRows - offset);
                var sheet = book.createSheet(sheetCount == 1 ? "Báo cáo" : "Báo cáo " + (part + 1));
                merged(sheet, 0, 0, count - 1, request.title(), banner, 36);
                merged(sheet, 1, 0, count - 1, fallback(request.unit(), "BAN QUẢN LÝ KÝ TÚC XÁ"), styles.header(), 24);
                merged(sheet, 3, 0, count - 1, "Mã báo cáo: " + fallback(request.reportCode(), "—")
                        + "     Kỳ báo cáo: " + fallback(request.period(), "—"), styles.subtitle(), 24);
                var header = sheet.createRow(5); header.setHeightInPoints(30);
                for (int c=0; c<count; c++) {
                    var column=request.columns().get(c);
                    var cell=header.createCell(c); cell.setCellValue(column.label()); cell.setCellStyle(styles.header());
                    sheet.setColumnWidth(c, (column.width()==null ? 24 : column.width()) * 256);
                }
                for (int r=0; r<rowsInSheet; r++) {
                    var row=sheet.createRow(r+6); row.setHeightInPoints(30);
                    var data=request.rows().get(offset + r);
                    if (data == null) throw new ApiException(HttpStatus.BAD_REQUEST, "Dòng dữ liệu không hợp lệ");
                    for (int c=0; c<count; c++) {
                        var column=request.columns().get(c); var value=data.get(column.key()); var cell=row.createCell(c);
                        cell.setCellStyle(styles.body(ExcelColumn.Align.LEFT, r));
                        if ("number".equals(column.type()) && value instanceof Number number && Double.isFinite(number.doubleValue())) {
                            cell.setCellValue(number.doubleValue()); cell.setCellStyle(numeric);
                        } else {
                            String text=value==null ? "" : String.valueOf(value);
                            if (text.length()>32767) throw new ApiException(HttpStatus.BAD_REQUEST, "Nội dung ô vượt quá giới hạn Excel");
                            cell.setCellValue(text); // setCellValue prevents formula injection, preserves ID leading zeros.
                        }
                    }
                }
                int footer=rowsInSheet+8;
                merged(sheet, footer, 0, count-1, "THÔNG TIN XUẤT BÁO CÁO", styles.title(), 28);
                merged(sheet, footer+1, 0, count-1, "Họ và tên người xuất: " + exporter, styles.subtitle(), 24);
                merged(sheet, footer+2, 0, count-1, "Ngày xuất: " + ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))
                        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")), styles.subtitle(), 24);
                int signatureStart = count <= 2 ? 0 : count / 2;
                merged(sheet, footer+4, signatureStart, count-1, "NGƯỜI XUẤT BÁO CÁO", styles.title(), 28);
                merged(sheet, footer+5, signatureStart, count-1, "(Ký và ghi rõ họ tên)", styles.subtitle(), 24);
                merged(sheet, footer+8, signatureStart, count-1, exporter, styles.subtitle(), 24);
                sheet.createFreezePane(0,6);
                sheet.setAutoFilter(new CellRangeAddress(5,5+rowsInSheet,0,count-1));
                sheet.setRepeatingRows(new CellRangeAddress(5,5,-1,-1));
                sheet.getPrintSetup().setLandscape(count>5);
                sheet.getPrintSetup().setPaperSize(PrintSetup.A4_PAPERSIZE);
                sheet.getPrintSetup().setFitWidth((short)1); sheet.getPrintSetup().setFitHeight((short)0);
                sheet.setFitToPage(true); sheet.setHorizontallyCenter(true);
                book.setPrintArea(part,0,count-1,0,footer+8);
            }
            book.write(out); return out.toByteArray();
        } catch (IOException e) { throw new IllegalStateException("Không thể tạo báo cáo Excel",e); }
        finally { book.dispose(); }
    }
    private static String fallback(String value,String other) { return value==null || value.isBlank() ? other : value; }
    private static void merged(Sheet sheet,int rowIndex,int start,int end,String text,CellStyle style,int height) {
        var row=sheet.createRow(rowIndex); row.setHeightInPoints(height);
        for(int i=start;i<=end;i++) { var cell=row.createCell(i); cell.setCellStyle(style); if(i==start)cell.setCellValue(text); }
        if(end>start) sheet.addMergedRegion(new CellRangeAddress(rowIndex,rowIndex,start,end));
    }
}
