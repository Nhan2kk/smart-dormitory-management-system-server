package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotDeviceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotDeviceResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotDeviceSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotRoomSnapshotResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.IotDeviceStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.IotDevice;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.repository.IotDeviceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.ResidencyRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.criteria.Predicate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Quản lý thiết bị IoT và ảnh chụp số người ở của các phòng cho IoT Service. */
@Service
public class IotDeviceService {
    private final EntityReferenceResolver references;
    private final IotDeviceRepository iotDeviceRepository;

    private final RoomRepository roomRepository;
    private final ResidencyRecordRepository residencyRecordRepository;

    /** Tạo dịch vụ thiết bị IoT. */
    public IotDeviceService(EntityReferenceResolver references, IotDeviceRepository iotDeviceRepository,
            RoomRepository roomRepository, ResidencyRecordRepository residencyRecordRepository) {
        this.references = references;
        this.iotDeviceRepository = iotDeviceRepository;
        this.roomRepository = roomRepository;
        this.residencyRecordRepository = residencyRecordRepository;
    }

    /** Add missing default devices without overwriting registered device configuration. */
    @PostConstruct
    public void seedInitialDevicesIfEmpty() {
        // Cấu hình gắn thiết bị ESP IoT cho toàn bộ 30 phòng KTX
        String[][] roomDefs = {
            // Tòa A (12 phòng)
            {"A101", "A", "1", "REAL"}, // ESP32 phần cứng thật
            {"A102", "A", "1", "ONLINE"},
            {"A103", "A", "1", "ONLINE"},
            {"A104", "A", "1", "ONLINE"},
            {"A201", "A", "2", "ONLINE"},
            {"A202", "A", "2", "OFFLINE"}, // Tạm ngắt kết nối do bảo trì điện
            {"A203", "A", "2", "ONLINE"},
            {"A204", "A", "2", "ONLINE"},
            {"A205", "A", "2", "WARNING"}, // Demo cảnh báo bất thường rò rỉ nước
            {"A301", "A", "3", "ONLINE"},
            {"A302", "A", "3", "ONLINE"},
            {"A303", "A", "3", "ONLINE"},

            // Tòa B (10 phòng)
            {"B101", "B", "1", "ONLINE"},
            {"B102", "B", "1", "ONLINE"},
            {"B103", "B", "1", "ONLINE"},
            {"B104", "B", "1", "ONLINE"},
            {"B201", "B", "2", "ONLINE"},
            {"B202", "B", "2", "ONLINE"},
            {"B203", "B", "2", "ONLINE"},
            {"B204", "B", "2", "OFFLINE"}, // Tạm ngắt kết nối do bảo trì nước
            {"B301", "B", "3", "ONLINE"},
            {"B302", "B", "3", "ONLINE"},

            // Tòa C (8 phòng)
            {"C101", "C", "1", "ONLINE"},
            {"C102", "C", "1", "ONLINE"},
            {"C201", "C", "2", "ONLINE"},
            {"C202", "C", "2", "ONLINE"},
            {"C203", "C", "2", "ONLINE"},
            {"C301", "C", "3", "ONLINE"},
            {"C302", "C", "3", "ONLINE"},
            {"C303", "C", "3", "ONLINE"}
        };

        for (int i = 0; i < roomDefs.length; i++) {
            String roomCode = roomDefs[i][0];
            String buildingCode = roomDefs[i][1];
            int floor = Integer.parseInt(roomDefs[i][2]);
            String mode = roomDefs[i][3];

            String deviceId = String.format("ESP32_IOT_%02d", i + 1);
            IotDevice existing = iotDeviceRepository.findByDeviceId(deviceId).orElse(null);
            if (existing != null) {
                if (existing.getRoom() == null && existing.getRoomCode() != null) {
                    roomRepository.findByCodeIgnoreCase(existing.getRoomCode()).ifPresent(room -> {
                        existing.setRoom(room);
                        iotDeviceRepository.save(existing);
                    });
                }
                continue;
            }
            IotDevice dev = new IotDevice();
            dev.setDeviceId(deviceId);
            dev.setName("Bộ đo điện nước thông minh P." + roomCode);
            dev.setType("ENERGY_WATER_METER");
            dev.setRoomCode(roomCode);
            dev.setRoom(roomRepository.findByCodeIgnoreCase(roomCode).orElse(null));
            dev.setPhysicalInstalled("REAL".equals(mode) || dev.isPhysicalInstalled());
            dev.setBuildingCode(buildingCode);
            dev.setFloor(floor);
            dev.setFirmwareVersion("v1.2.0-pzem-flow");

            if ("REAL".equals(mode)) {
                dev.setStatus(IotDeviceStatus.ONLINE);
                dev.setNotes("Thiết bị PHẦN CỨNG THẬT ESP32 + PZEM-004T + YF-S201 gắn tại phòng " + roomCode);
            } else if ("OFFLINE".equals(mode)) {
                dev.setStatus(IotDeviceStatus.OFFLINE);
                dev.setNotes("Thiết bị tạm ngắt kết nối do phòng đang bảo trì kỹ thuật");
            } else if ("WARNING".equals(mode)) {
                dev.setStatus(IotDeviceStatus.WARNING);
                dev.setNotes("Thiết bị ghi nhận cảnh báo bất thường rò rỉ nước đêm");
            } else {
                dev.setStatus(IotDeviceStatus.ONLINE);
                dev.setNotes("Module công tơ điện nước thông minh IoT phòng " + roomCode);
            }

            if (dev.getIpAddress() == null || dev.getIpAddress().isBlank()) {
                dev.setIpAddress("192.168.1." + (150 + i));
            }
            if (dev.getMacAddress() == null || dev.getMacAddress().isBlank()) {
                dev.setMacAddress(String.format("24:6F:28:B2:%02X:%02X", (i + 1) / 256, (i + 1) % 256));
            }
            dev.setLastPingAt(OffsetDateTime.now(ZoneOffset.UTC));
            iotDeviceRepository.save(dev);
        }
    }

    /** Danh sách thiết bị theo từ khóa, tòa, trạng thái; phân trang (tối đa 500). */
    @Transactional(readOnly = true)
    public PageResponse<IotDeviceResponse> getDevices(
            int page,
            int size,
            String keyword,
            String buildingCode,
            String statusStr,
            String sortBy,
            String sortDirection) {
        int safePage = Math.max(0, page);
        int safeSize = size <= 0 ? 10 : Math.min(size, 500);

        IotDeviceStatus status = null;
        if (statusStr != null && !statusStr.isBlank() && !"all".equalsIgnoreCase(statusStr)) {
            try {
                status = IotDeviceStatus.valueOf(statusStr.toUpperCase());
            } catch (IllegalArgumentException ignored) {}
        }

        Specification<IotDevice> spec = buildSpecification(keyword, buildingCode, status);
        Page<IotDevice> resultPage = iotDeviceRepository.findAll(
                spec, PageRequest.of(safePage, safeSize, ListSort.resolve(sortBy, sortDirection, Map.of(
                        "deviceId", "deviceId",
                        "name", "name",
                        "room", "roomCode",
                        "network", "ipAddress",
                        "status", "status",
                        "lastPing", "lastPingAt"), Sort.by(Sort.Direction.DESC, "createdAt"))));

        return PageResponse.from(resultPage.map(this::toResponse));
    }

    /** Số thiết bị theo trạng thái. */
    @Transactional(readOnly = true)
    public IotDeviceSummaryResponse getSummary() {
        long total = iotDeviceRepository.count();
        long online = iotDeviceRepository.countByStatus(IotDeviceStatus.ONLINE);
        long offline = iotDeviceRepository.countByStatus(IotDeviceStatus.OFFLINE);
        long warning = iotDeviceRepository.countByStatus(IotDeviceStatus.WARNING);

        return IotDeviceSummaryResponse.builder()
                .totalDevices(total)
                .onlineDevices(online)
                .offlineDevices(offline)
                .warningDevices(warning)
                .build();
    }

    /** Chi tiết thiết bị; không thấy thì 404. */
    @Transactional(readOnly = true)
    public IotDeviceResponse getDeviceById(String id) {
        IotDevice device = iotDeviceRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy thiết bị IoT"));
        return toResponse(device);
    }

    /** Đăng ký thiết bị (mã không trùng) và gán phòng. */
    @Transactional
    public IotDeviceResponse createDevice(IotDeviceRequest request) {
        if (iotDeviceRepository.existsByDeviceId(request.getDeviceId().trim())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mã thiết bị " + request.getDeviceId() + " đã tồn tại trên hệ thống");
        }

        IotDevice device = new IotDevice();
        device.setDeviceId(request.getDeviceId().trim());
        device.setName(request.getName().trim());
        device.setType(request.getType() != null ? request.getType() : "METER_HUB");
        device.setRoom(references.room(request.getRoomId()));
        device.setRoomCode(request.getRoomCode() != null ? request.getRoomCode().trim().toUpperCase() : null);
        device.setPhysicalInstalled(Boolean.TRUE.equals(request.getPhysicalInstalled()));
        device.setBuildingCode(request.getBuildingCode() != null ? request.getBuildingCode().trim().toUpperCase() : null);
        device.setFloor(request.getFloor());
        device.setIpAddress(request.getIpAddress());
        device.setMacAddress(request.getMacAddress());
        device.setFirmwareVersion(request.getFirmwareVersion() != null ? request.getFirmwareVersion() : "v1.2.0");
        device.setStatus(request.getStatus() != null ? request.getStatus() : IotDeviceStatus.ONLINE);
        device.setNotes(request.getNotes());
        device.setLastPingAt(OffsetDateTime.now(ZoneOffset.UTC));

        return toResponse(iotDeviceRepository.save(device));
    }

    /** Cập nhật thiết bị và phòng gán. */
    @Transactional
    public IotDeviceResponse updateDevice(String id, IotDeviceRequest request) {
        IotDevice device = iotDeviceRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy thiết bị IoT"));

        if (iotDeviceRepository.existsByDeviceIdAndIdNot(request.getDeviceId().trim(), id)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mã thiết bị " + request.getDeviceId() + " đã được sử dụng bởi thiết bị khác");
        }

        device.setDeviceId(request.getDeviceId().trim());
        device.setName(request.getName().trim());
        if (request.getType() != null) device.setType(request.getType());
        device.setRoom(references.room(request.getRoomId()));
        device.setRoomCode(request.getRoomCode() != null ? request.getRoomCode().trim().toUpperCase() : null);
        if (request.getPhysicalInstalled() != null) {
            device.setPhysicalInstalled(request.getPhysicalInstalled());
        }
        device.setBuildingCode(request.getBuildingCode() != null ? request.getBuildingCode().trim().toUpperCase() : null);
        device.setFloor(request.getFloor());
        device.setIpAddress(request.getIpAddress());
        device.setMacAddress(request.getMacAddress());
        if (request.getFirmwareVersion() != null) device.setFirmwareVersion(request.getFirmwareVersion());
        if (request.getStatus() != null) device.setStatus(request.getStatus());
        device.setNotes(request.getNotes());

        return toResponse(iotDeviceRepository.save(device));
    }

    /** Xóa thiết bị; không thấy thì 404. */
    @Transactional
    public void deleteDevice(String id) {
        if (!iotDeviceRepository.existsById(id)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy thiết bị IoT");
        }
        iotDeviceRepository.deleteById(id);
    }

    /** Đánh dấu thiết bị vừa liên lạc: ONLINE và cập nhật lần ping. */
    @Transactional
    public IotDeviceResponse pingDevice(String deviceId) {
        IotDevice device = iotDeviceRepository.findByDeviceId(deviceId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy thiết bị với mã: " + deviceId));
        device.setLastPingAt(OffsetDateTime.now(ZoneOffset.UTC));
        device.setStatus(IotDeviceStatus.ONLINE);
        return toResponse(iotDeviceRepository.save(device));
    }

    /** Điều kiện tìm thiết bị theo từ khóa, tòa, trạng thái. */
    private Specification<IotDevice> buildSpecification(
            String keyword, String buildingCode, IotDeviceStatus status) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("deviceId")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("roomCode")), pattern)
                ));
            }

            if (buildingCode != null && !buildingCode.isBlank() && !"all".equalsIgnoreCase(buildingCode)) {
                predicates.add(cb.equal(cb.upper(root.get("buildingCode")), buildingCode.trim().toUpperCase()));
            }

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** Thiết bị trả về. */
    private IotDeviceResponse toResponse(IotDevice device) {
        return IotDeviceResponse.builder()
                .id(device.getId())
                .deviceId(device.getDeviceId())
                .name(device.getName())
                .type(device.getType())
                .roomId(device.roomId())
                .roomCode(device.getRoomCode())
                .physicalInstalled(device.isPhysicalInstalled())
                .buildingCode(device.getBuildingCode())
                .floor(device.getFloor())
                .ipAddress(device.getIpAddress())
                .macAddress(device.getMacAddress())
                .firmwareVersion(device.getFirmwareVersion())
                .status(device.getStatus())
                .lastPingAt(device.getLastPingAt())
                .rssi(device.getRssi())
                .notes(device.getNotes())
                .createdAt(device.getCreatedAt())
                .updatedAt(device.getUpdatedAt())
                .build();
    }

    /** Ảnh chụp các phòng: sức chứa, trạng thái, số người đang ở và có thiết bị thật hay không. */
    @Transactional(readOnly = true)
    public IotRoomSnapshotResponse snapshot() {
        Set<String> assignedRooms = iotDeviceRepository.findAll().stream()
                .filter(device -> device.isPhysicalInstalled())
                .map(device -> device.getRoomCode() == null ? "" : device.getRoomCode().toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
        var entries = roomRepository.findAll().stream()
                .sorted(Comparator.comparing(Room::getCode))
                .map(room -> new IotRoomSnapshotResponse.RoomEntry(
                        room.getCode(), room.getCapacity(), room.getStatus().name(),
                        residencyRecordRepository.findActiveStudentIdsByRoomCode(room.getCode()).size(),
                        assignedRooms.contains(room.getCode().toUpperCase(Locale.ROOT))))
                .toList();
        return new IotRoomSnapshotResponse(OffsetDateTime.now(ZoneOffset.UTC), entries);
    }
}
