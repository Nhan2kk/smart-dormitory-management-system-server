package fit.se.smartdormitorymanagementsystemserver.repository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;

/**
 * Làm sạch document nhật ký thô trước khi Spring Data dựng {@code AuditLog}.
 *
 * <p>Nhật ký cũ lưu nguyên object Java nên trong {@code beforeData}, {@code afterData} và
 * {@code metadata} còn {@code _class} ở mọi cấp (kể cả trong danh sách), hoặc lưu thẳng mảng/chuỗi.
 * Khi đọc, Spring Data dựng lại lớp cũ theo {@code _class} lồng bên trong và lỗi nếu lớp đã đổi cấu
 * trúc; mảng/chuỗi thì không chuyển được sang Map. Cả hai làm API nhật ký trả 500.
 */
public class AuditLogDocumentSanitizer {
    static final String CLASS_KEY = "_class";
    static final String VALUE_KEY = "value";
    private static final List<String> PAYLOAD_FIELDS = List.of("beforeData", "afterData", "metadata");

    /** Bản sao của document với các trường dữ liệu đã thành JSON thuần, đọc an toàn vào Map. */
    public Document sanitize(Document raw) {
        var document = new Document(raw);
        for (String field : PAYLOAD_FIELDS) {
            if (!document.containsKey(field) || document.get(field) == null) continue;
            document.put(field, toPlainObject(document.get(field)));
        }
        return document;
    }

    /** Chuyển giá trị thành Document chỉ gồm kiểu dữ liệu cơ bản (lưu được vào MongoDB). */
    private Document toPlainObject(Object value) {
        Object plain = toPlain(value);
        if (plain instanceof Map<?, ?> map) return new Document(castMap(map));
        var wrapped = new Document();
        wrapped.put(VALUE_KEY, plain);
        return wrapped;
    }

    /** Chuyển đệ quy map/list/giá trị về kiểu cơ bản; kiểu khác đổi thành chuỗi. */
    private Object toPlain(Object value) {
        if (value instanceof Map<?, ?> map) {
            var plain = new LinkedHashMap<String, Object>();
            map.forEach((key, item) -> {
                if (!CLASS_KEY.equals(key)) plain.put(String.valueOf(key), toPlain(item));
            });
            return new Document(plain);
        }
        if (value instanceof List<?> list) {
            var plain = new ArrayList<Object>(list.size());
            list.forEach(item -> plain.add(toPlain(item)));
            return plain;
        }
        return value;
    }

    /** Ép map bất kỳ thành map khóa chuỗi. */
    @SuppressWarnings("unchecked")
    private Map<String, Object> castMap(Map<?, ?> map) {
        return (Map<String, Object>) map;
    }
}
