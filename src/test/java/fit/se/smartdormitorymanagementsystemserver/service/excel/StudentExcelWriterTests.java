package fit.se.smartdormitorymanagementsystemserver.service.excel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentResponse;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class StudentExcelWriterTests {
    private final StudentExcelWriter writer = new StudentExcelWriter();

    @Test
    void exportListWritesTitleHeaderAndOneRowPerStudent() throws IOException {
        Student student = new Student();
        student.setId("s-1");
        student.setStudentCode("22000123");
        student.setFullName("Nguyễn Văn An");
        student.setGender("male");
        student.setBirthDate(LocalDate.of(2004, 9, 5));
        student.setCccd("079204001234");

        byte[] file = writer.exportList(List.of(StudentResponse.from(student)), "#1d4ed8");

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            XSSFSheet sheet = workbook.getSheetAt(0);
            assertEquals("DANH SÁCH SINH VIÊN KÝ TÚC XÁ", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("Mã sinh viên", sheet.getRow(ExcelTableSheet.HEADER_ROW).getCell(1).getStringCellValue());
            var row = sheet.getRow(ExcelTableSheet.HEADER_ROW + 1);
            assertEquals("1", row.getCell(0).getStringCellValue());
            assertEquals("22000123", row.getCell(1).getStringCellValue());
            assertEquals("Nam", row.getCell(3).getStringCellValue());
            assertEquals("05/09/2004", row.getCell(4).getStringCellValue());
            assertEquals("079204001234", row.getCell(5).getStringCellValue());
        }
    }

    @Test
    void importTemplateHasEveryImportColumnAndGuideSheet() throws IOException {
        byte[] file = writer.importTemplate(null);

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            XSSFSheet data = workbook.getSheet("Danh sách sinh viên");
            StudentImportColumn[] columns = StudentImportColumn.values();
            for (int index = 0; index < columns.length; index++) {
                assertEquals(
                        columns[index].header(),
                        data.getRow(ExcelTableSheet.HEADER_ROW).getCell(index).getStringCellValue());
            }
            assertEquals(1, data.getDataValidations().size());
            XSSFSheet guide = workbook.getSheet("Hướng dẫn");
            assertTrue(guide.getLastRowNum() >= ExcelTableSheet.HEADER_ROW + columns.length);
        }
    }
}
