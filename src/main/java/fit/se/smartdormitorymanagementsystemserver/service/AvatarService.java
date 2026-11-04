package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.auth.AvatarResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.io.IOException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/**
 * Ảnh đại diện của tài khoản đang đăng nhập (mọi vai trò).
 * Ảnh lưu trên Cloudinary dạng "image"; ảnh cũ chỉ bị xóa sau khi DB đã ghi ảnh mới thành công,
 * còn nếu ghi DB thất bại thì ảnh vừa upload bị xóa để không để rác trên Cloudinary.
 */
@Service
public class AvatarService {
    static final long MAX_BYTES = 2L * 1024 * 1024;

    private final CurrentUserService currentUserService;
    private final UserRepository userRepository;
    private final CloudinaryStorageService storage;
    private final String folder;

    /** Tạo dịch vụ ảnh đại diện. */
    public AvatarService(
            CurrentUserService currentUserService,
            UserRepository userRepository,
            CloudinaryStorageService storage,
            @Value("${app.cloudinary.avatars-folder:sdms/avatars}") String folder) {
        this.currentUserService = currentUserService;
        this.userRepository = userRepository;
        this.storage = storage;
        this.folder = folder;
    }

    /** Đổi ảnh đại diện: chỉ nhận JPEG/PNG/WebP thật (kiểm tra theo nội dung file), tối đa 2MB. */
    @Transactional
    public AvatarResponse change(MultipartFile file) {
        byte[] bytes = readValidImage(file);
        User user = currentUserService.requireCurrentUser();
        var stored = storage.upload(bytes, user.getId() + "-" + UUID.randomUUID(), folder, "image");
        String previousPublicId = user.getAvatarPublicId();
        afterTransaction(
                () -> storage.deleteQuietly(previousPublicId, "image"),
                () -> storage.deleteQuietly(stored.publicId(), "image"));
        user.setAvatarUrl(stored.secureUrl());
        user.setAvatarPublicId(stored.publicId());
        userRepository.save(user);
        return new AvatarResponse(user.getAvatarUrl());
    }

    /** Gỡ ảnh đại diện, quay về hiển thị chữ cái đầu. */
    @Transactional
    public AvatarResponse remove() {
        User user = currentUserService.requireCurrentUser();
        String previousPublicId = user.getAvatarPublicId();
        if (previousPublicId == null && user.getAvatarUrl() == null) return new AvatarResponse(null);
        user.setAvatarUrl(null);
        user.setAvatarPublicId(null);
        userRepository.save(user);
        afterTransaction(() -> storage.deleteQuietly(previousPublicId, "image"), () -> { });
        return new AvatarResponse(null);
    }

    private byte[] readValidImage(MultipartFile file) {
        if (file == null || file.isEmpty()) throw bad("Vui lòng chọn ảnh");
        if (file.getSize() > MAX_BYTES) throw bad("Ảnh đại diện tối đa 2MB");
        try {
            byte[] bytes = file.getBytes();
            if (!isSupportedImage(bytes)) throw bad("Chỉ hỗ trợ ảnh JPG, PNG hoặc WebP");
            return bytes;
        } catch (IOException exception) {
            throw bad("Không đọc được ảnh");
        }
    }

    /** Nhận diện theo chữ ký đầu file, không tin Content-Type do client gửi. */
    static boolean isSupportedImage(byte[] b) {
        if (b == null || b.length < 12) return false;
        boolean jpeg = (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
        boolean png = (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
        boolean webp = b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
        return jpeg || png || webp;
    }

    private static void afterTransaction(Runnable onCommit, Runnable onRollback) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            onCommit.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) onCommit.run();
                else onRollback.run();
            }
        });
    }

    private static ApiException bad(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message);
    }
}
