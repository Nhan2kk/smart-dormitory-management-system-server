package fit.se.smartdormitorymanagementsystemserver.exception;

import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final String actionPath;
    private final Object details;

    public ApiException(HttpStatus status, String message) {
        this(status, message, null, null);
    }

    /** `code` là mã lỗi nghiệp vụ ổn định cho frontend; `actionPath` là trang frontend nên dẫn người dùng tới (nút hành động). */
    public ApiException(HttpStatus status, String message, String code, String actionPath) {
        this(status, message, code, actionPath, null);
    }

    public ApiException(HttpStatus status, String message, String code, String actionPath, Object details) {
        super(message);
        this.status = status;
        this.code = code;
        this.actionPath = actionPath;
        this.details = details;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public String getActionPath() {
        return actionPath;
    }

    public Object getDetails() { return details; }
}
