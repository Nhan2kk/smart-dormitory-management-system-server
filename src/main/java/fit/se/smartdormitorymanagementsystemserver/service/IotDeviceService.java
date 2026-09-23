package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotDeviceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotDeviceResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotDeviceSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.IotDeviceStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.IotDevice;
import fit.se.smartdormitorymanagementsystemserver.repository.IotDeviceRepository;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.criteria.Predicate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IotDeviceService {
    private final IotDeviceRepository iotDeviceRepository;

    public IotDeviceService(IotDeviceRepository iotDeviceRepository) {
        this.iotDeviceRepository = iotDeviceRepository;
    }

    @PostConstruct
    public void seedInitialDevicesIfEmpty() {
        if (iotDeviceRepository.count() == 0) {
            IotDevice dev1 = new IotDevice();
            dev1.setDeviceId("ESP32_IOT_01");
            dev1.setName("Bộ đo điện nước thông minh Phòng ROOM_01");
            dev1.setType("METER_HUB");
            dev1.setRoomCode("ROOM_01");
            dev1.setBuildingCode("A");
            dev1.setFloor(1);
            dev1.setIpAddress("192.168.1.150");
            dev1.setMacAddress("24:6F:28:B2:91:AA");
            dev1.setFirmwareVersion("v1.2.0-pzem-flow");
            dev1.setStatus(IotDeviceStatus.ONLINE);
            dev1.setRssi(-58);
            dev1.setNotes("Thiết bị đo công tơ PZEM004T + cảm biến dòng chảy YF-S201");
            dev1.setLastPingAt(OffsetDateTime.now(ZoneOffset.UTC));
            iotDeviceRepository.save(dev1);

            IotDevice dev2 = new IotDevice();
            dev2.setDeviceId("ESP32_IOT_02");
            dev2.setName("Bộ đo điện nước thông minh Phòng A205");
            dev2.setType("METER_HUB");
            dev2.setRoomCode("A205");
            dev2.setBuildingCode("A");
            dev2.setFloor(2);
            dev2.setIpAddress("192.168.1.151");
            dev2.setMacAddress("24:6F:28:B2:91:AB");
            dev2.setFirmwareVersion("v1.2.0-pzem-flow");
            dev2.setStatus(IotDeviceStatus.ONLINE);
            dev2.setRssi(-62);
            dev2.setNotes("Hoạt động ổn định tại tầng 2");
            dev2.setLastPingAt(OffsetDateTime.now(ZoneOffset.UTC));
            iotDeviceRepository.save(dev2);

            IotDevice dev3 = new IotDevice();
            dev3.setDeviceId("ESP32_IOT_03");
            dev3.setName("Bộ đo điện nước thông minh Phòng B102");
            dev3.setType("METER_HUB");
            dev3.setRoomCode("B102");
            dev3.setBuildingCode("B");
            dev3.setFloor(1);
            dev3.setIpAddress("192.168.1.152");
            dev3.setMacAddress("24:6F:28:B2:91:AC");
            dev3.setFirmwareVersion("v1.1.8");
            dev3.setStatus(IotDeviceStatus.OFFLINE);
            dev3.setRssi(-85);
            dev3.setNotes("Mất nguồn tạm thời cần kiểm tra");
            dev3.setLastPingAt(OffsetDateTime.now(ZoneOffset.UTC).minusHours(5));
            iotDeviceRepository.save(dev3);
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<IotDeviceResponse> getDevices(
            int page, int size, String keyword, String buildingCode, String statusStr) {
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
                spec, PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt")));

        return PageResponse.from(resultPage.map(this::toResponse));
    }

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

    @Transactional(readOnly = true)
    public IotDeviceResponse getDeviceById(String id) {
        IotDevice device = iotDeviceRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy thiết bị IoT"));
        return toResponse(device);
    }

    @Transactional
    public IotDeviceResponse createDevice(IotDeviceRequest request) {
        if (iotDeviceRepository.existsByDeviceId(request.getDeviceId().trim())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Mã thiết bị " + request.getDeviceId() + " đã tồn tại trên hệ thống");
        }

        IotDevice device = new IotDevice();
        device.setDeviceId(request.getDeviceId().trim());
        device.setName(request.getName().trim());
        device.setType(request.getType() != null ? request.getType() : "METER_HUB");
        device.setRoomId(request.getRoomId());
        device.setRoomCode(request.getRoomCode() != null ? request.getRoomCode().trim().toUpperCase() : null);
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
        device.setRoomId(request.getRoomId());
        device.setRoomCode(request.getRoomCode() != null ? request.getRoomCode().trim().toUpperCase() : null);
        device.setBuildingCode(request.getBuildingCode() != null ? request.getBuildingCode().trim().toUpperCase() : null);
        device.setFloor(request.getFloor());
        device.setIpAddress(request.getIpAddress());
        device.setMacAddress(request.getMacAddress());
        if (request.getFirmwareVersion() != null) device.setFirmwareVersion(request.getFirmwareVersion());
        if (request.getStatus() != null) device.setStatus(request.getStatus());
        device.setNotes(request.getNotes());

        return toResponse(iotDeviceRepository.save(device));
    }

    @Transactional
    public void deleteDevice(String id) {
        if (!iotDeviceRepository.existsById(id)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy thiết bị IoT");
        }
        iotDeviceRepository.deleteById(id);
    }

    @Transactional
    public IotDeviceResponse pingDevice(String deviceId) {
        IotDevice device = iotDeviceRepository.findByDeviceId(deviceId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy thiết bị với mã: " + deviceId));
        device.setLastPingAt(OffsetDateTime.now(ZoneOffset.UTC));
        device.setStatus(IotDeviceStatus.ONLINE);
        return toResponse(iotDeviceRepository.save(device));
    }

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

    private IotDeviceResponse toResponse(IotDevice device) {
        return IotDeviceResponse.builder()
                .id(device.getId())
                .deviceId(device.getDeviceId())
                .name(device.getName())
                .type(device.getType())
                .roomId(device.getRoomId())
                .roomCode(device.getRoomCode())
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
}
