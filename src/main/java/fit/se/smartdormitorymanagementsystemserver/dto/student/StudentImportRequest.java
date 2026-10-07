package fit.se.smartdormitorymanagementsystemserver.dto.student;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Danh sách sinh viên FE đã đọc từ file nhập; mỗi dòng được kiểm tra riêng ở service. */
public record StudentImportRequest(
        @NotEmpty(message = "Danh sách sinh viên không được để trống")
                @Size(max = 1000, message = "Mỗi lần nhập tối đa 1000 sinh viên")
                List<StudentImportRow> rows) {}
