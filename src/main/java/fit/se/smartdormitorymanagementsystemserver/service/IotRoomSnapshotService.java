package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotRoomSnapshotResponse;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.repository.IotDeviceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.ResidencyRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IotRoomSnapshotService {
    private final RoomRepository rooms;
    private final ResidencyRecordRepository residencies;
    private final IotDeviceRepository devices;

    public IotRoomSnapshotService(RoomRepository rooms, ResidencyRecordRepository residencies,
            IotDeviceRepository devices) {
        this.rooms = rooms;
        this.residencies = residencies;
        this.devices = devices;
    }

    @Transactional(readOnly = true)
    public IotRoomSnapshotResponse snapshot() {
        Set<String> assignedRooms = devices.findAll().stream()
                .filter(device -> device.isPhysicalInstalled())
                .map(device -> device.getRoomCode() == null ? "" : device.getRoomCode().toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
        var entries = rooms.findAll().stream()
                .sorted(Comparator.comparing(Room::getCode))
                .map(room -> new IotRoomSnapshotResponse.RoomEntry(
                        room.getCode(), room.getCapacity(), room.getStatus().name(),
                        residencies.findActiveStudentIdsByRoomCode(room.getCode()).size(),
                        assignedRooms.contains(room.getCode().toUpperCase(Locale.ROOT))))
                .toList();
        return new IotRoomSnapshotResponse(OffsetDateTime.now(ZoneOffset.UTC), entries);
    }
}
