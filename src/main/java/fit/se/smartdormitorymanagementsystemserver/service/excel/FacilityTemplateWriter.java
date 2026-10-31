package fit.se.smartdormitorymanagementsystemserver.service.excel;

import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos.RowError;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTypeRepository;
import fit.se.smartdormitorymanagementsystemserver.service.importing.ImportKind;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Objects;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** File Excel mẫu cho import (sheet Dữ liệu / Hướng dẫn / Danh mục) và file danh sách dòng lỗi. */
@Component
public class FacilityTemplateWriter {
    private static final int FIRST_COLUMN_WIDTH = 5500;
    private static final int COLUMN_WIDTH = 8500;
    private static final List<String> GUIDE = List.of(
            "Hướng dẫn nhập dữ liệu",
            "Cột có * là bắt buộc. Tối đa 1000 dòng. Ngày: dd/MM/yyyy hoặc yyyy-MM-dd.",
            "Dùng mã/id trong Danh mục. Tầng có thể nhập tên hoặc ký hiệu và phải thuộc tòa.",
            "CREATE_ONLY: mã trùng báo lỗi. UPSERT: cập nhật hồ sơ đã có. Kiểm tra trước khi nhập.",
            "UPSERT thay thế các trường của hồ sơ: ô trống xóa dữ liệu tùy chọn/tòa phụ trách. Riêng trạng thái, "
                    + "tình trạng và vai trò trống được giữ nguyên. Mật khẩu chỉ dùng khi tạo mới; đặt lại mật khẩu "
                    + "ở trang nhân viên.",
            "Tình trạng tài sản: Tốt/GOOD, Hư hỏng/DAMAGED, Đang bảo trì/MAINTENANCE.",
            "Trạng thái tài sản: Đang dùng/ACTIVE, Ngừng dùng/INACTIVE. Phòng: ACTIVE/EMPTY/MAINTENANCE.",
            "Vai trò nhân viên: EMPLOYEE/ADMIN. Tòa phụ trách: phân cách bằng dấu ;. Không đổi username.",
            "Mật khẩu trống: hệ thống sinh và chỉ hiển thị một lần sau khi nhập; hãy lưu trước khi đóng kết quả.");

    private final BuildingRepository buildings;
    private final FloorRepository floors;
    private final RoomRepository rooms;
    private final RoomTypeRepository roomTypes;

    public FacilityTemplateWriter(
            BuildingRepository buildings, FloorRepository floors, RoomRepository rooms, RoomTypeRepository roomTypes) {
        this.buildings = buildings;
        this.floors = floors;
        this.rooms = rooms;
        this.roomTypes = roomTypes;
    }

    @Transactional(readOnly = true)
    public byte[] template(String kindPath) {
        ImportKind kind = ImportKind.fromPath(kindPath);
        try (XSSFWorkbook book = new XSSFWorkbook()) {
            Sheet data = book.createSheet("Dữ liệu");
            appendRow(data, kind.templateHeaders());
            data.createFreezePane(0, 1);

            Sheet guide = book.createSheet("Hướng dẫn");
            GUIDE.forEach(line -> appendRow(guide, List.of(line)));

            writeCatalog(book.createSheet("Danh mục"));
            styleHeaders(book);
            return toBytes(book);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Không tạo được file mẫu");
        }
    }

    public byte[] errors(List<RowError> errors) {
        try (XSSFWorkbook book = new XSSFWorkbook()) {
            Sheet sheet = book.createSheet("Dòng lỗi");
            appendRow(sheet, List.of("Dòng", "Mã lỗi", "Cột", "Lý do"));
            for (RowError error : errors) {
                appendRow(sheet, List.of(
                        String.valueOf(error.rowNumber()),
                        Objects.toString(error.code(), ""),
                        Objects.toString(error.field(), ""),
                        Objects.toString(error.reason(), "")));
            }
            styleHeaders(book);
            return toBytes(book);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Không tạo được file lỗi");
        }
    }

    /** Mã/id hiện có để người dùng tra khi điền file. */
    private void writeCatalog(Sheet catalog) {
        appendRow(catalog, List.of("Loại", "Mã/id", "Tên/ký hiệu", "Tòa", "Tầng", "Giá/tháng"));
        buildings.findAll().forEach(building ->
                appendRow(catalog, List.of("Tòa", building.getId(), building.getName())));
        floors.findAll().forEach(floor -> appendRow(catalog, List.of(
                "Tầng",
                floor.getId(),
                floor.getName() + " / " + Objects.toString(floor.getSymbol(), ""),
                floor.getBuilding().getName())));
        rooms.findAll().forEach(room -> appendRow(catalog, List.of(
                "Phòng", room.getId(), room.getCode(), room.getBuilding().getName(), room.getFloor().getName())));
        roomTypes.findAll().forEach(type -> appendRow(catalog, List.of(
                "Loại phòng", type.getCode(), type.getName(), "", "", type.getMonthlyPrice().toPlainString())));
    }

    private static void appendRow(Sheet sheet, List<String> values) {
        Row row = sheet.createRow(sheet.getPhysicalNumberOfRows());
        for (int i = 0; i < values.size(); i++) {
            row.createCell(i).setCellValue(values.get(i));
        }
    }

    private static void styleHeaders(XSSFWorkbook book) {
        Font font = book.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        CellStyle style = book.createCellStyle();
        style.setFont(font);
        style.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        for (Sheet sheet : book) {
            Row header = sheet.getRow(0);
            if (header == null) continue;
            for (Cell cell : header) {
                cell.setCellStyle(style);
            }
            for (int i = 0; i < header.getLastCellNum(); i++) {
                sheet.setColumnWidth(i, i == 0 ? FIRST_COLUMN_WIDTH : COLUMN_WIDTH);
            }
        }
    }

    private static byte[] toBytes(XSSFWorkbook book) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        book.write(out);
        return out.toByteArray();
    }
}
