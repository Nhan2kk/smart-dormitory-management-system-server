package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.attachment.AttachmentResponse;
import fit.se.smartdormitorymanagementsystemserver.service.AttachmentService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/attachments")
@PreAuthorize("hasAnyRole('ADMIN', 'EMPLOYEE', 'STUDENT')")
public class AttachmentController {
    private final AttachmentService attachmentService;

    public AttachmentController(AttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    @PostMapping
    public ResponseEntity<AttachmentResponse> upload(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(attachmentService.upload(file));
    }

    @PostMapping("/batch")
    public java.util.concurrent.Callable<ResponseEntity<java.util.List<AttachmentResponse>>> uploadBatch(
            @RequestParam("files") java.util.List<MultipartFile> files) {
        return () -> ResponseEntity.ok(attachmentService.uploadBatch(files));
    }
}
