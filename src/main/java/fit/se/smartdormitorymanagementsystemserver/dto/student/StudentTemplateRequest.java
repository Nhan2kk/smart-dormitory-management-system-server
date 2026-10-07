package fit.se.smartdormitorymanagementsystemserver.dto.student;

import jakarta.validation.constraints.Pattern;

/** Yêu cầu tải file mẫu nhập; {@code accentColor} là màu sidebar để tô tiêu đề. */
public record StudentTemplateRequest(
        @Pattern(regexp = "^(#[0-9a-fA-F]{6})?$", message = "Màu không hợp lệ") String accentColor) {}
