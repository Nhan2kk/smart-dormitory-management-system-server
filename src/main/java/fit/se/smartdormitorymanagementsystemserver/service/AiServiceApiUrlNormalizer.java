package fit.se.smartdormitorymanagementsystemserver.service;

final class AiServiceApiUrlNormalizer {
    private static final String AI_API_PREFIX = "/api/sdms/v1";

    private AiServiceApiUrlNormalizer() {}

    static String normalizeApiBaseUrl(String configuredBaseUrl) {
        String baseUrlWithoutTrailingSlash = configuredBaseUrl.replaceAll("/+$", "");
        if (baseUrlWithoutTrailingSlash.endsWith(AI_API_PREFIX)) {
            return baseUrlWithoutTrailingSlash;
        }
        return baseUrlWithoutTrailingSlash + AI_API_PREFIX;
    }
}
