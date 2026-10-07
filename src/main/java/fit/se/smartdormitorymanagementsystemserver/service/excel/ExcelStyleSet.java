package fit.se.smartdormitorymanagementsystemserver.service.excel;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Các kiểu ô dùng chung cho một workbook (POI giới hạn số style nên tạo một lần rồi dùng lại). */
public final class ExcelStyleSet {
    private static final String FONT = "Arial";
    private static final byte[] TEXT = {(byte) 0x1f, (byte) 0x29, (byte) 0x37};
    private static final byte[] MUTED = {(byte) 0x6b, (byte) 0x72, (byte) 0x80};
    private static final byte[] WHITE = {(byte) 0xff, (byte) 0xff, (byte) 0xff};

    private final XSSFWorkbook workbook;
    private final ExcelPalette palette;

    private final XSSFCellStyle title;
    private final XSSFCellStyle subtitle;
    private final XSSFCellStyle header;
    private final XSSFCellStyle note;
    private final XSSFCellStyle[] body = new XSSFCellStyle[2];
    private final XSSFCellStyle[] bodyCenter = new XSSFCellStyle[2];
    private final XSSFCellStyle[] bodyText = new XSSFCellStyle[2];

    public ExcelStyleSet(XSSFWorkbook workbook, ExcelPalette palette) {
        this.workbook = workbook;
        this.palette = palette;
        this.title = textStyle(font(16, true, palette.accent()), HorizontalAlignment.LEFT);
        this.subtitle = textStyle(font(10, false, MUTED), HorizontalAlignment.LEFT);
        this.header = headerStyle();
        this.note = noteStyle();
        for (int stripe = 0; stripe < 2; stripe++) {
            body[stripe] = bodyStyle(stripe == 1, HorizontalAlignment.LEFT, false);
            bodyCenter[stripe] = bodyStyle(stripe == 1, HorizontalAlignment.CENTER, false);
            bodyText[stripe] = bodyStyle(stripe == 1, HorizontalAlignment.LEFT, true);
        }
    }

    public XSSFCellStyle title() {
        return title;
    }

    public XSSFCellStyle subtitle() {
        return subtitle;
    }

    public XSSFCellStyle header() {
        return header;
    }

    public XSSFCellStyle note() {
        return note;
    }

    /** Ô dữ liệu; dòng có {@code rowIndex} lẻ được tô nền nhạt để dễ dò. */
    public XSSFCellStyle body(ExcelColumn.Align align, int rowIndex) {
        int stripe = rowIndex % 2;
        return switch (align) {
            case CENTER -> bodyCenter[stripe];
            case TEXT -> bodyText[stripe];
            case LEFT -> body[stripe];
        };
    }

    private XSSFCellStyle headerStyle() {
        XSSFCellStyle style = textStyle(font(10, true, WHITE), HorizontalAlignment.CENTER);
        style.setFillForegroundColor(color(palette.accent()));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setWrapText(true);
        applyBorder(style, palette.accent());
        return style;
    }

    private XSSFCellStyle noteStyle() {
        XSSFCellStyle style = textStyle(font(10, false, TEXT), HorizontalAlignment.LEFT);
        style.setFillForegroundColor(color(palette.note()));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setWrapText(true);
        return style;
    }

    private XSSFCellStyle bodyStyle(boolean striped, HorizontalAlignment alignment, boolean textFormat) {
        XSSFCellStyle style = textStyle(font(10, false, TEXT), alignment);
        if (striped) {
            style.setFillForegroundColor(color(palette.stripe()));
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        if (textFormat) {
            // Định dạng chữ giữ nguyên số 0 đầu (CCCD, số điện thoại) và ngày dạng dd/mm/yyyy.
            style.setDataFormat(workbook.createDataFormat().getFormat("@"));
        }
        applyBorder(style, palette.border());
        return style;
    }

    private XSSFCellStyle textStyle(XSSFFont font, HorizontalAlignment alignment) {
        XSSFCellStyle style = workbook.createCellStyle();
        style.setFont(font);
        style.setAlignment(alignment);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        return style;
    }

    private void applyBorder(XSSFCellStyle style, byte[] rgb) {
        XSSFColor borderColor = color(rgb);
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        style.setTopBorderColor(borderColor);
        style.setBottomBorderColor(borderColor);
        style.setLeftBorderColor(borderColor);
        style.setRightBorderColor(borderColor);
    }

    private XSSFFont font(int size, boolean bold, byte[] rgb) {
        XSSFFont font = workbook.createFont();
        font.setFontName(FONT);
        font.setFontHeightInPoints((short) size);
        font.setBold(bold);
        font.setColor(color(rgb));
        return font;
    }

    private XSSFColor color(byte[] rgb) {
        return new XSSFColor(rgb, workbook.getStylesSource().getIndexedColors());
    }
}
