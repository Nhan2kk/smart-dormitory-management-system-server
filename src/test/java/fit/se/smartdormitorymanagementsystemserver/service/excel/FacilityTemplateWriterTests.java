package fit.se.smartdormitorymanagementsystemserver.service.excel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos.RowError;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.service.importing.ImportKind;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class FacilityTemplateWriterTests {
    private final FacilityTemplateWriter writer = writer();

    @Test
    void everyTemplateHasStyledDataGuideAndCatalogSheets() throws IOException {
        for (ImportKind kind : ImportKind.values()) {
            FacilityTemplateSpec spec = FacilityTemplateSpec.of(kind);
            try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(writer.template(kind.path())))) {
                XSSFSheet data = workbook.getSheetAt(0);
                assertEquals(spec.sheetName(), data.getSheetName());
                assertTrue(data.getRow(0).getCell(0).getStringCellValue().startsWith(spec.title() + "\n"));
                assertEquals("BẮT BUỘC", data.getRow(ExcelTableSheet.HEADER_ROW - 1).getCell(0).getStringCellValue());
                assertTrue(data.getRow(ExcelTableSheet.HEADER_ROW).getCell(0).getCellComment() != null);
                for (int index = 0; index < spec.columns().size(); index++) {
                    assertEquals(
                            spec.columns().get(index).header(),
                            data.getRow(ExcelTableSheet.HEADER_ROW).getCell(index).getStringCellValue());
                }
                long pickers = spec.columns().stream().filter(column -> !column.choices().isEmpty()).count();
                assertEquals(pickers, data.getDataValidations().size());

                XSSFSheet guide = workbook.getSheet("Hướng dẫn");
                assertTrue(guide.getLastRowNum() >= ExcelTableSheet.HEADER_ROW + spec.columns().size());
                assertEquals("Danh mục", workbook.getSheetAt(2).getSheetName());
            }
        }
    }

    @Test
    void errorFileListsOneRowPerError() throws IOException {
        byte[] file = writer.errors(List.of(new RowError(7, "INVALID_DATE", "inUseDate", "Ngày không hợp lệ")));

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            XSSFSheet sheet = workbook.getSheet("Dòng lỗi");
            var row = sheet.getRow(ExcelTableSheet.HEADER_ROW + 1);
            assertEquals("7", row.getCell(0).getStringCellValue());
            assertEquals("Ngày không hợp lệ", row.getCell(3).getStringCellValue());
        }
    }

    private static FacilityTemplateWriter writer() {
        BuildingRepository buildings = mock(BuildingRepository.class);
        FloorRepository floors = mock(FloorRepository.class);
        RoomRepository rooms = mock(RoomRepository.class);
        when(buildings.findAll()).thenReturn(List.of());
        when(floors.findAll()).thenReturn(List.of());
        when(rooms.findAll()).thenReturn(List.of());
        return new FacilityTemplateWriter(buildings, floors, rooms);
    }
}
