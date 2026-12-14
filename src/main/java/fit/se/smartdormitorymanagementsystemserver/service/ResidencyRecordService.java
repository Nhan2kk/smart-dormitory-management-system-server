package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordSummary;
import fit.se.smartdormitorymanagementsystemserver.dto.residency.ResidencyRecordResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.ResidencyRecordType;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.ResidencyRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.service.stayterm.StayTermFilterService;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Sổ cư trú: ghi nhận vào ở, chuyển phòng, trả phòng và tra cứu. */
@Service
public class ResidencyRecordService {
    private final SnapshotLocationResolver locations;

    private final EntityReferenceResolver references;
    private static final DateTimeFormatter CODE_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    /** Năm học nhập học bắt đầu từ tháng 8 (theo {@link StudentCohortResolver}). */
    private static final int ACADEMIC_YEAR_START_MONTH = 8;

    private final ResidencyRecordRepository residencyRecordRepository;
    private final StudentRepository studentRepository;
    private final RegistrationRepository registrationRepository;
    private final StayTermFilterService stayTermFilter;

    /** Tạo dịch vụ sổ cư trú. */
    public ResidencyRecordService(SnapshotLocationResolver locations, EntityReferenceResolver references,
            ResidencyRecordRepository residencyRecordRepository,
            StudentRepository studentRepository,
            RegistrationRepository registrationRepository,
            StayTermFilterService stayTermFilter) {
        this.locations = locations;
        this.stayTermFilter = stayTermFilter;
        this.references = references;
        this.residencyRecordRepository = residencyRecordRepository;
        this.studentRepository = studentRepository;
        this.registrationRepository = registrationRepository;
    }

    /**
     * Ngày kết thúc lưu trú dự kiến của một đăng ký. Đơn theo kỳ lưu trú: ngày kết thúc kỳ (chung cả đợt). Đơn cũ:
     * tính từ ngày thanh toán (chưa có thì ngày duyệt, rồi {@code fallback}) cộng thời hạn 6 tháng / 1 năm.
     */
    public static OffsetDateTime expectedEndOf(Registration registration, OffsetDateTime fallback) {
        if (registration.hasStayTerm()) {
            return registration.getStayEndDate().atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toOffsetDateTime();
        }
        OffsetDateTime start = registration.getPaidAt() != null ? registration.getPaidAt()
                : registration.getProcessedAt() != null ? registration.getProcessedAt()
                : fallback;
        if (start == null || registration.getPricingPeriod() == null) {
            return null;
        }
        return start.plusMonths(registration.getPricingPeriod().getMonths());
    }

    /** Năm học hiện tại theo giờ Việt Nam, dạng "2026-2027". */
    public static String currentSchoolYear() {
        return StudentCohortResolver.academicYearOf(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));
    }

    /** Lần ở hiện tại (hồ sơ mới nhất) của sinh viên: chuyển phòng/trả phòng giữ nguyên thời hạn đăng ký. */
    private void inheritStayPeriod(ResidencyRecord record, String studentId) {
        residencyRecordRepository.findFirstByStudent_IdOrderByEffectiveDateDesc(studentId).ifPresent(previous -> {
            record.setPricingPeriod(previous.getPricingPeriod());
            record.setExpectedEndDate(previous.getExpectedEndDate());
            record.setStayStartDate(previous.getStayStartDate());
            record.setMonthlyPrice(previous.getMonthlyPrice());
        });
    }

    /** Bản ghi cư trú hiện tại của sinh viên (mới nhất, chưa trả phòng). */
    @Transactional(readOnly = true)
    public Optional<ResidencyRecord> findCurrent(String studentId) {
        return residencyRecordRepository
                .findFirstByStudent_IdOrderByEffectiveDateDesc(studentId)
                .filter(record -> record.getRecordType() != ResidencyRecordType.CHECKOUT);
    }

    /** Cư trú hiện tại của sinh viên; không có thì 404. */
    @Transactional(readOnly = true)
    public ResidencyRecordResponse getCurrentOrThrow(String studentId) {
        return findCurrent(studentId)
                .map(record -> ResidencyRecordResponse.from(locations, record, studentNames(List.of(record)).get(record.studentId())))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Sinh viên chưa có nơi ở hiện tại"));
    }

    /** Ghi nhận sinh viên vào ở. */
    @Transactional
    public ResidencyRecord recordNewStay(
            String studentId, String registrationId, Building building, Floor floor, Room room, Bed bed) {
        ResidencyRecord record = new ResidencyRecord();
        record.setStudent(references.student(studentId));
        record.setRecordType(ResidencyRecordType.NEW);
        record.setBuilding(building);
        record.setFloor(floor);

        record.setBed(bed);
        record.setRegistration(references.registration(registrationId));
        if (registrationId != null) {
            registrationRepository.findById(registrationId).ifPresent(registration -> {
                record.setPricingPeriod(registration.getPricingPeriod());
                record.setExpectedEndDate(expectedEndOf(registration, OffsetDateTime.now(ZoneOffset.UTC)));
                record.setStayStartDate(registration.getStayStartDate());
                record.setMonthlyPrice(registration.getMonthlyPrice());
            });
        }
        applyStudentAndCode(record, studentId);
        return residencyRecordRepository.save(record);
    }

    /** Ghi nhận chuyển phòng (chỗ cũ và chỗ mới). */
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
        record.setStudent(references.student(studentId));
        record.setRecordType(ResidencyRecordType.ROOM_TRANSFER);
        record.setOldBuilding(oldBuilding);
        record.setOldFloor(oldFloor);

        record.setOldBed(oldBed);
        record.setBuilding(newBuilding);
        record.setFloor(newFloor);

        record.setBed(newBed);
        record.setRoomTransferRequest(references.roomTransferRequest(roomTransferRequestId));
        inheritStayPeriod(record, studentId);
        // Giá tháng đang áp dụng := giá phòng mới tại thời điểm chuyển; ngày hết hạn ở giữ nguyên.
        if (record.getMonthlyPrice() != null && newRoom != null && newRoom.getPrice() != null) {
            record.setMonthlyPrice(newRoom.getPrice());
        }
        applyStudentAndCode(record, studentId);
        return residencyRecordRepository.save(record);
    }

    /** Ghi nhận trả phòng kèm lý do. */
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
        record.setStudent(references.student(studentId));
        record.setRecordType(ResidencyRecordType.CHECKOUT);
        record.setBuilding(building);
        record.setFloor(floor);

        record.setBed(bed);
        record.setRoomCheckoutRequest(references.roomCheckoutRequest(roomCheckoutRequestId));
        record.setEndedReason(endedReason);
        inheritStayPeriod(record, studentId);
        applyStudentAndCode(record, studentId);
        return residencyRecordRepository.save(record);
    }

    /** Gán mã sinh viên và mã bản ghi mới. */
    private void applyStudentAndCode(ResidencyRecord record, String studentId) {
        studentRepository.findById(studentId).ifPresent(student -> record.setStudentCode(student.getStudentCode()));
        record.setCode(generateNextCode());
    }

    /** Mã bản ghi tiếp theo trong ngày (RSDyyyyMMdd + số thứ tự). */
    private String generateNextCode() {
        String prefix = "RSD" + OffsetDateTime.now(ZoneOffset.UTC).format(CODE_DATE_FORMAT);
        int nextSequence = residencyRecordRepository
                .findTopByCodeStartingWithOrderByCodeDesc(prefix)
                .map(last -> Integer.parseInt(last.getCode().substring(prefix.length())) + 1)
                .orElse(1);
        return prefix + String.format(Locale.ROOT, "%03d", nextSequence);
    }

    /** Danh sách cư trú theo sinh viên, từ khóa, loại; mọi niên khóa, mọi kỳ lưu trú. */
    @Transactional(readOnly = true)
    public PageResponse<ResidencyRecordResponse> getRecords(
            int page, int size, String studentId, String keyword, String recordTypeValue) {
        return getRecords(page, size, studentId, keyword, recordTypeValue, null, null, null, null);
    }

    /**
     * {@code schoolYear} là niên khóa (khóa nhập học của sinh viên) dạng "2023-2024", "all" hoặc bỏ trống =
     * mọi niên khóa. Khớp theo quy tắc {@link StudentCohortResolver#cohortOf(Student)}: ưu tiên
     * {@code enrollmentDate} thuộc [01/08/startYear, 31/07/(startYear+1)], nếu không có thì đối chiếu trường
     * {@code course}.
     */
    @Transactional(readOnly = true)
    public PageResponse<ResidencyRecordResponse> getRecords(
            int page,
            int size,
            String studentId,
            String keyword,
            String recordTypeValue,
            String schoolYear,
            String stayTermId,
            String sortBy,
            String sortDirection) {
        if (page < 0 || size < 1 || size > 100) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "page phải từ 0 và size phải nằm trong khoảng 1 đến 100");
        }
        var pageable = PageRequest.of(page, size, ListSort.resolve(sortBy, sortDirection, Map.of(
                "id", "code",
                "student", "studentCode",
                "type", "recordType",
                "location", "bed.room.code",
                "effectiveDate", "effectiveDate",
                "expectedEndDate", "expectedEndDate"), Sort.by(Sort.Direction.DESC, "effectiveDate")));
        Specification<ResidencyRecord> specification =
                filter(studentId, keyword, schoolYear, stayTermId).and(typeFilter(parseRecordType(recordTypeValue)));
        Page<ResidencyRecord> records = residencyRecordRepository.findAll(specification, pageable);
        locations.prefetch(records.getContent().stream().flatMap(record -> java.util.stream.Stream.of(
                record.getLocationSnapshot(), record.getOldLocationSnapshot())).toList());
        Map<String, String> names = studentNames(records.getContent());
        return PageResponse.from(
                records.map(record -> ResidencyRecordResponse.from(locations, record, names.get(record.studentId()))));
    }

    /**
     * Số hồ sơ theo từng loại với cùng bộ lọc sinh viên, từ khóa, niên khóa: dùng cho số đếm trên các tab
     * của màn danh sách, thay cho việc gọi tìm kiếm một lần cho mỗi loại.
     */
    @Transactional(readOnly = true)
    public ResidencyRecordSummary summarize(String studentId, String keyword, String schoolYear, String stayTermId) {
        Specification<ResidencyRecord> base = filter(studentId, keyword, schoolYear, stayTermId);
        long created = residencyRecordRepository.count(base.and(typeFilter(ResidencyRecordType.NEW)));
        long transferred = residencyRecordRepository.count(base.and(typeFilter(ResidencyRecordType.ROOM_TRANSFER)));
        long checkedOut = residencyRecordRepository.count(base.and(typeFilter(ResidencyRecordType.CHECKOUT)));
        return new ResidencyRecordSummary(created + transferred + checkedOut, created, transferred, checkedOut);
    }

    /**
     * Bộ lọc chung theo sinh viên, từ khóa, niên khóa và kỳ lưu trú (bỏ trống = không lọc). Kỳ lưu trú khớp theo
     * ngày hiệu lực của hồ sơ: các lần nhận phòng, chuyển phòng, trả phòng diễn ra trong kỳ.
     */
    private Specification<ResidencyRecord> filter(
            String studentId, String keyword, String schoolYear, String stayTermId) {
        Specification<ResidencyRecord> specification = (root, query, cb) -> cb.conjunction();
        if (studentId != null && !studentId.isBlank()) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("student").get("id"), studentId));
        }
        if (keyword != null && !keyword.isBlank()) {
            specification = specification.and(keywordFilter(keyword.trim().toLowerCase(Locale.ROOT)));
        }
        if (schoolYear != null && !schoolYear.isBlank() && !schoolYear.equalsIgnoreCase("all")) {
            Integer startYear = StudentCohortResolver.startYear(schoolYear);
            if (startYear == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Niên khóa không hợp lệ, định dạng đúng: 2025-2026");
            }
            specification = specification.and(cohortFilter(startYear));
        }
        var term = stayTermFilter.window(stayTermId);
        if (term.isPresent()) {
            specification = specification.and(term.get().containsDateTime("effectiveDate"));
        }
        return specification;
    }

    /** Lọc theo loại hồ sơ; null = mọi loại. */
    private static Specification<ResidencyRecord> typeFilter(ResidencyRecordType recordType) {
        return (root, query, cb) -> recordType == null ? cb.conjunction() : cb.equal(root.get("recordType"), recordType);
    }

    /** Lọc hồ sơ lưu trú theo niên khóa (năm học nhập học) của sinh viên. */
    private static Specification<ResidencyRecord> cohortFilter(int startYear) {
        LocalDate cohortStart = LocalDate.of(startYear, ACADEMIC_YEAR_START_MONTH, 1);
        LocalDate cohortEnd = cohortStart.plusYears(1);
        String normalizedCohort = startYear + "-" + (startYear + 1);
        String spacedCohort = startYear + " - " + (startYear + 1);
        return (root, query, cb) -> {
            Subquery<String> byCohort = query.subquery(String.class);
            Root<Student> student = byCohort.from(Student.class);
            byCohort.select(student.get("id"))
                    .where(cb.or(
                            cb.and(
                                    cb.greaterThanOrEqualTo(student.get("enrollmentDate"), cohortStart),
                                    cb.lessThan(student.get("enrollmentDate"), cohortEnd)),
                            cb.and(
                                    cb.isNull(student.get("enrollmentDate")),
                                    cb.or(
                                            cb.equal(cb.trim(student.get("course")), normalizedCohort),
                                            cb.equal(cb.trim(student.get("course")), spacedCohort)))));
            return root.get("student").get("id").in(byCohort);
        };
    }

    /** Từ khóa khớp mã sinh viên, họ tên (không phân biệt hoa thường) hoặc đúng ID sinh viên. */
    private static Specification<ResidencyRecord> keywordFilter(String keyword) {
        String pattern = "%" + keyword + "%";
        return (root, query, cb) -> {
            Subquery<String> byName = query.subquery(String.class);
            Root<Student> student = byName.from(Student.class);
            byName.select(student.get("id")).where(cb.like(cb.lower(student.get("fullName")), pattern));
            return cb.or(
                    cb.like(cb.lower(root.get("studentCode")), pattern),
                    cb.equal(root.get("student").get("id"), keyword),
                    root.get("student").get("id").in(byName));
        };
    }

    /** Họ tên sinh viên của các hồ sơ, tra một lần cho cả trang. */
    private Map<String, String> studentNames(List<ResidencyRecord> records) {
        Set<String> ids = records.stream().map(ResidencyRecord::studentId).collect(Collectors.toSet());
        Map<String, String> names = new HashMap<>();
        if (!ids.isEmpty()) {
            studentRepository.findAllById(ids).forEach(student -> names.put(student.getId(), student.getFullName()));
        }
        return names;
    }

    /** Loại bản ghi lọc; rỗng hoặc all thì không lọc, sai thì 400. */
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
