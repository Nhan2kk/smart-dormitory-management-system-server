package fit.se.smartdormitorymanagementsystemserver.enums;

import java.text.Normalizer;
import java.util.Locale;

/** Giới tính dùng cho phân khu tầng KTX và đối chiếu sinh viên khi đăng ký/chuyển phòng. */
public enum Gender {
    MALE,
    FEMALE;

    /** Chuẩn hoá chuỗi tự do (vd. "male", "Nam", "nữ", "F") về enum; null nếu không nhận diện được. */
    public static Gender parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace('đ', 'd');
        return switch (normalized) {
            case "male", "m", "nam", "boy", "man" -> MALE;
            case "female", "f", "nu", "girl", "woman" -> FEMALE;
            default -> null;
        };
    }

    /** Giá trị gửi qua API (chữ thường). */
    public String toWireValue() {
        return name().toLowerCase(Locale.ROOT);
    }
}
