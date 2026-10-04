package fit.se.smartdormitorymanagementsystemserver.dto.checkin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CheckInRoomTransferCreateRequest(
        @NotBlank(message = "desiredBuildingId không được để trống") String desiredBuildingId,
        String desiredFloorId,
        @NotBlank(message = "desiredRoomId không được để trống") String desiredRoomId,
        @NotBlank(message = "desiredBedId không được để trống") String desiredBedId,
        @NotBlank(message = "reason không được để trống")
                @Size(max = 500, message = "reason tối đa 500 ký tự")
                String reason,
        /** Sinh viên tick xác nhận sẽ thanh toán/nhận khoản chênh lệch tiền phòng — bắt buộc true khi chênh lệch khác 0. */
        Boolean priceDifferenceAcknowledged) {}
