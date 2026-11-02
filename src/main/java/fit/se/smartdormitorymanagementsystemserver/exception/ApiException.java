package fit.se.smartdormitorymanagementsystemserver.exception;

import org.springframework.http.HttpStatus;

/** Lỗi nghiệp vụ trả về client với mã HTTP, mã lỗi và gợi ý xử lý. */
public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final String actionPath;
    private final Object details;

    /** Lỗi chỉ có mã HTTP và thông điệp. */
    public ApiException(HttpStatus status, String message) {
        this(status, message, null, null);
    }

    /** `code` là mã lỗi nghiệp vụ ổn định cho frontend; `actionPath` là trang frontend nên dẫn người dùng tới (nút hành động). */
    public ApiException(HttpStatus status, String message, String code, String actionPath) {
        this(status, message, code, actionPath, null);
    }

    /** Lỗi đầy đủ: mã lỗi ổn định cho frontend, đường dẫn để xử lý tiếp và dữ liệu chi tiết. */
    public ApiException(HttpStatus status, String message, String code, String actionPath, Object details) {
        super(message);
        this.status = status;
        this.code = code;
        this.actionPath = actionPath;
        this.details = details;
    }

    /** Mã HTTP trả về. */
    public HttpStatus getStatus() {
        return status;
    }

    /** Mã lỗi ổn định cho frontend; có thể null. */
    public String getCode() {
        return code;
    }

    /** Đường dẫn màn hình giúp người dùng xử lý lỗi; có thể null. */
    public String getActionPath() {
        return actionPath;
    }

    /** Dữ liệu chi tiết kèm lỗi; có thể null. */
    public Object getDetails() { return details; }
}
