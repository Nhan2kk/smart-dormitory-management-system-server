package fit.se.smartdormitorymanagementsystemserver.dto.roomtransfer;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record RoomTransferRequestCreateRequest(
        @NotBlank(message = "desiredBuildingId không được để trống") String desiredBuildingId,
        String desiredFloorId,
        @NotBlank(message = "desiredRoomId không được để trống") String desiredRoomId,
        @NotBlank(message = "desiredBedId không được để trống") String desiredBedId,
        @NotBlank(message = "reason không được để trống")
                @Size(max = 500, message = "reason tối đa 500 ký tự")
                String reason,
        List<String> attachmentIds,
        /** Sinh viên tick xác nhận sẽ thanh toán/nhận khoản chênh lệch tiền phòng — bắt buộc true khi chênh lệch khác 0. */
        Boolean priceDifferenceAcknowledged) {}
