package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.notification.AudienceRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Xác định danh sách người nhận của một thông báo.
 *
 * <p>Gửi theo tòa / tầng / phòng là gửi cho sinh viên <b>đang ở</b> đó, lấy từ giường đang có người
 * (trạng thái {@code OCCUPIED}, có {@code studentId}). Giường được cập nhật ở mọi nghiệp vụ nhận
 * phòng, chuyển phòng, trả phòng nên luôn đúng hiện trạng, khác với các cột tòa/tầng trong hồ sơ
 * sinh viên vốn không được cập nhật theo.
 */
@Service
public class NotificationAudienceResolver {
    private static final Logger log = LoggerFactory.getLogger(NotificationAudienceResolver.class);
    private static final List<UserRole> STAFF_ROLES = List.of(UserRole.ADMIN, UserRole.EMPLOYEE);

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final BuildingRepository buildingRepository;
    private final FloorRepository floorRepository;
    private final RoomRepository roomRepository;
    private final BedRepository bedRepository;

    /** Tạo bộ xác định người nhận thông báo theo đối tượng. */
    public NotificationAudienceResolver(
            UserRepository userRepository,
            StudentRepository studentRepository,
            BuildingRepository buildingRepository,
            FloorRepository floorRepository,
            RoomRepository roomRepository,
            BedRepository bedRepository) {
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.buildingRepository = buildingRepository;
        this.floorRepository = floorRepository;
        this.roomRepository = roomRepository;
        this.bedRepository = bedRepository;
    }

    /** Người nhận hợp lệ (tài khoản đang hoạt động, không trùng); báo lỗi nếu không còn ai. */
    @Transactional(readOnly = true)
    public List<User> resolve(AudienceRequest audience) {
        List<User> recipients = resolveCandidates(audience);
        if (recipients.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Phạm vi đã chọn không có người nhận hợp lệ");
        }
        return recipients;
    }

    /** Như {@link #resolve} nhưng trả danh sách rỗng thay vì báo lỗi (dùng để xem trước số người nhận). */
    @Transactional(readOnly = true)
    public List<User> resolveCandidates(AudienceRequest audience) {
        List<String> targetIds = normalizeIds(audience.targetIds());
        Collection<? extends User> resolved = switch (audience.type()) {
            case ALL_STUDENTS -> studentRepository.findAll();
            case ALL_STAFF -> userRepository.findByRoleInAndActiveTrue(STAFF_ROLES);
            case USERS -> resolveUsers(targetIds);
            case BUILDINGS -> resolveBuildings(targetIds);
            case FLOORS -> resolveFloors(targetIds);
            case ROOMS -> resolveRooms(targetIds);
        };

        Map<String, User> uniqueActiveUsers = new LinkedHashMap<>();
        resolved.stream()
                .filter(User::isActive)
                .filter(user -> user.getDeletedAt() == null)
                .forEach(user -> uniqueActiveUsers.put(user.getId(), user));
        return List.copyOf(uniqueActiveUsers.values());
    }

    /** Người nhận theo danh sách id đã chốt; thiếu người thì báo lỗi. */
    @Transactional(readOnly = true)
    public List<User> resolveSnapshot(List<String> recipientIds) {
        List<User> users = userRepository.findAllById(recipientIds);
        if (users.size() != recipientIds.size()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Không thể khôi phục đầy đủ danh sách người nhận đã chốt");
        }
        Map<String, User> ordered = new LinkedHashMap<>();
        users.forEach(user -> ordered.put(user.getId(), user));
        return recipientIds.stream().map(ordered::get).toList();
    }

    /** Tài khoản đang hoạt động theo id; id không tồn tại thì 400. */
    private List<User> resolveUsers(List<String> ids) {
        requireTargets(ids);
        List<User> users = userRepository.findByIdInAndActiveTrue(ids);
        if (users.size() != ids.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Danh sách người nhận chứa tài khoản không tồn tại hoặc bị khóa");
        }
        return users;
    }

    /** Sinh viên đang ở các tòa cho trước. */
    private List<? extends User> resolveBuildings(List<String> ids) {
        requireTargets(ids);
        if (buildingRepository.findAllById(ids).size() != ids.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Danh sách tòa nhà không hợp lệ");
        }
        return residents(bedRepository.findStudentIdsInBuildings(BedStatus.OCCUPIED, ids), "building", ids);
    }

    /** Sinh viên đang ở các tầng cho trước. */
    private List<? extends User> resolveFloors(List<String> ids) {
        requireTargets(ids);
        if (floorRepository.findAllById(ids).size() != ids.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Danh sách tầng không hợp lệ");
        }
        return residents(bedRepository.findStudentIdsOnFloors(BedStatus.OCCUPIED, ids), "floor", ids);
    }

    /** Sinh viên đang ở các phòng cho trước. */
    private List<? extends User> resolveRooms(List<String> ids) {
        requireTargets(ids);
        if (roomRepository.findAllById(ids).size() != ids.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Danh sách phòng không hợp lệ");
        }
        return residents(bedRepository.findStudentIdsInRooms(BedStatus.OCCUPIED, ids), "room", ids);
    }

    /** Sinh viên đang hoạt động theo id; không có ai thì ghi cảnh báo. */
    private List<? extends User> residents(List<String> studentIds, String scope, List<String> targetIds) {
        if (studentIds.isEmpty()) {
            log.warn("No residents matched {} audience {}", scope, targetIds);
            return List.of();
        }
        return studentRepository.findAllById(studentIds);
    }

    /** Danh sách id đã cắt khoảng trắng, bỏ rỗng và trùng. */
    private List<String> normalizeIds(List<String> ids) {
        if (ids == null) {
            return List.of();
        }
        return ids.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .distinct()
                .toList();
    }

    /** Phạm vi theo đối tượng cụ thể phải có ít nhất một id. */
    private void requireTargets(List<String> ids) {
        if (ids.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Phạm vi này yêu cầu ít nhất một mã đối tượng");
        }
    }
}
