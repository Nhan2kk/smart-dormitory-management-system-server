package fit.se.smartdormitorymanagementsystemserver.service.importing;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;

/**
 * Danh mục tòa/tầng/phòng tra theo id, tên, ký hiệu hoặc mã (đã chuẩn hóa). Chỉ giữ định danh bất biến nên dùng
 * lại an toàn giữa các transaction của từng dòng. Kiểm tra quan hệ cha/con và báo lỗi khi tên bị trùng.
 */
public class FacilityLocationIndex {
    /** Vị trí đã xác định: tòa, tầng, phòng. */
    public record Location(String buildingId, String floorId, String roomId) {}

    /** Một mục trong chỉ mục vị trí. */
    private record Entry(String id, String name, String buildingId, String floorId) {}

    private final Map<String, List<Entry>> buildings = new HashMap<>();
    private final Map<String, List<Entry>> floors = new HashMap<>();
    private final Map<String, List<Entry>> rooms = new HashMap<>();
    private final EnumLabelResolver labels;

    /** Chỉ mục tòa/tầng/phòng theo id, mã và tên để tra vị trí khi nhập Excel. */
    public FacilityLocationIndex(
            List<Building> buildingList, List<Floor> floorList, List<Room> roomList, EnumLabelResolver labels) {
        this.labels = labels;
        for (Building building : buildingList) {
            Entry entry = new Entry(building.getId(), building.getName(), null, null);
            add(buildings, entry, building.getId(), building.getName());
        }
        for (Floor floor : floorList) {
            Entry entry = new Entry(floor.getId(), floor.getName(), floor.getBuilding().getId(), null);
            add(floors, entry, floor.getId(), floor.getName(), floor.getSymbol());
        }
        for (Room room : roomList) {
            Entry entry = new Entry(room.getId(), room.getCode(), room.getBuilding().getId(), room.getFloor().getId());
            add(rooms, entry, room.getId(), room.getCode());
        }
    }

    /**
     * Xác định vị trí từ các ô tòa/tầng/phòng: phòng suy ra tòa/tầng nếu thiếu, và phải khớp với tòa/tầng đã ghi.
     *
     * @param requireFloor bắt buộc có tòa và tầng (nhập phòng)
     */
    public Location resolve(String building, String floor, String room, boolean requireFloor) {
        Entry buildingEntry = find(buildings, building, null, "tòa");
        Entry roomEntry = find(rooms, room, null, "phòng");
        if (roomEntry != null) {
            if (buildingEntry != null && !buildingEntry.id().equals(roomEntry.buildingId())) {
                throw invalid("Phòng không thuộc tòa đã chọn");
            }
            if (buildingEntry == null) buildingEntry = byId(buildings, roomEntry.buildingId());
        }

        Entry floorEntry = find(floors, floor, buildingEntry == null ? null : buildingEntry.id(), "tầng");
        if (roomEntry != null && floorEntry != null && !floorEntry.id().equals(roomEntry.floorId())) {
            throw invalid("Phòng không thuộc tầng đã chọn");
        }
        if (roomEntry != null && floorEntry == null) floorEntry = byId(floors, roomEntry.floorId());
        if (floorEntry != null && buildingEntry == null) buildingEntry = byId(buildings, floorEntry.buildingId());
        if (requireFloor && (buildingEntry == null || floorEntry == null)) {
            throw invalid("Phải cung cấp tòa và tầng");
        }
        return new Location(id(buildingEntry), id(floorEntry), id(roomEntry));
    }

    /** Danh sách tòa phụ trách phân cách bằng ; , hoặc |. */
    public Set<String> buildingIds(String value) {
        Set<String> ids = new LinkedHashSet<>();
        if (value == null || value.isBlank()) return ids;
        for (String item : value.split("[;,|]")) {
            Entry building = find(buildings, item, null, "tòa");
            if (building != null) ids.add(building.id());
        }
        return ids;
    }

    /** Thêm mục vào chỉ mục theo các khóa đã chuẩn hóa. */
    private void add(Map<String, List<Entry>> index, Entry entry, String... keys) {
        for (String key : keys) {
            if (key == null || key.isBlank()) continue;
            List<Entry> entries = index.computeIfAbsent(labels.normalize(key), ignored -> new ArrayList<>());
            if (!entries.contains(entry)) entries.add(entry);
        }
    }

    /** Tìm mục theo giá trị người dùng nhập (trong tòa cho trước); không thấy hoặc trùng thì báo lỗi. */
    private Entry find(Map<String, List<Entry>> index, String value, String buildingId, String label) {
        if (value == null || value.isBlank()) return null;
        List<Entry> matches = index.getOrDefault(labels.normalize(value), List.of()).stream()
                .filter(entry -> buildingId == null || buildingId.equals(entry.buildingId()))
                .toList();
        if (matches.isEmpty()) throw invalid("Không tìm thấy " + label + ": " + value);
        if (matches.size() > 1) throw invalid("Tên " + label + " bị trùng; hãy cung cấp mã hoặc tòa");
        return matches.getFirst();
    }

    /** Mục theo id. */
    private Entry byId(Map<String, List<Entry>> index, String id) {
        return index.getOrDefault(labels.normalize(id), List.of()).stream()
                .filter(entry -> entry.id().equals(id))
                .findFirst()
                .orElseThrow();
    }

    /** Id của mục; null thì null. */
    private static String id(Entry entry) {
        return entry == null ? null : entry.id();
    }

    /** Lỗi vị trí không hợp lệ. */
    private static ApiException invalid(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message, "INVALID_LOCATION", null);
    }
}
