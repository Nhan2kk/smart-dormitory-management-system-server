package fit.se.smartdormitorymanagementsystemserver.dto.registration;

import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** DTO cho luồng chọn giường realtime khi đăng ký KTX. */
public final class BedAvailabilityDtos {
    /** Lớp gom DTO, không tạo đối tượng. */
    private BedAvailabilityDtos() {}

    /** {@code renew}: client tự gia hạn lượt đang giữ (không tạo lượt mới khi lượt cũ đã hết). */
    public record BedHoldRequest(
            @NotBlank(message = "bedId không được để trống") String bedId, Boolean renew, String campaignId) {}

    /** {@code campaignId}: đợt đang đăng ký — đợt theo kỳ trả thêm giường đặt trước được. */
    public record BedAvailabilityRequest(String campaignId) {}

    /**
     * Giường sinh viên đang giữ tạm (chưa tạo đăng ký). {@code expiresAt}: hạn nếu ngừng gia hạn;
     * {@code holdDeadline}: mốc giữ tối đa kể từ lúc chọn, quá mốc thì tự nhả cho người khác.
     */
    public record BedHoldResponse(
            String bedId, String roomId, String floorId, String buildingId, OffsetDateTime expiresAt,
            OffsetDateTime holdDeadline) {}

    /**
     * Ảnh chụp số giường còn chọn được (đã trừ giường người khác đang giữ) theo phòng/tầng/tòa.
     * Phòng/tầng/tòa không có trong map nghĩa là đã hết chỗ. Số theo tòa đã lọc theo giới tính sinh viên.
     */
    public record BedAvailabilitySnapshot(
            List<String> heldBedIds,
            BedHoldResponse myHold,
            Map<String, Long> rooms,
            Map<String, Long> floors,
            Map<String, Long> buildings,
            OffsetDateTime at,
            /** Giường đang có người nhưng đặt trước được cho kỳ của đợt: [bedId → ngày trống "yyyy-MM-dd"]. */
            Map<String, LocalDate> preBookableBeds,
            /**
             * Kỳ của đợt có tầng đặt giới tính riêng: số giường theo tòa ({@code buildings}) đã tính theo giới tính
             * của kỳ, còn {@code buildingAvailable} trong sự kiện realtime vẫn theo giới tính hiện tại — client tải
             * lại ảnh chụp thay vì dùng số đó.
             */
            boolean termGenders) {}

    /**
     * Phát lên {@code /topic/registration/beds} mỗi khi một giường đổi trạng thái hoặc được giữ/nhả.
     * {@code status}: available | held | reserved | occupied | maintenance.
     * {@code buildingAvailable} có khóa all | male | female (giường trên tầng chung hoặc tầng đúng giới tính).
     */
    public record BedAvailabilityEvent(
            String bedId,
            String roomId,
            String floorId,
            String buildingId,
            String status,
            long roomAvailable,
            long floorAvailable,
            Map<String, Long> buildingAvailable,
            OffsetDateTime at) {}
}
