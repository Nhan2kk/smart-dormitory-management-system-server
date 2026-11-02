package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.ResidencyRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tìm tài khoản sinh viên đang ở một phòng (theo mã phòng) để gửi cảnh báo, số liệu realtime.
 * Người đang ở = giường OCCUPIED gán cho sinh viên, cộng thêm hồ sơ lưu trú hiện hành của phòng
 * (cùng nguồn với thông báo cảnh báo) để không sót người trong lúc hai nguồn chưa đồng bộ.
 */
@Component
public class RoomResidentDirectory {
    private final BedRepository bedRepository;
    private final ResidencyRecordRepository residencyRecordRepository;
    private final UserRepository userRepository;

    /** Tạo danh bạ người đang ở theo phòng. */
    public RoomResidentDirectory(
            BedRepository bedRepository,
            ResidencyRecordRepository residencyRecordRepository,
            UserRepository userRepository) {
        this.bedRepository = bedRepository;
        this.residencyRecordRepository = residencyRecordRepository;
        this.userRepository = userRepository;
    }

    /** Tài khoản đang hoạt động của sinh viên ở từng phòng; khóa là mã phòng viết hoa. */
    @Transactional(readOnly = true)
    public Map<String, List<User>> activeResidents(Collection<String> roomCodes) {
        Set<String> codes = roomCodes.stream()
                .filter(Objects::nonNull)
                .map(code -> code.trim().toUpperCase(Locale.ROOT))
                .filter(code -> !code.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (codes.isEmpty()) {
            return Map.of();
        }
        Map<String, Set<String>> studentIdsByRoom = new HashMap<>();
        for (Object[] row : bedRepository.findStudentIdsByRoomCodes(BedStatus.OCCUPIED, codes)) {
            studentIdsByRoom.computeIfAbsent((String) row[0], key -> new LinkedHashSet<>()).add((String) row[1]);
        }
        for (String code : codes) {
            studentIdsByRoom.computeIfAbsent(code, key -> new LinkedHashSet<>())
                    .addAll(residencyRecordRepository.findActiveStudentIdsByRoomCode(code));
        }
        Set<String> allIds = studentIdsByRoom.values().stream()
                .flatMap(Set::stream)
                .collect(Collectors.toSet());
        Map<String, User> usersById = allIds.isEmpty()
                ? Map.of()
                : userRepository.findByIdInAndActiveTrue(allIds).stream()
                        .collect(Collectors.toMap(User::getId, user -> user));
        Map<String, List<User>> result = new HashMap<>();
        studentIdsByRoom.forEach((code, ids) -> result.put(code, ids.stream()
                .map(usersById::get)
                .filter(Objects::nonNull)
                .toList()));
        return result;
    }

    /** Tài khoản đang hoạt động của sinh viên đang ở phòng có mã cho trước. */
    public List<User> activeResidents(String roomCode) {
        if (roomCode == null) {
            return List.of();
        }
        return activeResidents(List.of(roomCode)).getOrDefault(roomCode.trim().toUpperCase(Locale.ROOT), List.of());
    }
}
