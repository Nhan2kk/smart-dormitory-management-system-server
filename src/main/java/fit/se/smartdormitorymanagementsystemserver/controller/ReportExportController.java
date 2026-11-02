package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.export.ReportExportRequest;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.excel.DynamicReportExcelWriter;
import jakarta.validation.Valid;
import java.util.concurrent.Callable;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** API xuất dữ liệu đang hiển thị ra file Excel. */
@RestController
@RequestMapping("/management/exports")
@PreAuthorize("hasAnyRole('ADMIN', 'EMPLOYEE')")
public class ReportExportController {
    private final DynamicReportExcelWriter writer;
    private final CurrentUserService users;

    /** Tạo controller dùng bộ ghi Excel và service người dùng hiện tại. */
    public ReportExportController(DynamicReportExcelWriter writer, CurrentUserService users) {
        this.writer = writer;
        this.users = users;
    }

    /** Render only client-provided data; does not bypass any module's data-query permissions. */
    @PostMapping("/excel")
    public Callable<ResponseEntity<byte[]>> export(@Valid @RequestBody ReportExportRequest request) {
        String exporter = users.requireCurrentUser().getFullName();
        return () -> ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=report.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(writer.write(request, exporter));
    }
}
