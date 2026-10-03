package fit.se.smartdormitorymanagementsystemserver.dto.iot;

import java.time.OffsetDateTime;
import java.util.List;

public record IotRoomSnapshotResponse(OffsetDateTime asOf, List<RoomEntry> rooms) {
    public record RoomEntry(String roomCode, int capacity, String status, int occupantsCount,
            boolean hasAssignedDevice) {}
}
