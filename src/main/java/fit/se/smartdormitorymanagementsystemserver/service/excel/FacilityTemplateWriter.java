package fit.se.smartdormitorymanagementsystemserver.service.excel;

import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos.RowError;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.service.excel.FacilityTemplateSpec.CatalogScope;
import fit.se.smartdormitorymanagementsystemserver.service.importing.ImportKind;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.apache.poi.ss.util.CellAddress;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFDataValidation;
import org.apache.poi.xssf.usermodel.XSSFDataValidationHelper;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * File Excel mẫu cho import tài sản/phòng/nhân viên (sheet nhập liệu, Hướng dẫn, Danh mục) và file
 * danh sách dòng lỗi, cùng bố cục và màu sắc với file mẫu sinh viên.
 */
@Component
public class FacilityTemplateWriter {
    /** Số dòng trống kẻ sẵn trong file mẫu. */
    private static final int TEMPLATE_ROWS = 200;
    /** Danh sách chọn áp dụng cho chừng này dòng (đủ cho giới hạn 1000 dòng mỗi lần nhập). */
    private static final int TEMPLATE_VALIDATION_ROWS = 1000;

    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String SYSTEM_NAME = "Hệ thống quản lý ký túc xá thông minh";
    private static final byte[] GUIDE_TAB = {(byte) 0xd9, (byte) 0x77, (byte) 0x06};
    private static final byte[] CATALOG_TAB = {(byte) 0x0f, (byte) 0x76, (byte) 0x6e};
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("HH:mm 'ngày' dd/MM/yyyy");

    private final BuildingRepository buildings;
    private final FloorRepository floors;
    private final RoomRepository rooms;

    /** Tạo bộ ghi file mẫu dùng danh mục tòa, tầng, phòng hiện có. */
    public FacilityTemplateWriter(BuildingRepository buildings, FloorRepository floors, RoomRepository rooms) {
        this.buildings = buildings;
        this.floors = floors;
        this.rooms = rooms;
    }

    /** File Excel mẫu nhập: sheet nhập liệu, hướng dẫn từng cột và danh mục tòa/tầng/phòng tra cứu. */
    @Transactional(readOnly = true)
    public byte[] template(String kindPath) {
        FacilityTemplateSpec spec = FacilityTemplateSpec.of(ImportKind.fromPath(kindPath));
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            ExcelStyleSet styles = new ExcelStyleSet(workbook, ExcelPalette.fromHex(ExcelPalette.DEFAULT_ACCENT));

            List<Boolean> required = spec.columns().stream().map(FacilityImportColumn::required).toList();

            XSSFSheet data = workbook.createSheet(spec.sheetName());
            new ExcelTableSheet<>(data, styles, dataColumns(spec))
                    .banner(spec.title(), SYSTEM_NAME + "  •  Nhập dữ liệu từ dòng 5, mỗi đối tượng một dòng")
                    .noteRow(spec.note())
                    .requirementRow(required)
                    .header()
                    .headerNotes(spec.columns().stream().map(FacilityTemplateWriter::headerNote).toList())
                    .blankRows(TEMPLATE_ROWS)
                    .printLandscape();
            addChoicePickers(data, spec.columns());
            data.setActiveCell(new CellAddress(ExcelTableSheet.HEADER_ROW + 1, 0));
            data.setTabColor(new XSSFColor(ExcelPalette.fromHex(ExcelPalette.DEFAULT_ACCENT).accent(), null));

            XSSFSheet guide = workbook.createSheet("Hướng dẫn");
            new ExcelTableSheet<>(guide, styles, guideColumns())
                    .banner("HƯỚNG DẪN ĐIỀN FILE MẪU", "Mỗi dòng mô tả một cột của sheet \"" + spec.sheetName() + "\"")
                    .header()
                    .rows(spec.columns())
                    .requirementColumn(1, required)
                    .remarks("Lưu ý khi nhập", spec.remarks())
                    .printLandscape();
            guide.setTabColor(new XSSFColor(GUIDE_TAB, null));

            if (!spec.catalog().isEmpty()) {
                XSSFSheet catalog = workbook.createSheet("Danh mục");
                new ExcelTableSheet<>(catalog, styles, catalogColumns())
                        .banner("DANH MỤC TRA CỨU", "Tên hoặc mã hiện có trong hệ thống, dùng để điền các cột vị trí")
                        .header()
                        .rows(catalog(spec.catalog()))
                        .printLandscape();
                catalog.setTabColor(new XSSFColor(CATALOG_TAB, null));
            }
            workbook.setActiveSheet(0);
            return write(workbook);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Không tạo được file mẫu");
        }
    }

    /** File Excel liệt kê các dòng lỗi của lần nhập. */
    public byte[] errors(List<RowError> errors) {
        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            ExcelStyleSet styles = new ExcelStyleSet(workbook, ExcelPalette.fromHex(ExcelPalette.DEFAULT_ACCENT));
            new ExcelTableSheet<>(workbook.createSheet("Dòng lỗi"), styles, errorColumns())
                    .banner(
                            "DANH SÁCH DÒNG LỖI KHI NHẬP",
                            "Xuất lúc " + ZonedDateTime.now(VIETNAM).format(DATE_TIME)
                                    + "  •  Tổng số: " + errors.size() + " lỗi  •  Sửa các dòng này trong file gốc rồi nhập lại")
                    .header()
                    .rows(errors)
                    .printLandscape();
            return write(workbook);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Không tạo được file lỗi");
        }
    }

    /** Các cột của sheet nhập liệu. */
    private static List<ExcelColumn<Void>> dataColumns(FacilityTemplateSpec spec) {
        return spec.columns().stream()
                .map(column -> new ExcelColumn<Void>(column.header(), column.width(), column.align(), row -> ""))
                .toList();
    }

    /** Các cột của sheet hướng dẫn. */
    private static List<ExcelColumn<FacilityImportColumn>> guideColumns() {
        return List.of(
                ExcelColumn.left("Cột", 30, FacilityImportColumn::header),
                ExcelColumn.center("Bắt buộc", 13, column -> column.required() ? "Có" : "Không"),
                ExcelColumn.left("Quy định", 56, FacilityImportColumn::rule),
                ExcelColumn.text("Ví dụ", 24, FacilityImportColumn::example));
    }

    /** Các cột của sheet danh mục. */
    private static List<ExcelColumn<CatalogEntry>> catalogColumns() {
        return List.of(
                ExcelColumn.center("Loại", 10, CatalogEntry::type),
                ExcelColumn.text("Mã/id", 38, CatalogEntry::id),
                ExcelColumn.left("Tên/ký hiệu", 24, CatalogEntry::name),
                ExcelColumn.center("Tòa", 14, CatalogEntry::building),
                ExcelColumn.center("Tầng", 14, CatalogEntry::floor));
    }

    /** Các cột của file lỗi. */
    private static List<ExcelColumn<RowError>> errorColumns() {
        return List.of(
                ExcelColumn.center("Dòng", 10, error -> String.valueOf(error.rowNumber())),
                ExcelColumn.left("Mã lỗi", 24, error -> Objects.toString(error.code(), "")),
                ExcelColumn.left("Cột", 18, error -> Objects.toString(error.field(), "")),
                ExcelColumn.left("Lý do", 64, error -> Objects.toString(error.reason(), "")));
    }

    /** Mã/id hiện có để người dùng tra khi điền file, chỉ gồm loại mục mà danh sách này dùng tới. */
    private List<CatalogEntry> catalog(List<CatalogScope> scopes) {
        List<CatalogEntry> entries = new ArrayList<>();
        if (scopes.contains(CatalogScope.BUILDING)) {
            buildings.findAll().forEach(building ->
                    entries.add(new CatalogEntry("Tòa", building.getId(), building.getName(), "", "")));
        }
        if (scopes.contains(CatalogScope.FLOOR)) {
            floors.findAll().forEach(floor -> entries.add(new CatalogEntry(
                    "Tầng",
                    floor.getId(),
                    floor.getName() + " / " + Objects.toString(floor.getSymbol(), ""),
                    floor.getBuilding().getName(),
                    "")));
        }
        if (scopes.contains(CatalogScope.ROOM)) {
            rooms.findAll().forEach(room -> entries.add(new CatalogEntry(
                    "Phòng",
                    room.getId(),
                    room.getCode(),
                    room.getBuilding().getName(),
                    room.getFloor().getName())));
        }
        return entries;
    }

    /** Thêm danh sách chọn cho các cột chỉ nhận giá trị cố định. */
    private static void addChoicePickers(XSSFSheet sheet, List<FacilityImportColumn> columns) {
        XSSFDataValidationHelper helper = new XSSFDataValidationHelper(sheet);
        for (int index = 0; index < columns.size(); index++) {
            FacilityImportColumn column = columns.get(index);
            if (column.choices().isEmpty()) continue;
            XSSFDataValidation validation = (XSSFDataValidation) helper.createValidation(
                    helper.createExplicitListConstraint(column.choices().toArray(String[]::new)),
                    new CellRangeAddressList(
                            ExcelTableSheet.HEADER_ROW + 1,
                            ExcelTableSheet.HEADER_ROW + TEMPLATE_VALIDATION_ROWS,
                            index,
                            index));
            validation.setShowPromptBox(true);
            validation.createPromptBox(column.header().replace(" *", ""), column.rule());
            validation.setShowErrorBox(true);
            validation.createErrorBox(
                    column.header().replace(" *", "") + " không hợp lệ",
                    "Chọn một trong: " + String.join(", ", column.choices()) + ".");
            sheet.addValidationData(validation);
        }
    }

    /** Ghi chú hiển thị ở tiêu đề cột: quy tắc và ví dụ. */
    private static String headerNote(FacilityImportColumn column) {
        String example = column.example().isBlank() ? "" : "\nVí dụ: " + column.example();
        return (column.required() ? "Bắt buộc. " : "Tùy chọn. ") + column.rule() + example;
    }

    /** Ghi workbook ra mảng byte. */
    private static byte[] write(XSSFWorkbook workbook) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        workbook.write(output);
        return output.toByteArray();
    }

    /** Một dòng của sheet "Danh mục". */
    private record CatalogEntry(String type, String id, String name, String building, String floor) {}
}
