package fit.se.smartdormitorymanagementsystemserver.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;

/** Thân phản hồi lỗi thống nhất của API (mã HTTP, thông điệp, mã lỗi, đường dẫn xử lý tiếp). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(
        OffsetDateTime timestamp,
        int status,
        String error,
        String message,
        String path,
        String code,
        String actionPath,
        Object details) {
    /** Phản hồi lỗi không kèm chi tiết. */
    public ApiErrorResponse(OffsetDateTime timestamp, int status, String error, String message,
            String path, String code, String actionPath) {
        this(timestamp, status, error, message, path, code, actionPath, null);
    }
}
