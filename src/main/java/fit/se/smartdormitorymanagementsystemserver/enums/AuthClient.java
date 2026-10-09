package fit.se.smartdormitorymanagementsystemserver.enums;

import java.util.Locale;

/** Ứng dụng đăng nhập: quyết định thời hạn refresh token (web ngắn, mobile dài như Zalo). */
public enum AuthClient {
    WEB,
    MOBILE;

    /** Giá trị `client` trong body đăng nhập; thiếu hoặc lạ thì coi là web (client cũ không gửi). */
    public static AuthClient fromWire(String value) {
        if (value == null || value.isBlank()) {
            return WEB;
        }
        return "mobile".equals(value.trim().toLowerCase(Locale.ROOT)) ? MOBILE : WEB;
    }
}
