package fit.se.smartdormitorymanagementsystemserver.dto.roomcheckout;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Body của PUT /management/room-checkout-requests/{id}/accept — BQL tiếp nhận và chốt ngày kiểm tra phòng. */
public record RoomCheckoutAcceptRequest(
        @NotNull(message = "inspectionDate không được để trống") LocalDate inspectionDate,
        @Size(max = 500, message = "note tối đa 500 ký tự") String note) {}
