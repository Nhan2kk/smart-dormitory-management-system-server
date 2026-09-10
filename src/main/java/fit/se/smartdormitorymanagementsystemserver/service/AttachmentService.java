package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.attachment.AttachmentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.AttachmentKind;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Attachment;
import fit.se.smartdormitorymanagementsystemserver.repository.AttachmentRepository;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Lưu file đính kèm (ảnh minh chứng, tài liệu) của các yêu cầu tự phục vụ sinh viên lên
 * Cloudinary — dùng chung {@link CloudinaryStorageService} với module Quy định
 * (RegulationService), chỉ khác folder và resource_type. Trước đây (trước khi Cloudinary được
 * tích hợp vào backend) tính năng này lưu tạm ra đĩa cục bộ; nay đã bỏ hẳn, không còn phụ thuộc
 * vào filesystem của server nữa. */
@Service
public class AttachmentService {
    private static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024;

    private final AttachmentRepository attachmentRepository;
    private final CurrentUserService currentUserService;
    private final CloudinaryStorageService storage;
    private final String folder;

    public AttachmentService(
            AttachmentRepository attachmentRepository,
            CurrentUserService currentUserService,
            CloudinaryStorageService storage,
            @Value("${app.cloudinary.attachments-folder:sdms/attachments}") String folder) {
        this.attachmentRepository = attachmentRepository;
        this.currentUserService = currentUserService;
        this.storage = storage;
        this.folder = folder;
    }

    @Transactional
    public AttachmentResponse upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "File đính kèm không được để trống");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "File đính kèm vượt quá dung lượng cho phép (10MB)");
        }

        String originalName = sanitizeFileName(file.getOriginalFilename());
        AttachmentKind kind = resolveKind(file.getContentType());
        String resourceType = kind == AttachmentKind.IMAGE ? "image" : "raw";
        String publicId = UUID.randomUUID().toString();

        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Không đọc được file đính kèm");
        }

        var stored = storage.upload(content, publicId, folder, resourceType);

        Attachment attachment = new Attachment();
        attachment.setOriginalName(originalName);
        attachment.setCloudinaryPublicId(stored.publicId());
        attachment.setCloudinaryUrl(stored.secureUrl());
        attachment.setResourceType(resourceType);
        attachment.setContentType(file.getContentType());
        attachment.setSizeBytes(file.getSize());
        attachment.setKind(kind);
        attachment.setUploadedBy(currentUserService.getCurrentUserId());
        try {
            Attachment saved = attachmentRepository.save(attachment);
            return AttachmentResponse.from(saved, saved.getCloudinaryUrl());
        } catch (RuntimeException exception) {
            storage.deleteQuietly(stored.publicId(), resourceType);
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public List<AttachmentSummaryResponse> resolveSummaries(List<String> attachmentIds) {
        if (attachmentIds == null || attachmentIds.isEmpty()) {
            return List.of();
        }
        return attachmentIds.stream()
                .map(id -> attachmentRepository
                        .findById(id)
                        .orElseThrow(() -> new ApiException(
                                HttpStatus.BAD_REQUEST, "Không tìm thấy file đính kèm: " + id)))
                .map(attachment -> AttachmentSummaryResponse.from(attachment, attachment.getCloudinaryUrl()))
                .toList();
    }

    @Transactional(readOnly = true)
    public void validateExists(List<String> attachmentIds) {
        if (attachmentIds == null) {
            return;
        }
        for (String id : attachmentIds) {
            if (!attachmentRepository.existsById(id)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy file đính kèm: " + id);
            }
        }
    }

    private AttachmentKind resolveKind(String contentType) {
        if (contentType != null && contentType.toLowerCase().startsWith("image/")) {
            return AttachmentKind.IMAGE;
        }
        return AttachmentKind.DOCUMENT;
    }

    private String sanitizeFileName(String name) {
        if (name == null || name.isBlank()) {
            return "file";
        }
        return java.nio.file.Path.of(name).getFileName().toString();
    }
}
