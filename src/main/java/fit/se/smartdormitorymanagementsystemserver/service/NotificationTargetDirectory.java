package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.notification.AudiencePreviewResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.AudienceRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotificationTargetOption;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotificationTargetResolveRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.notification.NotificationTargetSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationRecipientGroup;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Danh bạ đối tượng nhận thông báo cho màn soạn thông báo.
 *
 * <p>Chỉ cần quyền gửi thông báo: không phụ thuộc quyền xem sinh viên hay xem cơ sở vật chất, và chỉ
 * trả các trường cần để chọn (không lộ quyền hạn, email...). Tòa / tầng / phòng kèm số sinh viên
 * đang ở để người gửi biết trước thông báo đến bao nhiêu người.
 */
@Service
public class NotificationTargetDirectory {
    private static final int LIMIT = 50;
    private static final List<UserRole> STAFF_ROLES = List.of(UserRole.ADMIN, UserRole.EMPLOYEE);

    private final UserRepository userRepository;
    private final BuildingRepository buildingRepository;
    private final FloorRepository floorRepository;
    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;
    private final NotificationAudienceResolver audienceResolver;

    /** Tạo danh bạ đối tượng nhận thông báo. */
    public NotificationTargetDirectory(
            UserRepository userRepository,
            BuildingRepository buildingRepository,
            FloorRepository floorRepository,
            RoomRepository roomRepository,
            BedRepository bedRepository,
            NotificationAudienceResolver audienceResolver) {
        this.userRepository = userRepository;
        this.buildingRepository = buildingRepository;
        this.floorRepository = floorRepository;
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
        this.audienceResolver = audienceResolver;
    }

    /** Tìm đối tượng nhận (người, tòa, tầng, phòng) theo từ khóa, kèm số người ở. */
    @Transactional(readOnly = true)
    public List<NotificationTargetOption> search(NotificationTargetSearchRequest request) {
        String keyword = request.keyword() == null ? "" : request.keyword().trim().toLowerCase(Locale.ROOT);
        return switch (request.type()) {
            case USERS -> users(request.group(), keyword);
            case BUILDINGS -> buildings(keyword);
            case FLOORS -> floors(keyword);
            case ROOMS -> rooms(keyword);
            case ALL_STUDENTS, ALL_STAFF -> List.of();
        };
    }

    /** Nhãn hiển thị của các đối tượng nhận theo id (bỏ qua id không còn tồn tại hoặc tài khoản đã khóa). */
    @Transactional(readOnly = true)
    public List<NotificationTargetOption> resolve(NotificationTargetResolveRequest request) {
        List<String> ids = request.ids().stream().filter(id -> id != null && !id.isBlank()).distinct().toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        return switch (request.type()) {
            case USERS -> userRepository.findByIdInAndActiveTrue(ids).stream()
                    .filter(user -> user.getDeletedAt() == null)
                    .map(user -> new NotificationTargetOption(user.getId(), user.getFullName(), userDetail(user), null))
                    .toList();
            case BUILDINGS -> {
                Map<String, Long> residents = counts(bedRepository.countStudentsByBuilding(BedStatus.OCCUPIED));
                yield buildingRepository.findAllById(ids).stream()
                        .map(building -> new NotificationTargetOption(building.getId(), building.getName(), null,
                                residents.getOrDefault(building.getId(), 0L)))
                        .toList();
            }
            case FLOORS -> {
                Map<String, Long> residents = counts(bedRepository.countStudentsByFloor(BedStatus.OCCUPIED));
                yield floorRepository.findAllById(ids).stream()
                        .map(floor -> new NotificationTargetOption(floor.getId(), floor.getName(),
                                floor.getBuilding().getName(), residents.getOrDefault(floor.getId(), 0L)))
                        .toList();
            }
            case ROOMS -> {
                Map<String, Long> residents = counts(bedRepository.countStudentsByRoom(BedStatus.OCCUPIED));
                yield roomRepository.findAllById(ids).stream()
                        .map(room -> new NotificationTargetOption(room.getId(), room.getCode(),
                                room.getBuilding().getName() + " · " + room.getFloor().getName(),
                                residents.getOrDefault(room.getId(), 0L)))
                        .toList();
            }
            case ALL_STUDENTS, ALL_STAFF -> List.of();
        };
    }

    /** Số người sẽ nhận với phạm vi đã chọn, tách sinh viên / nhân viên. Không gửi gì. */
    @Transactional(readOnly = true)
    public AudiencePreviewResponse preview(AudienceRequest audience) {
        List<User> recipients = audienceResolver.resolveCandidates(audience);
        int students = (int) recipients.stream().filter(user -> user.getRole() == UserRole.STUDENT).count();
        return new AudiencePreviewResponse(recipients.size(), students, recipients.size() - students);
    }

    /** Tài khoản đang hoạt động thuộc nhóm (sinh viên/nhân viên) theo từ khóa. */
    private List<NotificationTargetOption> users(NotificationRecipientGroup group, String keyword) {
        List<UserRole> roles = group == NotificationRecipientGroup.STAFF ? STAFF_ROLES : List.of(UserRole.STUDENT);
        return userRepository.searchActiveByRoles(roles, keyword, PageRequest.of(0, LIMIT)).stream()
                .map(user -> new NotificationTargetOption(user.getId(), user.getFullName(), userDetail(user), null))
                .toList();
    }

    /** Thông tin phụ của người nhận: mã sinh viên, phòng hoặc tên đăng nhập. */
    private String userDetail(User user) {
        if (user instanceof Student student) {
            return Stream.of(student.getStudentCode(), student.getRoomNumber())
                    .filter(value -> value != null && !value.isBlank())
                    .reduce((left, right) -> left + " · " + right)
                    .orElse(user.getUsername());
        }
        return user.getUsername() + " · " + user.getRole().name();
    }

    /** Tòa nhà kèm số sinh viên đang ở. */
    private List<NotificationTargetOption> buildings(String keyword) {
        Map<String, Long> residents = counts(bedRepository.countStudentsByBuilding(BedStatus.OCCUPIED));
        return buildingRepository.findAll().stream()
                .filter(building -> matches(keyword, building.getName()))
                .sorted(Comparator.comparing(Building::getName))
                .limit(LIMIT)
                .map(building -> new NotificationTargetOption(
                        building.getId(), building.getName(), null, residents.getOrDefault(building.getId(), 0L)))
                .toList();
    }

    /** Tầng kèm số sinh viên đang ở. */
    private List<NotificationTargetOption> floors(String keyword) {
        Map<String, Long> residents = counts(bedRepository.countStudentsByFloor(BedStatus.OCCUPIED));
        return floorRepository.findAll().stream()
                .filter(floor -> matches(keyword, floor.getName(), floor.getBuilding().getName()))
                .sorted(Comparator.comparing((Floor floor) -> floor.getBuilding().getName())
                        .thenComparing(Floor::getName))
                .limit(LIMIT)
                .map(floor -> new NotificationTargetOption(
                        floor.getId(), floor.getName(), floor.getBuilding().getName(),
                        residents.getOrDefault(floor.getId(), 0L)))
                .toList();
    }

    /** Phòng kèm số sinh viên đang ở. */
    private List<NotificationTargetOption> rooms(String keyword) {
        Map<String, Long> residents = counts(bedRepository.countStudentsByRoom(BedStatus.OCCUPIED));
        return roomRepository.findAll().stream()
                .filter(room -> matches(keyword, room.getCode(), room.getBuilding().getName()))
                .sorted(Comparator.comparing(Room::getCode))
                .limit(LIMIT)
                .map(room -> new NotificationTargetOption(
                        room.getId(), room.getCode(),
                        room.getBuilding().getName() + " · " + room.getFloor().getName(),
                        residents.getOrDefault(room.getId(), 0L)))
                .toList();
    }

    /** Có giá trị nào chứa từ khóa (không phân biệt hoa thường). */
    private static boolean matches(String keyword, String... values) {
        if (keyword.isEmpty()) {
            return true;
        }
        for (String value : values) {
            if (value != null && value.toLowerCase(Locale.ROOT).contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    /** Số đếm theo id từ kết quả truy vấn nhóm. */
    private static Map<String, Long> counts(List<Object[]> rows) {
        Map<String, Long> result = new HashMap<>();
        for (Object[] row : rows) {
            result.put((String) row[0], ((Number) row[1]).longValue());
        }
        return result;
    }
}
