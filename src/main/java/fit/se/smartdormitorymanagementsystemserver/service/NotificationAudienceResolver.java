package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.notification.AudienceRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class NotificationAudienceResolver {
    private static final Logger log = LoggerFactory.getLogger(NotificationAudienceResolver.class);
    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\d+");

    private final UserRepository userRepository;
    private final StudentRepository studentRepository;
    private final BuildingRepository buildingRepository;
    private final FloorRepository floorRepository;
    private final RoomRepository roomRepository;

    public NotificationAudienceResolver(
            UserRepository userRepository,
            StudentRepository studentRepository,
            BuildingRepository buildingRepository,
            FloorRepository floorRepository,
            RoomRepository roomRepository) {
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
        this.buildingRepository = buildingRepository;
        this.floorRepository = floorRepository;
        this.roomRepository = roomRepository;
    }

    @Transactional(readOnly = true)
    public List<User> resolve(AudienceRequest audience) {
        List<String> targetIds = normalizeIds(audience.targetIds());
        Collection<? extends User> resolved = switch (audience.type()) {
            case ALL_STUDENTS -> studentRepository.findAll();
            case ALL_STAFF -> userRepository.findByRoleInAndActiveTrue(List.of(UserRole.ADMIN, UserRole.EMPLOYEE));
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
        if (uniqueActiveUsers.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Phạm vi đã chọn không có người nhận hợp lệ");
        }
        return List.copyOf(uniqueActiveUsers.values());
    }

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

    private List<User> resolveUsers(List<String> ids) {
        requireTargets(ids);
        List<User> users = userRepository.findByIdInAndActiveTrue(ids);
        if (users.size() != ids.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Danh sách người nhận chứa tài khoản không tồn tại hoặc bị khóa");
        }
        return users;
    }

    private List<Student> resolveBuildings(List<String> ids) {
        requireTargets(ids);
        var buildings = buildingRepository.findAllById(ids);
        if (buildings.size() != ids.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Danh sách tòa nhà không hợp lệ");
        }
        List<Student> students = studentRepository.findByBuildingIn(buildings.stream().map(value -> value.getName()).toList());
        if (students.isEmpty()) log.warn("No students matched building audience {}", ids);
        return students;
    }

    private List<Student> resolveFloors(List<String> ids) {
        requireTargets(ids);
        List<Floor> floors = floorRepository.findAllById(ids);
        if (floors.size() != ids.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Danh sách tầng không hợp lệ");
        }
        List<Student> students = new ArrayList<>();
        for (Floor floor : floors) {
            Integer number = extractFloorNumber(floor);
            students.addAll(studentRepository.findByBuildingAndFloor(floor.getBuilding().getName(), number));
        }
        if (students.isEmpty()) log.warn("No students matched floor audience {}", ids);
        return students;
    }

    private List<Student> resolveRooms(List<String> ids) {
        requireTargets(ids);
        var rooms = roomRepository.findAllById(ids);
        if (rooms.size() != ids.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Danh sách phòng không hợp lệ");
        }
        List<Student> students = studentRepository.findByRoomNumberIn(rooms.stream().map(value -> value.getCode()).toList());
        if (students.isEmpty()) log.warn("No students matched room audience {}", ids);
        return students;
    }

    private Integer extractFloorNumber(Floor floor) {
        for (String value : List.of(
                Objects.toString(floor.getSymbol(), ""), Objects.toString(floor.getName(), ""))) {
            Matcher matcher = NUMBER_PATTERN.matcher(value);
            if (matcher.find()) {
                return Integer.valueOf(matcher.group());
            }
        }
        throw new ApiException(
                HttpStatus.CONFLICT,
                "Không thể ánh xạ tầng " + floor.getId() + " sang dữ liệu lưu trú hiện tại");
    }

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

    private void requireTargets(List<String> ids) {
        if (ids.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Phạm vi này yêu cầu ít nhất một mã đối tượng");
        }
    }
}
