package fit.se.smartdormitorymanagementsystemserver.service.importing;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Chuẩn hóa chuỗi (bỏ dấu, chữ thường) và đổi nhãn tiếng Việt/tiếng Anh trong file nhập sang mã enum. */
@Component
public class EnumLabelResolver {
    private static final Map<String, String> VIETNAMESE_LABELS = Map.ofEntries(
            Map.entry("tot", "GOOD"),
            Map.entry("hu hong", "DAMAGED"),
            Map.entry("hong", "DAMAGED"),
            Map.entry("dang bao tri", "MAINTENANCE"),
            Map.entry("bao tri", "MAINTENANCE"),
            Map.entry("dang dung", "ACTIVE"),
            Map.entry("dang su dung", "ACTIVE"),
            Map.entry("dang lam", "ACTIVE"),
            Map.entry("hoat dong", "ACTIVE"),
            Map.entry("ngung dung", "INACTIVE"),
            Map.entry("ngung su dung", "INACTIVE"),
            Map.entry("ngung lam", "INACTIVE"),
            Map.entry("trong", "EMPTY"),
            Map.entry("con cho trong", "EMPTY"),
            Map.entry("nghi phep", "ON_LEAVE"),
            Map.entry("nhan vien", "EMPLOYEE"),
            Map.entry("quan tri vien", "ADMIN"));

    private static final Map<String, String> GENDERS = Map.of(
            "nam", "male", "male", "male",
            "nu", "female", "female", "female",
            "khac", "other", "other", "other");

    /** Bỏ dấu tiếng Việt, đổi đ→d, chữ thường và gộp khoảng trắng. */
    public String normalize(String value) {
        String text = value == null ? "" : value.trim();
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");
    }

    /** Giới tính từ nhãn người dùng nhập (Nam/Nữ/male/female...). */
    public String gender(String value) {
        String normalized = normalize(value);
        if (normalized.isEmpty()) return null;
        String gender = GENDERS.get(normalized);
        if (gender == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Giới tính không hợp lệ", "INVALID_GENDER", null);
        }
        return gender;
    }

    /**
     * @param fallback giá trị dùng khi ô trống (ví dụ giữ nguyên trạng thái hiện có khi UPSERT)
     * @param allowed  các mã enum hợp lệ cho cột này
     */
    public String resolve(String value, String fallback, String... allowed) {
        if (value == null || value.isBlank()) return fallback;
        String normalized = normalize(value).replace('_', ' ');
        String code = VIETNAMESE_LABELS.getOrDefault(
                normalized, normalized.replace(' ', '_').toUpperCase(Locale.ROOT));
        if (!Arrays.asList(allowed).contains(code)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "Giá trị danh mục không hợp lệ: " + value, "INVALID_ENUM", null);
        }
        return code;
    }
}
