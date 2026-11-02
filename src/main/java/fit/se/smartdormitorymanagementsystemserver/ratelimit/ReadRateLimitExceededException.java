package fit.se.smartdormitorymanagementsystemserver.ratelimit;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import org.springframework.http.HttpStatus;

/** Lỗi 429 khi người dùng gọi API đọc quá nhanh. */
public class ReadRateLimitExceededException extends ApiException {
    private final long retryAfterSeconds;

    /** Lỗi kèm số giây phải chờ trước khi gọi lại. */
    public ReadRateLimitExceededException(long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS,
                "Bạn tải dữ liệu quá nhanh. Vui lòng thử lại sau " + retryAfterSeconds + " giây.",
                "RATE_LIMIT_EXCEEDED", null);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    /** Số giây phải chờ trước khi gọi lại. */
    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
