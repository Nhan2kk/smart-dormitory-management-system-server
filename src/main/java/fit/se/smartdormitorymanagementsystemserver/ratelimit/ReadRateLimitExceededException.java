package fit.se.smartdormitorymanagementsystemserver.ratelimit;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import org.springframework.http.HttpStatus;

public class ReadRateLimitExceededException extends ApiException {
    private final long retryAfterSeconds;

    public ReadRateLimitExceededException(long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS,
                "Bạn tải dữ liệu quá nhanh. Vui lòng thử lại sau " + retryAfterSeconds + " giây.",
                "RATE_LIMIT_EXCEEDED", null);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
