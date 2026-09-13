package fit.se.smartdormitorymanagementsystemserver.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AiServiceApiUrlNormalizerTests {
    @Test
    void appendsApiPrefixToDockerServiceUrl() {
        assertThat(AiServiceApiUrlNormalizer.normalizeApiBaseUrl("http://ai-service:8000"))
                .isEqualTo("http://ai-service:8000/api/sdms/v1");
    }

    @Test
    void keepsConfiguredApiPrefixWithoutDuplicatingIt() {
        assertThat(AiServiceApiUrlNormalizer.normalizeApiBaseUrl(
                        "http://localhost:8000/api/sdms/v1/"))
                .isEqualTo("http://localhost:8000/api/sdms/v1");
    }
}
