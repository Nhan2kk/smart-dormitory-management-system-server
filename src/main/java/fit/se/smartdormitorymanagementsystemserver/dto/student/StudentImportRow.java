package fit.se.smartdormitorymanagementsystemserver.dto.student;

/** Một dòng sinh viên FE đọc từ file Excel; {@code rowNumber} là số dòng trong file để báo lỗi. */
public record StudentImportRow(int rowNumber, StudentCreateRequest student) {}
