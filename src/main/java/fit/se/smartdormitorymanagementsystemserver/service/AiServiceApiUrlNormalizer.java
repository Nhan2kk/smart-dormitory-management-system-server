package fit.se.smartdormitorymanagementsystemserver.service;

/** Chuẩn hóa địa chỉ AI service về dạng có tiền tố /api/sdms/v1. */
final class AiServiceApiUrlNormalizer {
    private static final String AI_API_PREFIX = "/api/sdms/v1";

    /** Lớp tiện ích, không tạo đối tượng. */
    private AiServiceApiUrlNormalizer() {}

    /** Bỏ dấu / cuối và thêm tiền tố API nếu cấu hình chưa có. */
    static String normalizeApiBaseUrl(String configuredBaseUrl) {
        String baseUrlWithoutTrailingSlash = configuredBaseUrl.replaceAll("/+$", "");
        if (baseUrlWithoutTrailingSlash.endsWith(AI_API_PREFIX)) {
            return baseUrlWithoutTrailingSlash;
        }
        return baseUrlWithoutTrailingSlash + AI_API_PREFIX;
    }
}
