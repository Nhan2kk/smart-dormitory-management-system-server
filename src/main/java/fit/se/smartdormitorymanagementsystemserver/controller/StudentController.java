package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentCreateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentExportRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentImportRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentImportResult;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentStatisticsResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.student.StudentTemplateRequest;
import fit.se.smartdormitorymanagementsystemserver.service.StudentEnrollmentService;
import fit.se.smartdormitorymanagementsystemserver.service.StudentService;
import fit.se.smartdormitorymanagementsystemserver.service.excel.StudentExcelWriter;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/students")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('sinh_vien.xem')")
public class StudentController {
    private static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final StudentService studentService;
    private final StudentEnrollmentService enrollmentService;
    private final StudentExcelWriter excelWriter;

    public StudentController(
            StudentService studentService,
            StudentEnrollmentService enrollmentService,
            StudentExcelWriter excelWriter) {
        this.studentService = studentService;
        this.enrollmentService = enrollmentService;
        this.excelWriter = excelWriter;
    }

    /** Thêm thủ công một sinh viên; tài khoản và mật khẩu ban đầu là mã sinh viên. */
    @PostMapping("/create")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('sinh_vien.cap_nhat')")
    public ResponseEntity<StudentResponse> createStudent(@RequestBody StudentCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(enrollmentService.create(request));
    }

    /** Nhập danh sách FE đã đọc từ file Excel; trả số dòng đã tạo và lý do từng dòng bị bỏ qua. */
    @PostMapping("/import")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('sinh_vien.cap_nhat')")
    public ResponseEntity<StudentImportResult> importStudents(@Valid @RequestBody StudentImportRequest request) {
        return ResponseEntity.ok(enrollmentService.importStudents(request));
    }

    /** File mẫu nhập danh sách sinh viên (.xlsx). */
    @PostMapping("/import-template")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('sinh_vien.cap_nhat')")
    public ResponseEntity<byte[]> downloadImportTemplate(@Valid @RequestBody StudentTemplateRequest request) {
        return excelFile("mau-nhap-danh-sach-sinh-vien.xlsx", excelWriter.importTemplate(request.accentColor()));
    }

    /** Xuất toàn bộ sinh viên khớp bộ lọc ra file Excel. */
    @PostMapping("/export")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('sinh_vien.xuat_du_lieu')")
    public ResponseEntity<byte[]> exportStudents(@Valid @RequestBody StudentExportRequest request) {
        String date = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        return excelFile(
                "danh-sach-sinh-vien-" + date + ".xlsx",
                excelWriter.exportList(studentService.findAllForExport(request), request.accentColor()));
    }

    private static ResponseEntity<byte[]> excelFile(String filename, byte[] content) {
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .body(content);
    }

    @GetMapping
    public ResponseEntity<PageResponse<StudentResponse>> getStudents(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String faculty,
            @RequestParam(required = false) String course,
            @RequestParam(required = false) String roomNumber,
            @RequestParam(required = false) String residencyStatus) {
        return ResponseEntity.ok(studentService.getStudents(
                page, size, keyword, status, faculty, course, roomNumber, residencyStatus));
    }

    @GetMapping("/statistics")
    public ResponseEntity<StudentStatisticsResponse> getStatistics() {
        return ResponseEntity.ok(studentService.getStudentStatistics());
    }

    @GetMapping("/{id}")
    public ResponseEntity<StudentResponse> getStudentById(@PathVariable String id) {
        return ResponseEntity.ok(studentService.getStudentById(id));
    }

    @PostMapping({"/searchRequest", "/search"})
    public ResponseEntity<PageResponse<StudentResponse>> searchStudents(
            @Valid @RequestBody StudentSearchRequest request) {
        return ResponseEntity.ok(studentService.getStudents(
                request.page(),
                request.size(),
                request.keyword(),
                request.status(),
                request.faculty(),
                request.course(),
                request.roomNumber(),
                request.residencyStatus(),
                request.sortBy(),
                request.sortDirection()));
    }
}
