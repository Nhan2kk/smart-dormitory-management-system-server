package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.attachment.AttachmentResponse;
import fit.se.smartdormitorymanagementsystemserver.service.AttachmentService;
import java.util.List;
import java.util.concurrent.Callable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** API tải tệp đính kèm (ảnh, tài liệu) lên kho lưu trữ. */
@RestController
@RequestMapping("/attachments")
@PreAuthorize("hasAnyRole('ADMIN', 'EMPLOYEE', 'STUDENT')")
public class AttachmentController {
    private final AttachmentService attachmentService;

    /** Tạo controller dùng service tệp đính kèm. */
    public AttachmentController(AttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    /** Tải một tệp lên, trả về thông tin tệp đã lưu. */
    @PostMapping
    public ResponseEntity<AttachmentResponse> upload(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(attachmentService.upload(file));
    }

    /** Tải nhiều tệp cùng lúc; xử lý bất đồng bộ để không giữ luồng request trong lúc upload. */
    @PostMapping("/batch")
    public Callable<ResponseEntity<List<AttachmentResponse>>> uploadBatch(
            @RequestParam("files") List<MultipartFile> files) {
        return () -> ResponseEntity.ok(attachmentService.uploadBatch(files));
    }
}
