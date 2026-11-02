package fit.se.smartdormitorymanagementsystemserver.dto.student;

import java.util.List;

/** Kết quả nhập: số dòng đã tạo và danh sách dòng bị bỏ qua kèm lý do. */
public record StudentImportResult(int total, int created, List<RowError> errors) {

    /** Lỗi của một dòng khi nhập sinh viên từ Excel. */
    public record RowError(int rowNumber, String studentCode, String message) {}
}
