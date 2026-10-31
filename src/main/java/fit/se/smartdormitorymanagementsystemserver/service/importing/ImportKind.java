package fit.se.smartdormitorymanagementsystemserver.service.importing;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.HttpStatus;

/** Loại danh sách được nhập từ file và cột định danh duy nhất của từng dòng. */
public enum ImportKind {
    ASSETS("assets", "code", "Mã tài sản *", "Tên tài sản *", "Loại *", "Tòa", "Tầng", "Phòng", "Tình trạng",
            "Trạng thái", "Ngày đưa vào sử dụng", "Ghi chú"),
    ROOMS("rooms", "code", "Mã phòng *", "Tòa *", "Tầng *", "Loại phòng", "Sức chứa *", "Giường tầng", "Giá/tháng",
            "Diện tích", "Trạng thái", "Ghi chú"),
    EMPLOYEES("employees", "username", "Tên đăng nhập *", "Họ và tên *", "Email", "Số điện thoại", "Chức vụ *",
            "Phòng ban", "Ngày vào làm", "Vai trò", "Tòa phụ trách", "Ngày sinh", "Giới tính", "Địa chỉ", "Mật khẩu");

    private final String path;
    private final String identityField;
    private final List<String> templateHeaders;

    ImportKind(String path, String identityField, String... templateHeaders) {
        this.path = path;
        this.identityField = identityField;
        this.templateHeaders = List.of(templateHeaders);
    }

    /** Đoạn đường dẫn API, ví dụ {@code /management/assets/import}. */
    public String path() {
        return path;
    }

    public String identityField() {
        return identityField;
    }

    public List<String> templateHeaders() {
        return templateHeaders;
    }

    public static ImportKind fromPath(String value) {
        return Arrays.stream(values())
                .filter(kind -> kind.path.equals(value))
                .findFirst()
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST, "Loại danh sách không hợp lệ", "INVALID_IMPORT_KIND", null));
    }
}
