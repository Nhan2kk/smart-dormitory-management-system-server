package fit.se.smartdormitorymanagementsystemserver.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.io.IOException;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class CloudinaryStorageService {
    public record StoredFile(String publicId, String secureUrl) {}

    private final Cloudinary cloudinary;
    private final String folder;
    private final boolean configured;

    public CloudinaryStorageService(
            @Value("${app.cloudinary.cloud-name:}") String cloudName,
            @Value("${app.cloudinary.api-key:}") String apiKey,
            @Value("${app.cloudinary.api-secret:}") String apiSecret,
            @Value("${app.cloudinary.folder:sdms/regulations}") String folder) {
        this.configured = !cloudName.isBlank() && !apiKey.isBlank() && !apiSecret.isBlank();
        this.cloudinary = new Cloudinary(ObjectUtils.asMap(
                "cloud_name", cloudName, "api_key", apiKey, "api_secret", apiSecret, "secure", true));
        this.folder = folder;
    }

    public StoredFile upload(byte[] bytes, String documentId) {
        requireConfiguration();
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> result = cloudinary.uploader().upload(
                    bytes,
                    ObjectUtils.asMap(
                            "folder", folder,
                            "public_id", documentId,
                            "resource_type", "raw",
                            "overwrite", true,
                            "invalidate", true));
            return new StoredFile((String) result.get("public_id"), (String) result.get("secure_url"));
        } catch (IOException exception) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Không thể tải tệp lên Cloudinary");
        }
    }

    public void deleteQuietly(String publicId) {
        if (!configured || publicId == null || publicId.isBlank()) return;
        try {
            cloudinary.uploader().destroy(publicId, ObjectUtils.asMap("resource_type", "raw", "invalidate", true));
        } catch (IOException ignored) {
            // Cleanup is best-effort; database/AI deletion must remain retryable.
        }
    }

    private void requireConfiguration() {
        if (!configured) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Cloudinary chưa được cấu hình (CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY, CLOUDINARY_API_SECRET)");
        }
    }
}
