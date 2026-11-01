package fit.se.smartdormitorymanagementsystemserver.service.importing;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.util.Arrays;
import org.springframework.http.HttpStatus;

/** Loại danh sách được nhập từ file và cột định danh duy nhất của từng dòng. */
public enum ImportKind {
    ASSETS("assets", "code"),
    ROOMS("rooms", "code"),
    EMPLOYEES("employees", "username");

    private final String path;
    private final String identityField;

    ImportKind(String path, String identityField) {
        this.path = path;
        this.identityField = identityField;
    }

    /** Đoạn đường dẫn API, ví dụ {@code /management/assets/import}. */
    public String path() {
        return path;
    }

    public String identityField() {
        return identityField;
    }

    public static ImportKind fromPath(String value) {
        return Arrays.stream(values())
                .filter(kind -> kind.path.equals(value))
                .findFirst()
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST, "Loại danh sách không hợp lệ", "INVALID_IMPORT_KIND", null));
    }
}
