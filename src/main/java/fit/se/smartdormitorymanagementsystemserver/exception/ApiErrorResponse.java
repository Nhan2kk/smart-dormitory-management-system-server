package fit.se.smartdormitorymanagementsystemserver.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.OffsetDateTime;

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
    public ApiErrorResponse(OffsetDateTime timestamp, int status, String error, String message,
            String path, String code, String actionPath) {
        this(timestamp, status, error, message, path, code, actionPath, null);
    }
}
