package fit.se.smartdormitorymanagementsystemserver.service;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Chuyển dữ liệu trước/sau và metadata của nhật ký hệ thống thành JSON thuần (Map, List, chuỗi, số)
 * trước khi lưu vào MongoDB.
 *
 * <p>Nếu lưu nguyên object Java (DTO, record, entity), MongoDB ghi kèm tên lớp ({@code _class}) và khi
 * đọc lại sẽ dựng lại đúng lớp đó. Chỉ cần lớp đổi cấu trúc (thêm/bớt trường) là đọc nhật ký cũ bị lỗi
 * và API nhật ký trả 500. Lưu dạng JSON thuần thì nhật ký không phụ thuộc vào lớp Java nào.
 */
@Component
public class AuditDataNormalizer {
  private static final Logger LOGGER = LoggerFactory.getLogger(AuditDataNormalizer.class);

  /** Khóa dùng khi dữ liệu không phải object JSON (danh sách, chuỗi, số…). */
  public static final String VALUE_KEY = "value";

  private final ObjectMapper mapper;

  /** Tạo bộ chuẩn hóa dữ liệu nhật ký dùng ObjectMapper. */
  public AuditDataNormalizer(ObjectMapper mapper) {
    this.mapper = mapper;
  }

  /**
   * Dữ liệu dạng object JSON thuần. Giá trị không phải object được bọc trong {@code {"value": ...}};
   * không chuyển được (ví dụ entity có quan hệ lười) thì lưu chuỗi mô tả để không làm hỏng nghiệp vụ.
   */
  @SuppressWarnings("unchecked")
  public Map<String, Object> toMap(Object data) {
    if (data == null) return null;
    try {
      Object plain = mapper.convertValue(data, Object.class);
      if (plain instanceof Map<?, ?> map) return new LinkedHashMap<>((Map<String, Object>) map);
      var wrapped = new LinkedHashMap<String, Object>();
      wrapped.put(VALUE_KEY, plain);
      return wrapped;
    } catch (RuntimeException e) {
      LOGGER.warn("Cannot convert audit data {}: {}", data.getClass().getName(), e.getMessage());
      var fallback = new LinkedHashMap<String, Object>();
      fallback.put(VALUE_KEY, String.valueOf(data));
      return fallback;
    }
  }
}
