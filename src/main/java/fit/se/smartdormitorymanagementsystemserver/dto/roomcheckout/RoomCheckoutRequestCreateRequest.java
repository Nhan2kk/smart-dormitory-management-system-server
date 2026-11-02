package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/** Yêu cầu trả phòng của sinh viên (ngày dự kiến, lý do). */
public record RoomCheckoutRequestCreateRequest(
        @NotNull(message = "expectedCheckoutDate không được để trống") LocalDate expectedCheckoutDate,
        @NotNull(message = "preferredInspectionDate không được để trống") LocalDate preferredInspectionDate,
        @NotBlank(message = "reason không được để trống")
                @Size(max = 500, message = "reason tối đa 500 ký tự")
                String reason,
        @Size(max = 500, message = "studentNote tối đa 500 ký tự") String studentNote,
        List<String> attachmentIds) {}
