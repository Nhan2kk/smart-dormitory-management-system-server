package fit.se.smartdormitorymanagementsystemserver.models.converter;

import fit.se.smartdormitorymanagementsystemserver.enums.ViolationTarget;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * Lưu {@link ViolationTarget} dạng chuỗi. Dữ liệu cũ ghi "REPRESENTATIVE" (chỉ ghi lỗi trưởng phòng)
 * được đọc thành {@link ViolationTarget#REPORTED_MEMBERS}, nên hệ thống vẫn chạy khi chưa chạy
 * migration.
 */
@Converter
public class ViolationTargetConverter implements AttributeConverter<ViolationTarget, String> {
  @Override
  public String convertToDatabaseColumn(ViolationTarget value) {
    return value == null ? null : value.name();
  }

  @Override
  public ViolationTarget convertToEntityAttribute(String value) {
    if (value == null || value.isBlank()) return null;
    if ("REPRESENTATIVE".equals(value)) return ViolationTarget.REPORTED_MEMBERS;
    return ViolationTarget.valueOf(value);
  }
}
