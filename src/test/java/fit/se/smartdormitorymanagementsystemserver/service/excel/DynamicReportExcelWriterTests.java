package fit.se.smartdormitorymanagementsystemserver.service.excel;

import static org.junit.jupiter.api.Assertions.*;
import fit.se.smartdormitorymanagementsystemserver.dto.export.ReportExportRequest;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

class DynamicReportExcelWriterTests {
    private final DynamicReportExcelWriter writer = new DynamicReportExcelWriter();
    @Test void preservesDynamicColumnOrderLiteralIdsNumericCellsAndReportFooter() throws Exception {
        var request = new ReportExportRequest("BÁO CÁO THU", "Đơn vị thử nghiệm", "BC-01", "10/2026", null,
            List.of(new ReportExportRequest.Column("amount", "Số tiền", 20, "number"),
                    new ReportExportRequest.Column("code", "Mã / ID", 20, "text")),
            List.of(Map.of("code", "00123", "amount", 120000), Map.of("code", "=1+1", "amount", 2)));
        try(var book=new XSSFWorkbook(new ByteArrayInputStream(writer.write(request,"Nguyễn Văn An")))) {
            var sheet=book.getSheetAt(0);
            assertEquals("Số tiền",sheet.getRow(5).getCell(0).getStringCellValue());
            assertEquals("Mã / ID",sheet.getRow(5).getCell(1).getStringCellValue());
            assertEquals(120000,sheet.getRow(6).getCell(0).getNumericCellValue());
            assertEquals("00123",sheet.getRow(6).getCell(1).getStringCellValue());
            assertEquals(CellType.STRING,sheet.getRow(7).getCell(1).getCellType());
            assertEquals("=1+1",sheet.getRow(7).getCell(1).getStringCellValue());
            assertEquals("Họ và tên người xuất: Nguyễn Văn An",sheet.getRow(11).getCell(0).getStringCellValue());
            assertEquals(6,sheet.getPaneInformation().getHorizontalSplitPosition());
        }
    }
    @Test void supportsOneColumnAndEmptyRowsWithoutInvalidMergedRanges() throws Exception {
        var request=new ReportExportRequest("BÁO CÁO",null,null,null,null,
            List.of(new ReportExportRequest.Column("id","Mã",null,"text")),List.of());
        try(var book=new XSSFWorkbook(new ByteArrayInputStream(writer.write(request,"Nhân viên")))) {
            assertEquals(0,book.getSheetAt(0).getNumMergedRegions());
            assertEquals("Mã",book.getSheetAt(0).getRow(5).getCell(0).getStringCellValue());
        }
    }
    @Test void streamsRowsBeyondTheMemoryWindowAndKeepsTheFooter() throws Exception {
        var rows=java.util.stream.IntStream.range(0,250).mapToObj(index -> Map.<String,Object>of("id",String.format("%05d",index))).toList();
        var request=new ReportExportRequest("Báo cáo",null,null,null,null,List.of(new ReportExportRequest.Column("id","Mã",null,"text")),rows);
        try(var book=new XSSFWorkbook(new ByteArrayInputStream(writer.write(request,"A")))) {
            assertEquals("00000",book.getSheetAt(0).getRow(6).getCell(0).getStringCellValue());
            assertEquals("00249",book.getSheetAt(0).getRow(255).getCell(0).getStringCellValue());
            assertEquals("THÔNG TIN XUẤT BÁO CÁO",book.getSheetAt(0).getRow(258).getCell(0).getStringCellValue());
        }
    }
    @Test void rollsOverIntoSheetsWithoutLosingRowsOrReportHeaders() throws Exception {
        var rows=java.util.stream.IntStream.range(0,5).mapToObj(index -> Map.<String,Object>of("id","row-"+index)).toList();
        var request=new ReportExportRequest("Báo cáo",null,null,null,null,List.of(new ReportExportRequest.Column("id","Mã",null,"text")),rows);
        try(var book=new XSSFWorkbook(new ByteArrayInputStream(new DynamicReportExcelWriter(2).write(request,"A")))) {
            assertEquals(3,book.getNumberOfSheets());
            assertEquals("row-0",book.getSheetAt(0).getRow(6).getCell(0).getStringCellValue());
            assertEquals("row-1",book.getSheetAt(0).getRow(7).getCell(0).getStringCellValue());
            assertEquals("row-2",book.getSheetAt(1).getRow(6).getCell(0).getStringCellValue());
            assertEquals("row-4",book.getSheetAt(2).getRow(6).getCell(0).getStringCellValue());
            for(int index=0;index<book.getNumberOfSheets();index++) {
                assertEquals("Báo cáo",book.getSheetAt(index).getRow(0).getCell(0).getStringCellValue());
                assertEquals("Mã",book.getSheetAt(index).getRow(5).getCell(0).getStringCellValue());
            }
        }
    }
    @Test void acceptsMoreThanFiftyThousandRowsAndSixtyFourColumnsInTheApiContract() {
        var columns=java.util.stream.IntStream.range(0,65).mapToObj(index -> new ReportExportRequest.Column("c"+index,"Cột "+index,null,"text")).toList();
        var request=new ReportExportRequest("Báo cáo",null,null,null,null,columns,java.util.Collections.nCopies(50001,Map.of("c0","A")));
        try(var factory=jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            assertTrue(factory.getValidator().validate(request).isEmpty());
        }
    }
    @Test void rejectsDuplicateKeys() {
        var column=new ReportExportRequest.Column("id","Mã",null,"text");
        assertThrows(ApiException.class,()->writer.write(new ReportExportRequest("Báo cáo",null,null,null,null,List.of(column,column),List.of()),"A"));
    }
}
