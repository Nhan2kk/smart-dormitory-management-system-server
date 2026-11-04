package fit.se.smartdormitorymanagementsystemserver.exception;

import org.springframework.http.HttpStatus;

/** An AI provider quota limit, preserved instead of being reported as a bad gateway. */
public class AiRateLimitException extends ApiException {
    private final Long retryAfterSeconds;

    public AiRateLimitException(String message, String code, Long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS, message, code, null);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public Long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
