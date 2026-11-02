package fit.se.smartdormitorymanagementsystemserver.observability;

import java.util.regex.Pattern;

/** Defense in depth for operational messages; never store request bodies or credentials. */
public final class ObservabilitySanitizer {
    private static final Pattern URI = Pattern.compile("(?i)(mongodb(?:\\+srv)?|rediss?)://[^\\s<>]+");
    private static final Pattern BEARER = Pattern.compile("(?i)Bearer\\s+[^\\s,;]+");
    private static final Pattern SECRET = Pattern.compile(
            "(?i)((?:password|passwd|token|secret|authorization|api[_-]?key)\\s*[=:]\\s*)(?:\"[^\"]*\"|'[^']*'|[^\\s,;]+)");

    /** Lớp tiện ích, không tạo đối tượng. */
    private ObservabilitySanitizer() {}

    /** Cắt độ dài, bỏ ký tự điều khiển và che chuỗi kết nối/mật khẩu/token trong log. */
    public static String text(String value, int maxLength) {
        if (value == null) return null;
        // Bound regex work even if the upstream collector sends a very long line.
        String text = value.substring(0, Math.min(value.length(), Math.max(maxLength * 2, 8192)));
        text = URI.matcher(text).replaceAll("$1://[redacted]");
        text = BEARER.matcher(text).replaceAll("Bearer [redacted]");
        text = SECRET.matcher(text).replaceAll("$1[redacted]");
        text = text.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", "");
        return text.substring(0, Math.min(text.length(), maxLength));
    }
}
