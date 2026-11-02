package fit.se.smartdormitorymanagementsystemserver.service.excel;

import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.util.CellAddress;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFDataValidation;
import org.apache.poi.xssf.usermodel.XSSFDataValidationHelper;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Tạo file Excel danh sách sinh viên và file mẫu nhập theo bố cục, màu sắc của hệ thống. */
@Component
public class StudentExcelWriter {
    /** Số dòng trống kẻ sẵn trong file mẫu. */
    private static final int TEMPLATE_ROWS = 200;
    /** Danh sách chọn giới tính áp dụng cho chừng này dòng (đủ cho giới hạn 1000 dòng mỗi lần nhập). */
    private static final int TEMPLATE_VALIDATION_ROWS = 1000;

    private static final byte[] GUIDE_TAB = {(byte) 0xd9, (byte) 0x77, (byte) 0x06};
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM/yyyy");
    private static final Map<String, String> GENDERS = Map.of("male", "Nam", "female", "Nữ", "other", "Khác");
    private static final Map<String, String> RESIDENCY = Map.of(
            "checkout_pending", "Chờ trả phòng",
            "awaiting_check_in", "Chờ nhận phòng",
            "resident", "Đang lưu trú",
            "registering", "Đang đăng ký",
            "checked_out", "Đã trả phòng",
            "not_registered", "Chưa đăng ký KTX");

    /** Toàn bộ sinh viên khớp bộ lọc, một sheet "Danh sách sinh viên". */
    public byte[] exportList(List<StudentResponse> students, String accentColor) {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            ExcelStyleSet styles = new ExcelStyleSet(workbook, ExcelPalette.fromHex(accentColor));
            List<IndexedStudent> rows = new ArrayList<>(students.size());
            for (int index = 0; index < students.size(); index++) {
                rows.add(new IndexedStudent(index + 1, students.get(index)));
            }
            new ExcelTableSheet<>(workbook.createSheet("Danh sách sinh viên"), styles, listColumns())
                    .heading(
                            "DANH SÁCH SINH VIÊN KÝ TÚC XÁ",
                            "Xuất lúc " + ZonedDateTime.now(VIETNAM).format(DATE_TIME)
                                    + "  •  Tổng số: " + students.size() + " sinh viên")
                    .header()
                    .rows(rows)
                    .printLandscape();
            return write(workbook);
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Không tạo được file Excel");
        }
    }

    /** File mẫu: sheet nhập liệu kẻ sẵn và sheet hướng dẫn từng cột kèm ví dụ. */
    public byte[] importTemplate(String accentColor) {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            ExcelPalette palette = ExcelPalette.fromHex(accentColor);
            ExcelStyleSet styles = new ExcelStyleSet(workbook, palette);
            List<StudentImportColumn> columns = Arrays.asList(StudentImportColumn.values());
            List<Boolean> required = columns.stream().map(StudentImportColumn::required).toList();
            XSSFSheet data = workbook.createSheet("Danh sách sinh viên");
            new ExcelTableSheet<>(data, styles, templateColumns())
                    .banner(
                            "MẪU NHẬP DANH SÁCH SINH VIÊN",
                            "Hệ thống quản lý ký túc xá thông minh  •  Nhập dữ liệu từ dòng 5, mỗi sinh viên một dòng")
                    .noteRow("Cột có dấu * là bắt buộc. Nhập mỗi sinh viên một dòng, bắt đầu từ dòng 5; "
                            + "không đổi tên hay thứ tự cột. Tài khoản đăng nhập và mật khẩu ban đầu là mã sinh viên. "
                            + "Xem sheet \"Hướng dẫn\" để biết định dạng từng cột.")
                    .requirementRow(required)
                    .header()
                    .headerNotes(columns.stream().map(StudentExcelWriter::headerNote).toList())
                    .blankRows(TEMPLATE_ROWS)
                    .printLandscape();
            addGenderPicker(data);
            data.setActiveCell(new CellAddress(ExcelTableSheet.HEADER_ROW + 1, 0));
            data.setTabColor(new XSSFColor(palette.accent(), null));

            XSSFSheet guide = workbook.createSheet("Hướng dẫn");
            new ExcelTableSheet<>(guide, styles, guideColumns())
                    .banner("HƯỚNG DẪN ĐIỀN FILE MẪU", "Mỗi dòng mô tả một cột của sheet \"Danh sách sinh viên\"")
                    .header()
                    .rows(columns)
                    .requirementColumn(1, required)
                    .printLandscape();
            guide.setTabColor(new XSSFColor(GUIDE_TAB, null));
            workbook.setActiveSheet(0);
            return write(workbook);
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Không tạo được file mẫu");
        }
    }

    /** Các cột của file danh sách sinh viên. */
    private List<ExcelColumn<IndexedStudent>> listColumns() {
        return List.of(
                ExcelColumn.center("STT", 6, row -> String.valueOf(row.order())),
                ExcelColumn.text("Mã sinh viên", 15, row -> row.student().studentCode()),
                ExcelColumn.left("Họ và tên", 26, row -> row.student().fullName()),
                ExcelColumn.center("Giới tính", 10, row -> GENDERS.getOrDefault(row.student().gender(), "Khác")),
                ExcelColumn.center("Ngày sinh", 13, row -> date(row.student().dateOfBirth())),
                ExcelColumn.text("CCCD", 15, row -> row.student().cccd()),
                ExcelColumn.left("Email", 30, row -> row.student().email()),
                ExcelColumn.text("Số điện thoại", 14, row -> row.student().phone()),
                ExcelColumn.left("Khoa", 24, row -> row.student().faculty()),
                ExcelColumn.left("Ngành", 24, row -> row.student().major()),
                ExcelColumn.center("Lớp", 13, row -> row.student().className()),
                ExcelColumn.center("Khóa học", 12, row -> row.student().course()),
                ExcelColumn.center("Tòa", 9, row -> row.student().building()),
                ExcelColumn.center("Phòng", 9, row -> row.student().roomNumber()),
                ExcelColumn.center("Giường", 9, row -> row.student().bedNumber()),
                ExcelColumn.center("Trạng thái lưu trú", 17,
                        row -> RESIDENCY.getOrDefault(row.student().residencyStatus(), "")),
                ExcelColumn.center("Ngày vào ở", 13, row -> date(row.student().startDate())),
                ExcelColumn.center("Ngày hết hạn", 13, row -> date(row.student().endDate())));
    }

    /** Các cột của file mẫu nhập sinh viên. */
    private List<ExcelColumn<Void>> templateColumns() {
        return Arrays.stream(StudentImportColumn.values())
                .map(column -> column == StudentImportColumn.GENDER
                        ? ExcelColumn.<Void>center(column.header(), column.width(), row -> "")
                        : ExcelColumn.<Void>text(column.header(), column.width(), row -> ""))
                .toList();
    }

    /** Các cột của sheet hướng dẫn nhập sinh viên. */
    private List<ExcelColumn<StudentImportColumn>> guideColumns() {
        return List.of(
                ExcelColumn.left("Cột", 26, StudentImportColumn::header),
                ExcelColumn.center("Bắt buộc", 13, column -> column.required() ? "Có" : "Không"),
                ExcelColumn.left("Quy định", 52, StudentImportColumn::rule),
                ExcelColumn.text("Ví dụ", 32, StudentImportColumn::example));
    }

    /** Danh sách chọn giới tính cho cột giới tính. */
    private void addGenderPicker(XSSFSheet sheet) {
        int column = StudentImportColumn.GENDER.ordinal();
        XSSFDataValidationHelper helper = new XSSFDataValidationHelper(sheet);
        XSSFDataValidation validation = (XSSFDataValidation) helper.createValidation(
                helper.createExplicitListConstraint(new String[] {"Nam", "Nữ", "Khác"}),
                new CellRangeAddressList(
                        ExcelTableSheet.HEADER_ROW + 1,
                        ExcelTableSheet.HEADER_ROW + TEMPLATE_VALIDATION_ROWS,
                        column,
                        column));
        validation.setShowPromptBox(true);
        validation.createPromptBox("Giới tính", "Chọn Nam, Nữ hoặc Khác từ danh sách.");
        validation.setShowErrorBox(true);
        validation.createErrorBox("Giới tính không hợp lệ", "Chọn Nam, Nữ hoặc Khác.");
        sheet.addValidationData(validation);
    }

    /** Ghi chú hiển thị ở tiêu đề cột: quy tắc và ví dụ. */
    private static String headerNote(StudentImportColumn column) {
        String example = column.example().isBlank() ? "" : "\nVí dụ: " + column.example();
        return (column.required() ? "Bắt buộc. " : "Tùy chọn. ") + column.rule() + example;
    }

    /** Ngày dạng dd/MM/yyyy; null thì rỗng. */
    private static String date(LocalDate value) {
        return value == null ? "" : value.format(DATE);
    }

    /** Ghi workbook ra mảng byte. */
    private static byte[] write(XSSFWorkbook workbook) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        workbook.write(output);
        return output.toByteArray();
    }

    /** Sinh viên kèm số thứ tự trong file. */
    private record IndexedStudent(int order, StudentResponse student) {}
}
