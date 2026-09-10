package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.ResidencyRecordType;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.repository.ResidencyRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ResidencyRecordService {
    private static final DateTimeFormatter CODE_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final ResidencyRecordRepository residencyRecordRepository;
    private final StudentRepository studentRepository;

    public ResidencyRecordService(
            ResidencyRecordRepository residencyRecordRepository, StudentRepository studentRepository) {
        this.residencyRecordRepository = residencyRecordRepository;
        this.studentRepository = studentRepository;
    }

    @Transactional(readOnly = true)
    public Optional<ResidencyRecord> findCurrent(String studentId) {
        return residencyRecordRepository
                .findFirstByStudentIdOrderByEffectiveDateDesc(studentId)
                .filter(record -> record.getRecordType() != ResidencyRecordType.CHECKOUT);
    }

    @Transactional(readOnly = true)
    public ResidencyRecordResponse getCurrentOrThrow(String studentId) {
        return findCurrent(studentId)
                .map(ResidencyRecordResponse::from)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Sinh viên chưa có nơi ở hiện tại"));
    }

    @Transactional
    public ResidencyRecord recordNewStay(
            String studentId, String registrationId, Building building, Floor floor, Room room, Bed bed) {
        ResidencyRecord record = new ResidencyRecord();
        record.setStudentId(studentId);
        record.setRecordType(ResidencyRecordType.NEW);
        record.setBuilding(building);
        record.setFloor(floor);
        record.setRoom(room);
        record.setBed(bed);
        record.setRegistrationId(registrationId);
        applyStudentAndCode(record, studentId);
        return residencyRecordRepository.save(record);
    }

    @Transactional
    public ResidencyRecord recordRoomTransfer(
            String studentId,
            String roomTransferRequestId,
            Building oldBuilding,
            Floor oldFloor,
            Room oldRoom,
            Bed oldBed,
            Building newBuilding,
            Floor newFloor,
            Room newRoom,
            Bed newBed) {
        ResidencyRecord record = new ResidencyRecord();
        record.setStudentId(studentId);
        record.setRecordType(ResidencyRecordType.ROOM_TRANSFER);
        record.setOldBuilding(oldBuilding);
        record.setOldFloor(oldFloor);
        record.setOldRoom(oldRoom);
        record.setOldBed(oldBed);
        record.setBuilding(newBuilding);
        record.setFloor(newFloor);
        record.setRoom(newRoom);
        record.setBed(newBed);
        record.setRoomTransferRequestId(roomTransferRequestId);
        applyStudentAndCode(record, studentId);
        return residencyRecordRepository.save(record);
    }

    @Transactional
    public ResidencyRecord recordCheckout(
            String studentId,
            String roomCheckoutRequestId,
            Building building,
            Floor floor,
            Room room,
            Bed bed,
            String endedReason) {
        ResidencyRecord record = new ResidencyRecord();
        record.setStudentId(studentId);
        record.setRecordType(ResidencyRecordType.CHECKOUT);
        record.setBuilding(building);
        record.setFloor(floor);
        record.setRoom(room);
        record.setBed(bed);
        record.setRoomCheckoutRequestId(roomCheckoutRequestId);
        record.setEndedReason(endedReason);
        applyStudentAndCode(record, studentId);
        return residencyRecordRepository.save(record);
    }

    private void applyStudentAndCode(ResidencyRecord record, String studentId) {
        studentRepository.findById(studentId).ifPresent(student -> record.setStudentCode(student.getStudentCode()));
        record.setCode(generateNextCode());
    }

    private String generateNextCode() {
        String prefix = "RSD" + OffsetDateTime.now(ZoneOffset.UTC).format(CODE_DATE_FORMAT);
        int nextSequence = residencyRecordRepository
                .findTopByCodeStartingWithOrderByCodeDesc(prefix)
                .map(last -> Integer.parseInt(last.getCode().substring(prefix.length())) + 1)
                .orElse(1);
        return prefix + String.format(Locale.ROOT, "%03d", nextSequence);
    }

    @Transactional(readOnly = true)
    public PageResponse<ResidencyRecordResponse> getRecords(
            int page, int size, String studentId, String recordTypeValue) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
        ResidencyRecordType recordType = parseRecordType(recordTypeValue);
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "effectiveDate"));
        Specification<ResidencyRecord> specification = (root, query, cb) -> cb.conjunction();
        if (studentId != null && !studentId.isBlank()) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("studentId"), studentId));
        }
        if (recordType != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("recordType"), recordType));
        }
        return PageResponse.from(
                residencyRecordRepository.findAll(specification, pageable).map(ResidencyRecordResponse::from));
    }

    private ResidencyRecordType parseRecordType(String value) {
        if (value == null || value.isBlank() || value.equalsIgnoreCase("all")) {
            return null;
        }
        try {
            return ResidencyRecordType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Loại hồ sơ lưu trú không hợp lệ");
        }
    }
}
