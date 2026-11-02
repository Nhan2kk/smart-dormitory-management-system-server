package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Thu gọn DTO nghiệp vụ thành JSON chỉ gồm các trường được liệt kê (danh sách trắng), để kết quả
 * gửi cho model không bao giờ kèm CCCD, tài khoản ngân hàng, token hay trường nhạy cảm khác.
 */
@Component
public class ChatAiDataShaper {
    private static final List<String> SECRET_KEYS =
            List.of("password", "token", "cccd", "accountnumber", "bankaccount");

    private final ObjectMapper objectMapper;

    /** Tạo bộ dựng dữ liệu JSON gửi model. */
    public ChatAiDataShaper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** Đối tượng JSON rỗng. */
    public ObjectNode object() {
        return objectMapper.createObjectNode();
    }

    /** Mảng JSON rỗng. */
    public ArrayNode array() {
        return objectMapper.createArrayNode();
    }

    /** Chuyển giá trị thành JSON sau khi che dữ liệu nhạy cảm. */
    public JsonNode tree(Object value) {
        return objectMapper.valueToTree(value);
    }

    /**
     * Ranh giới cuối cho cả dữ liệu gửi model lẫn bảng hiển thị, áp cho mọi công cụ (kể cả công cụ cũ): bỏ hẳn
     * trường bí mật (mật khẩu, token, CCCD, số tài khoản) và che số điện thoại/email ở mọi cấp lồng nhau.
     */
    public ChatAiToolOutput secure(ChatAiToolOutput output) {
        Object plain = objectMapper.treeToValue(objectMapper.valueToTree(output), Object.class);
        return objectMapper.treeToValue(objectMapper.valueToTree(scrub(plain)), ChatAiToolOutput.class);
    }

    /** Che đệ quy dữ liệu nhạy cảm (mật khẩu, token, liên hệ) trong map/list. */
    private Object scrub(Object value) {
        if (value instanceof Map<?, ?> map) return scrubMap(map);
        if (value instanceof Collection<?> list) return list.stream().map(this::scrub).toList();
        return value;
    }

    /** Bỏ khóa bí mật và che thông tin liên hệ trong một map. */
    private Map<String, Object> scrubMap(Map<?, ?> map) {
        Map<String, Object> clean = new LinkedHashMap<>();
        // Khối thống kê ghi tên trường trong "key" và giá trị trong "value": xét theo tên đó.
        String statKey = normalizeKey(Objects.toString(map.get("key"), ""));
        map.forEach((key, item) -> {
            String name = String.valueOf(key);
            String normalized = normalizeKey(name);
            if (isSecret(normalized)) return;
            boolean statValue = name.equals("value");
            if (statValue && isSecret(statKey)) {
                clean.put(name, null);
            } else if (item instanceof String text && (isContact(normalized) || statValue && isContact(statKey))) {
                clean.put(name, mask(text));
            } else {
                clean.put(name, scrub(item));
            }
        });
        return clean;
    }

    /** Tên khóa viết thường, bỏ dấu gạch dưới để so khớp. */
    private static String normalizeKey(String key) {
        return key.replace("_", "").toLowerCase(Locale.ROOT);
    }

    /** Khóa chứa thông tin bí mật (mật khẩu, token...). */
    private static boolean isSecret(String key) {
        return SECRET_KEYS.stream().anyMatch(key::contains);
    }

    /** Khóa là số điện thoại hoặc email. */
    private static boolean isContact(String key) {
        return key.contains("phone") || key.contains("email");
    }

    /** Đọc chuỗi JSON. */
    public JsonNode readTree(String json) {
        return objectMapper.readTree(json);
    }

    /** Chỉ lấy các trường cho trước của một đối tượng. */
    public ObjectNode pick(Object source, List<String> fields) {
        ObjectNode result = objectMapper.createObjectNode();
        if (source == null) return result;
        JsonNode node = source instanceof JsonNode json ? json : objectMapper.valueToTree(source);
        for (String field : fields) {
            JsonNode value = node.get(field);
            if (value != null && !value.isNull()) result.set(field, value);
        }
        return result;
    }

    /** Chỉ lấy các trường cho trước của từng đối tượng trong danh sách. */
    public ArrayNode pickAll(Collection<?> sources, List<String> fields) {
        ArrayNode result = objectMapper.createArrayNode();
        sources.forEach(source -> result.add(pick(source, fields)));
        return result;
    }

    /** Dòng bảng hiển thị cho người dùng, cùng thứ tự cột. */
    public List<Map<String, Object>> rows(JsonNode array, List<String> keys) {
        return array.valueStream().map(node -> {
            Map<String, Object> row = new LinkedHashMap<>();
            for (String key : keys) {
                JsonNode value = node.get(key);
                row.put(key, value == null || value.isNull() ? null : objectMapper.treeToValue(value, Object.class));
            }
            return row;
        }).toList();
    }

    /** Bảng hiển thị dựng từ chính các dòng JSON đã gửi cho model. */
    public ChatAiDataBlock table(
            String titleKey, String scope, List<ChatAiDataBlock.Column> columns, JsonNode items, long totalRows) {
        List<String> keys = columns.stream().map(ChatAiDataBlock.Column::key).toList();
        return ChatAiDataBlock.table(titleKey, scope, columns, rows(items, keys), totalRows);
    }

    /** Che bớt giữa chuỗi (số điện thoại, email) khi cán bộ tra cứu sinh viên qua chat. */
    public static String mask(String value) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.trim();
        int at = trimmed.indexOf('@');
        if (at > 0) {
            String name = trimmed.substring(0, at);
            return name.charAt(0) + "***" + trimmed.substring(at);
        }
        if (trimmed.length() <= 4) return "***";
        return "***" + trimmed.substring(trimmed.length() - 3);
    }
}
