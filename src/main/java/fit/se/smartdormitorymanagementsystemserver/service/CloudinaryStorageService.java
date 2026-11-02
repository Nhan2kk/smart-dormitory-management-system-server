package fit.se.smartdormitorymanagementsystemserver.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.io.IOException;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Client Cloudinary dùng chung cho mọi tính năng cần lưu file nhị phân (tài liệu quy định, ảnh/
 * tài liệu đính kèm của các yêu cầu sinh viên...). Mỗi tính năng tự chọn `folder`/`resourceType`
 * phù hợp khi gọi {@link #upload}; class này không giữ state riêng cho từng loại tài liệu. */
@Service
public class CloudinaryStorageService {
    /** Tệp đã lưu trên Cloudinary: public id, đường dẫn và loại tài nguyên. */
    public record StoredFile(String publicId, String secureUrl, String resourceType) {}

    private final Cloudinary cloudinary;
    private final String defaultFolder;
    private final boolean configured;

    /** Tạo dịch vụ lưu trữ Cloudinary từ cấu hình (thiếu cấu hình thì báo lỗi khi tải lên). */
    public CloudinaryStorageService(
            @Value("${app.cloudinary.cloud-name:}") String cloudName,
            @Value("${app.cloudinary.api-key:}") String apiKey,
            @Value("${app.cloudinary.api-secret:}") String apiSecret,
            @Value("${app.cloudinary.folder:sdms/regulations}") String defaultFolder) {
        this.configured = !cloudName.isBlank() && !apiKey.isBlank() && !apiSecret.isBlank();
        this.cloudinary = new Cloudinary(ObjectUtils.asMap(
                "cloud_name", cloudName, "api_key", apiKey, "api_secret", apiSecret, "secure", true));
        this.defaultFolder = defaultFolder;
    }

    /** Giữ nguyên cho RegulationService: upload dạng "raw" vào folder mặc định
     * ({@code app.cloudinary.folder}, ví dụ {@code sdms/regulations}). */
    public StoredFile upload(byte[] bytes, String publicId) {
        return upload(bytes, publicId, defaultFolder, "raw");
    }

    /** Upload 1 file nhị phân lên Cloudinary.
     *
     * @param resourceType {@code "image"} để Cloudinary tối ưu/biến đổi ảnh, hoặc {@code "raw"}
     *     cho mọi loại tài liệu khác (pdf, docx, txt...). */
    public StoredFile upload(byte[] bytes, String publicId, String folder, String resourceType) {
        requireConfiguration();
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> result = cloudinary.uploader().upload(
                    bytes,
                    ObjectUtils.asMap(
                            "folder", folder,
                            "public_id", publicId,
                            "resource_type", resourceType,
                            "overwrite", true,
                            "invalidate", true));
            return new StoredFile(
                    (String) result.get("public_id"),
                    (String) result.get("secure_url"),
                    (String) result.get("resource_type"));
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Không thể tải tệp lên Cloudinary");
        }
    }

    /** Giữ nguyên cho RegulationService: xoá 1 file "raw". */
    public void deleteQuietly(String publicId) {
        deleteQuietly(publicId, "raw");
    }

    /** Xóa tệp trên Cloudinary; lỗi chỉ ghi log. */
    public void deleteQuietly(String publicId, String resourceType) {
        if (!configured || publicId == null || publicId.isBlank()) return;
        try {
            cloudinary.uploader().destroy(
                    publicId, ObjectUtils.asMap("resource_type", resourceType, "invalidate", true));
        } catch (IOException ignored) {
            // Cleanup is best-effort; database deletion must remain retryable regardless.
        }
    }

    /** Báo lỗi 503 nếu chưa cấu hình Cloudinary. */
    private void requireConfiguration() {
        if (!configured) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Cloudinary chưa được cấu hình (CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY, CLOUDINARY_API_SECRET)");
        }
    }
}
