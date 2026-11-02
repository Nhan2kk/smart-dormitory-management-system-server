package fit.se.smartdormitorymanagementsystemserver.dto.checkin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Yêu cầu chuyển phòng tạo ngay lúc nhận phòng. */
public record CheckInRoomTransferCreateRequest(
        @NotBlank(message = "desiredBuildingId không được để trống") String desiredBuildingId,
        String desiredFloorId,
        @NotBlank(message = "desiredRoomId không được để trống") String desiredRoomId,
        @NotBlank(message = "desiredBedId không được để trống") String desiredBedId,
        @NotBlank(message = "reason không được để trống")
                @Size(max = 500, message = "reason tối đa 500 ký tự")
                String reason,
        /** Sinh viên tick xác nhận sẽ thanh toán/nhận khoản chênh lệch tiền phòng — bắt buộc true khi chênh lệch khác 0. */
        Boolean priceDifferenceAcknowledged,
        /** Ngày sinh viên đề xuất BQL kiểm tra tài sản phòng đang nhận (đối chiếu các sự cố đã báo) — từ hôm nay trở đi. */
        @NotNull(message = "preferredInspectionDate không được để trống") LocalDate preferredInspectionDate) {}
