package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.regulation.RegulationCategoryRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.regulation.RegulationCategoryResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.regulation.RegulationDocumentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.regulation.RegulationUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.RegulationStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RegulationCategory;
import fit.se.smartdormitorymanagementsystemserver.models.RegulationDocument;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.RegulationCategoryRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegulationDocumentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class RegulationService {
    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024;
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "docx", "txt", "md");

    private final RegulationDocumentRepository documentRepository;
    private final RegulationCategoryRepository categoryRepository;
    private final CloudinaryStorageService storage;
    private final AiDocumentClient aiClient;
    private final UserRepository userRepository;

    public RegulationService(
            RegulationDocumentRepository documentRepository,
            RegulationCategoryRepository categoryRepository,
            CloudinaryStorageService storage,
            AiDocumentClient aiClient,
            UserRepository userRepository) {
        this.documentRepository = documentRepository;
        this.categoryRepository = categoryRepository;
        this.storage = storage;
        this.aiClient = aiClient;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<RegulationDocumentResponse> list(
            int page, int size, String keyword, String categoryId, RegulationStatus status) {
        if (page < 0 || size < 1 || size > 500) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Phân trang không hợp lệ");
        }
        Specification<RegulationDocument> spec = (root, query, cb) -> cb.conjunction();
        if (keyword != null && !keyword.isBlank()) {
            String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("title")), pattern),
                    cb.like(cb.lower(root.get("originalFilename")), pattern)));
        }
        if (categoryId != null && !categoryId.isBlank()) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("category").get("id"), categoryId));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        var result = documentRepository.findAll(
                spec, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "updatedAt")));
        return PageResponse.from(result.map(RegulationDocumentResponse::from));
    }

    @Transactional(readOnly = true)
    public RegulationDocumentResponse get(String id) {
        return RegulationDocumentResponse.from(findDocument(id));
    }

    public java.util.List<fit.se.smartdormitorymanagementsystemserver.dto.regulation.RegulationBatchUploadResult> uploadBatch(
            java.util.List<MultipartFile> files, String title, String categoryId, boolean published) {
        if (files == null || files.isEmpty() || files.size() > 10 || files.stream().mapToLong(MultipartFile::getSize).sum() > 48L * 1024 * 1024) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tối đa 10 tệp và tổng dung lượng 48MB");
        }
        files.forEach(this::validateFile);
        findCategory(categoryId);
        if (title == null || title.isBlank() || title.length() > 255) throw new ApiException(HttpStatus.BAD_REQUEST, "Tiêu đề không hợp lệ");
        var context = org.springframework.security.core.context.SecurityContextHolder.getContext();
        try (var workers = java.util.concurrent.Executors.newFixedThreadPool(Math.min(4, files.size()));
             var executor = new org.springframework.security.concurrent.DelegatingSecurityContextExecutorService(workers, context)) {
            var futures = files.stream().map(file -> java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try {
                    String name = files.size() == 1 ? title : file.getOriginalFilename();
                    return new fit.se.smartdormitorymanagementsystemserver.dto.regulation.RegulationBatchUploadResult(
                        file.getOriginalFilename(), upload(file, name == null ? title : name, categoryId, published), null);
                } catch (RuntimeException error) {
                    return new fit.se.smartdormitorymanagementsystemserver.dto.regulation.RegulationBatchUploadResult(
                        file.getOriginalFilename(), null, error.getMessage());
                }
            }, executor)).toList();
            return futures.stream().map(java.util.concurrent.CompletableFuture::join).toList();
        }
    }

    public RegulationDocumentResponse upload(
            MultipartFile file, String title, String categoryId, boolean published) {
        validateFile(file);
        RegulationCategory category = findCategory(categoryId);
        String id = UUID.randomUUID().toString();
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Không đọc được tệp tải lên");
        }

        String filename = file.getOriginalFilename() == null ? "document" : file.getOriginalFilename();
        String contentType = file.getContentType() == null ? "application/octet-stream" : file.getContentType();
        var stored = storage.upload(content, id);

        RegulationDocument document = new RegulationDocument();
        document.setId(id);
        document.setTitle(title.trim());
        document.setCategory(category);
        document.setOriginalFilename(filename);
        document.setContentType(contentType);
        document.setSizeBytes(content.length);
        document.setChecksum(sha256(content));
        document.setCloudinaryPublicId(stored.publicId());
        document.setCloudinaryUrl(stored.secureUrl());
        document.setAiDocumentId(id);
        document.setStatus(RegulationStatus.PROCESSING);
        document.setCreator(currentUser());
        document.setCreatedBy(currentUsername());
        try {
            document = documentRepository.saveAndFlush(document);
        } catch (RuntimeException exception) {
            storage.deleteQuietly(stored.publicId());
            throw exception;
        }

        try {
            var indexed = aiClient.index(content, filename, contentType, id, currentUsername());
            if (!published) aiClient.setActive(indexed.id(), false);
            document.setAiDocumentId(indexed.id());
            document.setAiVersion(indexed.version());
            document.setChunkCount(indexed.chunkCount());
            document.setAiError(null);
            document.setStatus(published ? RegulationStatus.PUBLISHED : RegulationStatus.HIDDEN);
            documentRepository.save(document);
            return get(id);
        } catch (RuntimeException exception) {
            aiClient.deleteQuietly(id);
            document.setStatus(RegulationStatus.FAILED);
            document.setAiError(limitError(exception.getMessage()));
            documentRepository.save(document);
            return get(id);
        }
    }

    @Transactional
    public RegulationDocumentResponse update(String id, RegulationUpdateRequest request) {
        if (request.status() == RegulationStatus.PROCESSING || request.status() == RegulationStatus.FAILED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Không thể đặt trạng thái xử lý thủ công");
        }
        RegulationDocument document = findDocument(id);
        aiClient.setActive(document.getAiDocumentId(), request.status() == RegulationStatus.PUBLISHED);
        document.setTitle(request.title().trim());
        document.setCategory(findCategory(request.categoryId()));
        document.setStatus(request.status());
        return RegulationDocumentResponse.from(documentRepository.save(document));
    }

    @Transactional
    public void delete(String id) {
        RegulationDocument document = findDocument(id);
        documentRepository.delete(document);
        documentRepository.flush();
        aiClient.deleteQuietly(document.getAiDocumentId());
        storage.deleteQuietly(document.getCloudinaryPublicId());
    }

    @Transactional(readOnly = true)
    public java.util.List<RegulationCategoryResponse> categories() {
        return categoryRepository.findAllByOrderByDisplayOrderAscNameAsc().stream()
                .map(item -> RegulationCategoryResponse.from(item, documentRepository.countByCategoryId(item.getId())))
                .toList();
    }

    @Transactional
    public RegulationCategoryResponse createCategory(RegulationCategoryRequest request) {
        String name = request.name().trim();
        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw new ApiException(HttpStatus.CONFLICT, "Danh mục đã tồn tại");
        }
        RegulationCategory category = new RegulationCategory();
        category.setName(name);
        category.setDisplayOrder(request.displayOrder() == null ? 0 : request.displayOrder());
        return RegulationCategoryResponse.from(categoryRepository.save(category), 0);
    }

    @Transactional
    public void deleteCategory(String id) {
        RegulationCategory category = findCategory(id);
        if (documentRepository.countByCategoryId(id) > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Không thể xóa danh mục đang có tài liệu");
        }
        categoryRepository.delete(category);
    }

    private RegulationDocument findDocument(String id) {
        return documentRepository.findOneById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy quy định"));
    }

    private RegulationCategory findCategory(String id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Không tìm thấy danh mục"));
    }

    private void validateFile(MultipartFile file) {
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String extension = filename.contains(".")
                ? filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT)
                : "";
        if (file.isEmpty() || file.getSize() > MAX_FILE_SIZE || !ALLOWED_EXTENSIONS.contains(extension)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Chỉ nhận PDF, DOCX, TXT, MD có kích thước tối đa 10 MB");
        }
    }

    private String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private String limitError(String message) {
        String value = message == null || message.isBlank()
                ? "Dịch vụ AI không thể lập chỉ mục tài liệu"
                : message.trim();
        return value.length() <= 1000 ? value : value.substring(0, 1000);
    }

    private String currentUsername() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }

    /** Tài khoản đang thao tác (null nếu không có phiên, ví dụ tác vụ nền). */
    private User currentUser() {
        String username = currentUsername();
        return username == null ? null : userRepository.findByUsername(username).orElse(null);
    }
}
