package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos.ErrorExport;
import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos.Request;
import fit.se.smartdormitorymanagementsystemserver.dto.importing.ImportDtos.Result;
import fit.se.smartdormitorymanagementsystemserver.service.excel.FacilityTemplateWriter;
import fit.se.smartdormitorymanagementsystemserver.service.importing.FacilityImportService;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Nhập tài sản/phòng/nhân viên từ file và tải file mẫu, file dòng lỗi. */
@RestController
@RequestMapping("/management")
public class FacilityImportController {
    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final FacilityImportService importer;
    private final FacilityTemplateWriter writer;

    /** Tạo controller dùng bộ nhập Excel và bộ tạo file mẫu. */
    public FacilityImportController(FacilityImportService importer, FacilityTemplateWriter writer) {
        this.importer = importer;
        this.writer = writer;
    }

    /** Nhập tài sản từ file Excel; trả số dòng thành công và danh sách lỗi. */
    @PostMapping("/assets/import")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tai_san.quan_ly')")
    public Result assets(@Valid @RequestBody Request request) {
        return importer.run("assets", request);
    }

    /** Nhập phòng từ file Excel; trả số dòng thành công và danh sách lỗi. */
    @PostMapping("/rooms/import")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public Result rooms(@Valid @RequestBody Request request) {
        return importer.run("rooms", request);
    }

    /** Nhập nhân viên từ file Excel; trả số dòng thành công và danh sách lỗi. */
    @PostMapping("/employees/import")
    @PreAuthorize("hasRole('ADMIN')")
    public Result employees(@Valid @RequestBody Request request) {
        return importer.run("employees", request);
    }

    /** Tải file Excel mẫu để nhập tài sản. */
    @PostMapping("/assets/import-template")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tai_san.quan_ly')")
    public ResponseEntity<byte[]> assetTemplate() {
        return file(writer.template("assets"), "mau-tai-san.xlsx");
    }

    /** Tải file Excel mẫu để nhập phòng. */
    @PostMapping("/rooms/import-template")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<byte[]> roomTemplate() {
        return file(writer.template("rooms"), "mau-phong.xlsx");
    }

    /** Tải file Excel mẫu để nhập nhân viên. */
    @PostMapping("/employees/import-template")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> employeeTemplate() {
        return file(writer.template("employees"), "mau-nhan-vien.xlsx");
    }

    /** Xuất các dòng lỗi của lần nhập ra file Excel để sửa và nhập lại. */
    @PostMapping("/imports/errors/export")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('tai_san.quan_ly') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<byte[]> errors(@Valid @RequestBody ErrorExport request) {
        return file(writer.errors(request.errors()), "loi-nhap-du-lieu.xlsx");
    }

    /** Phản hồi tải file Excel với tên file cho trình duyệt. */
    private static ResponseEntity<byte[]> file(byte[] body, String filename) {
        String disposition = ContentDisposition.attachment().filename(filename).build().toString();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .contentType(XLSX)
                .body(body);
    }
}
