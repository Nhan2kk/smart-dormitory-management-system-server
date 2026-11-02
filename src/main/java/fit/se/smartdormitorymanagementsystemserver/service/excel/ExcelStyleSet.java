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
    private static final byte[] DANGER_TEXT = {(byte) 0xb4, (byte) 0x23, (byte) 0x18};
    private static final byte[] DANGER_FILL = {(byte) 0xfe, (byte) 0xe4, (byte) 0xe2};
    private static final byte[] SUCCESS_TEXT = {(byte) 0x06, (byte) 0x76, (byte) 0x47};

    private final XSSFWorkbook workbook;
    private final ExcelPalette palette;

    private final XSSFCellStyle title;
    private final XSSFCellStyle subtitle;
    private final XSSFCellStyle header;
    private final XSSFCellStyle note;
    private final XSSFCellStyle banner;
    private final XSSFCellStyle bannerCaption;
    private final XSSFCellStyle requiredChip;
    private final XSSFCellStyle optionalChip;
    private final XSSFCellStyle[] requiredValue = new XSSFCellStyle[2];
    private final XSSFCellStyle[] optionalValue = new XSSFCellStyle[2];
    private final XSSFCellStyle[] body = new XSSFCellStyle[2];
    private final XSSFCellStyle[] bodyCenter = new XSSFCellStyle[2];
    private final XSSFCellStyle[] bodyText = new XSSFCellStyle[2];

    /** Tạo sẵn các kiểu ô dùng chung của workbook theo bảng màu. */
    public ExcelStyleSet(XSSFWorkbook workbook, ExcelPalette palette) {
        this.workbook = workbook;
        this.palette = palette;
        this.title = textStyle(font(16, true, palette.accent()), HorizontalAlignment.LEFT);
        this.subtitle = textStyle(font(10, false, MUTED), HorizontalAlignment.LEFT);
        this.header = headerStyle();
        this.note = noteStyle();
        this.banner = bannerStyle(font(16, true, WHITE));
        this.bannerCaption = bannerStyle(font(9, false, palette.border()));
        this.requiredChip = chipStyle(font(8, true, DANGER_TEXT), DANGER_FILL);
        this.optionalChip = chipStyle(font(8, false, MUTED), palette.stripe());
        for (int stripe = 0; stripe < 2; stripe++) {
            body[stripe] = bodyStyle(stripe == 1, HorizontalAlignment.LEFT, false);
            bodyCenter[stripe] = bodyStyle(stripe == 1, HorizontalAlignment.CENTER, false);
            bodyText[stripe] = bodyStyle(stripe == 1, HorizontalAlignment.LEFT, true);
            requiredValue[stripe] = bodyStyle(stripe == 1, HorizontalAlignment.CENTER, false);
            requiredValue[stripe].setFont(font(10, true, DANGER_TEXT));
            optionalValue[stripe] = bodyStyle(stripe == 1, HorizontalAlignment.CENTER, false);
            optionalValue[stripe].setFont(font(10, false, SUCCESS_TEXT));
        }
    }

    /** Kiểu dòng tiêu đề. */
    public XSSFCellStyle title() {
        return title;
    }

    /** Kiểu dòng phụ đề. */
    public XSSFCellStyle subtitle() {
        return subtitle;
    }

    /** Kiểu ô tiêu đề cột. */
    public XSSFCellStyle header() {
        return header;
    }

    /** Kiểu ô ghi chú. */
    public XSSFCellStyle note() {
        return note;
    }

    /** Dải tiêu đề nền màu chủ đạo, chữ trắng (file mẫu). */
    public XSSFCellStyle banner() {
        return banner;
    }

    /** Dòng chữ nhỏ trên dải tiêu đề, ví dụ tên hệ thống. */
    public XSSFCellStyle bannerCaption() {
        return bannerCaption;
    }

    /** Nhãn "Bắt buộc"/"Tùy chọn" nằm ngay trên tiêu đề cột. */
    public XSSFCellStyle chip(boolean required) {
        return required ? requiredChip : optionalChip;
    }

    /** Ô "Có"/"Không" của cột bắt buộc trong sheet hướng dẫn. */
    public XSSFCellStyle requirement(boolean required, int rowIndex) {
        return required ? requiredValue[rowIndex % 2] : optionalValue[rowIndex % 2];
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

    /** Ô tiêu đề cột: chữ trắng đậm trên nền màu nhấn. */
    private XSSFCellStyle headerStyle() {
        XSSFCellStyle style = textStyle(font(10, true, WHITE), HorizontalAlignment.CENTER);
        style.setFillForegroundColor(color(palette.accent()));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setWrapText(true);
        applyBorder(style, palette.accent());
        return style;
    }

    /** Ô tiêu đề lớn căn trái. */
    private XSSFCellStyle bannerStyle(XSSFFont font) {
        XSSFCellStyle style = textStyle(font, HorizontalAlignment.LEFT);
        style.setFillForegroundColor(color(palette.accent()));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setIndention((short) 1);
        style.setWrapText(true);
        return style;
    }

    /** Ô nhãn có nền màu, căn giữa. */
    private XSSFCellStyle chipStyle(XSSFFont font, byte[] fill) {
        XSSFCellStyle style = textStyle(font, HorizontalAlignment.CENTER);
        style.setFillForegroundColor(color(fill));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        applyBorder(style, palette.border());
        return style;
    }

    /** Ô ghi chú chữ thường, xuống dòng. */
    private XSSFCellStyle noteStyle() {
        XSSFCellStyle style = textStyle(font(10, false, TEXT), HorizontalAlignment.LEFT);
        style.setFillForegroundColor(color(palette.note()));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setWrapText(true);
        style.setIndention((short) 1);
        return style;
    }

    /** Ô dữ liệu theo căn lề, có/không tô dòng xen kẽ, có/không định dạng văn bản. */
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

    /** Kiểu ô cơ bản: font, căn lề, căn giữa dọc, xuống dòng. */
    private XSSFCellStyle textStyle(XSSFFont font, HorizontalAlignment alignment) {
        XSSFCellStyle style = workbook.createCellStyle();
        style.setFont(font);
        style.setAlignment(alignment);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        return style;
    }

    /** Viền mảnh bốn cạnh với màu cho trước. */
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

    /** Font Arial với cỡ, độ đậm và màu cho trước. */
    private XSSFFont font(int size, boolean bold, byte[] rgb) {
        XSSFFont font = workbook.createFont();
        font.setFontName(FONT);
        font.setFontHeightInPoints((short) size);
        font.setBold(bold);
        font.setColor(color(rgb));
        return font;
    }

    /** Màu XSSF từ RGB. */
    private XSSFColor color(byte[] rgb) {
        return new XSSFColor(rgb, workbook.getStylesSource().getIndexedColors());
    }
}
