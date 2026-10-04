package fit.se.smartdormitorymanagementsystemserver.exception;

import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;
    private final String actionPath;

    public ApiException(HttpStatus status, String message) {
        this(status, message, null, null);
    }

    /** `code` là mã lỗi nghiệp vụ ổn định cho frontend; `actionPath` là trang frontend nên dẫn người dùng tới (nút hành động). */
    public ApiException(HttpStatus status, String message, String code, String actionPath) {
        super(message);
        this.status = status;
        this.code = code;
        this.actionPath = actionPath;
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
}
