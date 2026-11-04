package fit.se.smartdormitorymanagementsystemserver.exception;

import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimitExceededException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.OffsetDateTime;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Chuyển mọi ngoại lệ thành phản hồi lỗi JSON thống nhất. */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Body không đọc được (JSON sai, định dạng thời gian sai): 400. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableBody(
            HttpMessageNotReadableException exception, HttpServletRequest request) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Dữ liệu hoặc định dạng thời gian không hợp lệ", request.getRequestURI());
    }

    /** Vượt giới hạn tần suất đọc: 429 kèm header Retry-After. */
    @ExceptionHandler(ReadRateLimitExceededException.class)
    public ResponseEntity<ApiErrorResponse> handleReadRateLimit(
            ReadRateLimitExceededException exception, HttpServletRequest request) {
        var response = buildResponse(exception.getStatus(), exception.getMessage(), request.getRequestURI(),
                exception.getCode(), null);
        return ResponseEntity.status(response.getStatusCode())
                .header("Retry-After", Long.toString(exception.getRetryAfterSeconds()))
                .body(response.getBody());
    }

    /** Vượt hạn mức AI: giữ mã lỗi và header Retry-After từ dịch vụ AI. */
    @ExceptionHandler(AiRateLimitException.class)
    public ResponseEntity<ApiErrorResponse> handleAiRateLimit(
            AiRateLimitException exception, HttpServletRequest request) {
        var response = handleApiException(exception, request);
        if (exception.getRetryAfterSeconds() == null) return response;
        return ResponseEntity.status(response.getStatusCode())
                .header("Retry-After", Long.toString(exception.getRetryAfterSeconds()))
                .body(response.getBody());
    }

    /** Lỗi nghiệp vụ: trả đúng mã HTTP, mã lỗi và chi tiết của ApiException. */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApiException(
            ApiException exception, HttpServletRequest request) {
        return ResponseEntity.status(exception.getStatus()).body(new ApiErrorResponse(
                OffsetDateTime.now(), exception.getStatus().value(), exception.getStatus().getReasonPhrase(),
                exception.getMessage(), request.getRequestURI(), exception.getCode(),
                exception.getActionPath(), exception.getDetails()));
    }

    /** Dữ liệu không qua kiểm tra hợp lệ: 400 với danh sách trường lỗi. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationException(
            MethodArgumentNotValidException exception, HttpServletRequest request) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> fieldError.getField() + ": " + fieldError.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return buildResponse(HttpStatus.BAD_REQUEST, message, request.getRequestURI(), "VALIDATION_ERROR", null);
    }

    /** Ràng buộc DB (unique/khóa ngoại) bị vi phạm do tranh chấp đồng thời: trả 409 thay vì 500. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataConflict(
            DataIntegrityViolationException exception, HttpServletRequest request) {
        return buildResponse(HttpStatus.CONFLICT, "Dữ liệu bị trùng hoặc đang được sử dụng bởi hồ sơ khác",
                request.getRequestURI(), "DATA_CONFLICT", null);
    }

    /** Không đủ quyền: 403. */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(
            AccessDeniedException exception, HttpServletRequest request) {
        return buildResponse(HttpStatus.FORBIDDEN, "Không có quyền truy cập", request.getRequestURI());
    }

    /** Đường dẫn API không tồn tại: 404. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNoResourceFound(
            NoResourceFoundException exception, HttpServletRequest request) {
        return buildResponse(HttpStatus.NOT_FOUND, "Không tìm thấy API", request.getRequestURI());
    }

    /** Gọi sai method (vd. GET tới API đã chuyển sang POST) là lỗi của client, không phải lỗi hệ thống. */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException exception, HttpServletRequest request) {
        return buildResponse(HttpStatus.METHOD_NOT_ALLOWED,
                "API không hỗ trợ phương thức " + exception.getMethod(), request.getRequestURI());
    }

    /** Lỗi chưa xử lý: ghi log đầy đủ, trả 500 không lộ chi tiết. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnhandledException(
            Exception exception, HttpServletRequest request) {
        LOGGER.error("Unhandled error while processing {}", request.getRequestURI(), exception);
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Lỗi hệ thống", request.getRequestURI());
    }

    /** Phản hồi lỗi không có mã lỗi. */
    private ResponseEntity<ApiErrorResponse> buildResponse(
            HttpStatus status, String message, String path) {
        return buildResponse(status, message, path, null, null);
    }

    /** Phản hồi lỗi kèm mã lỗi và đường dẫn xử lý tiếp. */
    private ResponseEntity<ApiErrorResponse> buildResponse(
            HttpStatus status, String message, String path, String code, String actionPath) {
        return ResponseEntity.status(status)
                .body(new ApiErrorResponse(
                        OffsetDateTime.now(),
                        status.value(),
                        status.getReasonPhrase(),
                        message,
                        path,
                        code,
                        actionPath));
    }
}
