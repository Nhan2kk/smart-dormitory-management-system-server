package fit.se.smartdormitorymanagementsystemserver.dto.iot;

import java.time.OffsetDateTime;
import java.util.List;

/** Ảnh chụp số người ở của các phòng gửi IoT Service. */
public record IotRoomSnapshotResponse(OffsetDateTime asOf, List<RoomEntry> rooms) {
    /** Một phòng trong ảnh chụp: sức chứa, trạng thái, số người ở, có thiết bị không. */
    public record RoomEntry(String roomCode, int capacity, String status, int occupantsCount,
            boolean hasAssignedDevice) {}
}
