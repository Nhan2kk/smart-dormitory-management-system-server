package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tham số đã kiểm tra theo khai báo của công cụ. Tham số lạ do model tự thêm (ví dụ
 * {@code studentId}) bị bỏ hẳn, không bao giờ tới được service.
 */
public final class ChatAiToolArguments {
    private final Map<String, Object> values;
    private final String language;

    /** Tham số đã kiểm tra kèm ngôn ngữ trả lời. */
    private ChatAiToolArguments(Map<String, Object> values, String language) {
        this.values = values;
        this.language = "en".equals(language) ? "en" : "vi";
    }

    /** Không có tham số. */
    public static ChatAiToolArguments empty() {
        return new ChatAiToolArguments(Map.of(), "vi");
    }

    /** Kiểm tra và chuyển kiểu tham số model gửi (ngôn ngữ mặc định tiếng Việt). */
    public static ChatAiToolArguments validate(List<ChatAiToolParameter> parameters, Map<String, ?> raw) {
        return validate(parameters, raw, "vi");
    }

    /** {@code language}: ngôn ngữ trả lời đã cấu hình, dùng cho câu số liệu chuẩn ({@link ChatAiFacts}). */
    public static ChatAiToolArguments validate(
            List<ChatAiToolParameter> parameters, Map<String, ?> raw, String language) {
        Map<String, ?> input = raw == null ? Map.of() : raw;
        Map<String, Object> values = new HashMap<>();
        for (ChatAiToolParameter parameter : parameters) {
            Object rawValue = input.get(parameter.name());
            if (parameter.type() == ChatAiToolParameter.Type.QUERY) {
                if (!(rawValue instanceof Map<?, ?> map) || map.toString().length() > parameter.maxLength()) {
                    throw new ChatAiToolException(
                            "Tham số query phải là đối tượng truy vấn hợp lệ, tối đa 12000 ký tự.");
                }
                values.put(parameter.name(), map);
                continue;
            }
            String text = rawValue == null ? null : rawValue.toString().trim();
            if (text == null || text.isEmpty()) {
                if (parameter.required()) {
                    throw new ChatAiToolException("Thiếu tham số " + parameter.name() + ".");
                }
                continue;
            }
            values.put(parameter.name(), parse(parameter, text));
        }
        return new ChatAiToolArguments(Map.copyOf(values), language);
    }

    /** Chuyển chuỗi tham số về đúng kiểu (enum, tháng, ngày, văn bản, truy vấn). */
    private static Object parse(ChatAiToolParameter parameter, String text) {
        try {
            return switch (parameter.type()) {
                case QUERY -> throw new ChatAiToolException("Tham số truy vấn không hợp lệ.");
                case ENUM -> {
                    if (!parameter.allowedValues().contains(text)) {
                        throw new ChatAiToolException("Giá trị " + parameter.name() + " không hợp lệ.");
                    }
                    yield text;
                }
                case TEXT -> {
                    if (text.length() > parameter.maxLength()) {
                        throw new ChatAiToolException("Tham số " + parameter.name() + " quá dài.");
                    }
                    yield text;
                }
                case MONTH -> checkYear(YearMonth.parse(text).getYear(), parameter, YearMonth.parse(text));
                case DATE -> checkYear(LocalDate.parse(text).getYear(), parameter, LocalDate.parse(text));
            };
        } catch (DateTimeParseException exception) {
            throw new ChatAiToolException("Tham số " + parameter.name() + " sai định dạng.");
        }
    }

    /** Năm của tham số phải trong khoảng 2000–2100. */
    private static Object checkYear(int year, ChatAiToolParameter parameter, Object value) {
        if (year < 2000 || year > 2100) {
            throw new ChatAiToolException("Tham số " + parameter.name() + " ngoài khoảng cho phép.");
        }
        return value;
    }

    /** Tham số dạng văn bản; không có thì null. */
    public String text(String name) {
        return (String) values.get(name);
    }

    /** Tham số dạng tháng; không có thì null. */
    public YearMonth month(String name) {
        return (YearMonth) values.get(name);
    }

    /** Tham số dạng ngày; không có thì null. */
    public LocalDate date(String name) {
        return (LocalDate) values.get(name);
    }

    /** Không có tham số nào. */
    public boolean isEmpty() {
        return values.isEmpty();
    }

    /** Ngôn ngữ trả lời (vi/en). */
    public String language() {
        return language;
    }
    /** Truy vấn có cấu trúc của công cụ tra cứu dữ liệu. */
    public Map<?, ?> query() {
        return (Map<?, ?>) values.get("query");
    }
}
