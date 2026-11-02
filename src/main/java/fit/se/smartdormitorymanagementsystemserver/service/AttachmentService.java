package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.attachment.AttachmentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.AttachmentSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.AttachmentKind;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Attachment;
import fit.se.smartdormitorymanagementsystemserver.repository.AttachmentRepository;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/** Lưu file đính kèm (ảnh minh chứng, tài liệu) của các yêu cầu tự phục vụ sinh viên lên
 * Cloudinary — dùng chung {@link CloudinaryStorageService} với module Quy định
 * (RegulationService), chỉ khác folder và resource_type. Trước đây (trước khi Cloudinary được
 * tích hợp vào backend) tính năng này lưu tạm ra đĩa cục bộ; nay đã bỏ hẳn, không còn phụ thuộc
 * vào filesystem của server nữa. */
@Service
public class AttachmentService {
    private final EntityReferenceResolver references;
    private static final Semaphore UPLOAD_SLOTS = new Semaphore(8, true);
    private static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024;

    private final AttachmentRepository attachmentRepository;
    private final CurrentUserService currentUserService;
    private final CloudinaryStorageService storage;
    private final String folder;

    /** Tạo dịch vụ tệp đính kèm lưu trên Cloudinary. */
    public AttachmentService(EntityReferenceResolver references,
            AttachmentRepository attachmentRepository,
            CurrentUserService currentUserService,
            CloudinaryStorageService storage,
            @Value("${app.cloudinary.attachments-folder:sdms/attachments}") String folder) {
        this.references = references;
        this.attachmentRepository = attachmentRepository;
        this.currentUserService = currentUserService;
        this.storage = storage;
        this.folder = folder;
    }

    /** Tải một tệp lên (kiểm tra loại và kích thước như tải nhiều tệp). */
    @Transactional
    public AttachmentResponse upload(MultipartFile file) {
        return uploadBatch(Collections.singletonList(file)).getFirst();
    }

    /** Validate before any upload; wait for every worker before deciding to commit or clean up. */
    @Transactional
    public List<AttachmentResponse> uploadBatch(List<MultipartFile> files) {
        if (files == null || files.isEmpty() || files.size() > 10) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mỗi lần tải lên từ 1 đến 10 tệp");
        }
        long total = 0;
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty() || file.getSize() > MAX_FILE_SIZE_BYTES) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Tệp phải có nội dung và không vượt quá 10MB");
            }
            String mime = file.getContentType();
            if (mime == null || !Set.of("image/jpeg", "image/png", "image/webp",
                    "application/pdf", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                    .contains(mime.toLowerCase(Locale.ROOT))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Chỉ hỗ trợ JPEG, PNG, WEBP, PDF và DOCX");
            }
            total += file.getSize();
        }
        if (total > 48L * 1024 * 1024) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tổng dung lượng tệp không vượt quá 48MB");
        }
        String owner = currentUserService.getCurrentUserId();
        var uploaded = new CopyOnWriteArrayList<CloudinaryStorageService.StoredFile>();
        Runnable cleanup = () -> uploaded.forEach(f -> storage.deleteQuietly(f.publicId(), f.resourceType()));
        // Covers transaction commit failures too, beyond saveAllAndFlush failures.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCompletion(int status) {
                        if (status != STATUS_COMMITTED) cleanup.run();
                    }
                });
        }
        // Virtual workers are capped per batch; a global semaphore also caps Cloudinary traffic.
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var futures = files.stream().map(file -> CompletableFuture.supplyAsync(() -> {
                boolean acquired = false;
                try {
                    UPLOAD_SLOTS.acquire();
                    acquired = true;
                    String resourceType = resolveKind(file.getContentType()) == AttachmentKind.IMAGE ? "image" : "raw";
                    var stored = storage.upload(file.getBytes(), UUID.randomUUID().toString(), folder, resourceType);
                    uploaded.add(stored);
                    Attachment attachment = new Attachment();
                    attachment.setOriginalName(sanitizeFileName(file.getOriginalFilename()));
                    attachment.setCloudinaryPublicId(stored.publicId());
                    attachment.setCloudinaryUrl(stored.secureUrl());
                    attachment.setResourceType(resourceType);
                    attachment.setContentType(file.getContentType());
                    attachment.setSizeBytes(file.getSize());
                    attachment.setKind(resolveKind(file.getContentType()));
                    attachment.setUploader(references.user(owner));
                    return attachment;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Tải tệp bị gián đoạn", e);
                } catch (IOException e) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Không đọc được tệp đính kèm");
                } finally {
                    if (acquired) UPLOAD_SLOTS.release();
                }
            }, executor)).toList();
            try {
                CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();
                var saved = attachmentRepository.saveAllAndFlush(futures.stream().map(CompletableFuture::join).toList());
                return saved.stream().map(item -> AttachmentResponse.from(item, item.getCloudinaryUrl())).toList();
            } catch (RuntimeException error) {
                cleanup.run();
                if (error instanceof CompletionException && error.getCause() instanceof RuntimeException cause) throw cause;
                throw error;
            }
        }
    }

    /** Thông tin rút gọn (kèm đường dẫn) của các tệp theo id, giữ thứ tự. */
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

    /** Báo lỗi 400 nếu có id tệp không tồn tại. */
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

    /** Loại tệp: ảnh nếu content type là image/*, còn lại là tài liệu. */
    private AttachmentKind resolveKind(String contentType) {
        if (contentType != null && contentType.toLowerCase().startsWith("image/")) {
            return AttachmentKind.IMAGE;
        }
        return AttachmentKind.DOCUMENT;
    }

    /** Tên tệp an toàn: bỏ đường dẫn và ký tự đặc biệt, giới hạn độ dài. */
    private String sanitizeFileName(String name) {
        if (name == null || name.isBlank()) {
            return "file";
        }
        String clean = name.replace('\\', '/');
        clean = clean.substring(clean.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "_");
        return clean.isBlank() ? "file" : clean.substring(0, Math.min(255, clean.length()));
    }
}
