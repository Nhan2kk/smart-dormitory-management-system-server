package fit.se.smartdormitorymanagementsystemserver.service.report;

import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.ResidencyRecordType;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Số sinh viên đang ở mỗi phòng tại một thời điểm. Quá khứ suy ra từ hồ sơ lưu trú (nhận phòng,
 * chuyển phòng, trả phòng); từ hiện tại trở đi dùng trạng thái giường vì đó là dữ liệu chính xác
 * nhất kể cả khi hồ sơ lưu trú cũ chưa đầy đủ.
 */
public class RoomOccupancyTimeline {
  /** Một sự kiện lưu trú: từ {@code at}, sinh viên ở phòng {@code roomId} (null = đã trả phòng). */
  private record Placement(Instant at, String roomId) {}

  private final Map<String, List<Placement>> placementsByStudent;
  private final Map<String, Long> currentOccupants;
  private final Instant now;

  /** Lịch sử ở phòng của từng sinh viên kèm số người ở hiện tại. */
  private RoomOccupancyTimeline(
      Map<String, List<Placement>> placementsByStudent,
      Map<String, Long> currentOccupants,
      Instant now) {
    this.placementsByStudent = placementsByStudent;
    this.currentOccupants = currentOccupants;
    this.now = now;
  }

  /** Dựng lịch sử ở phòng từ hồ sơ cư trú và giường hiện tại. */
  public static RoomOccupancyTimeline of(
      Collection<ResidencyRecord> records, Collection<Bed> beds, Instant now) {
    Map<String, List<Placement>> placements =
        records.stream()
            .filter(r -> r.studentId() != null && r.getEffectiveDate() != null)
            .collect(
                Collectors.groupingBy(
                    ResidencyRecord::studentId,
                    Collectors.mapping(RoomOccupancyTimeline::placementOf, Collectors.toList())));
    placements.values().forEach(list -> list.sort(Comparator.comparing(Placement::at)));
    Map<String, Long> current =
        beds.stream()
            .filter(b -> b.getStatus() == BedStatus.OCCUPIED && b.studentId() != null)
            .collect(Collectors.groupingBy(b -> b.getRoom().getId(), Collectors.counting()));
    return new RoomOccupancyTimeline(placements, current, now);
  }

  /** Số sinh viên theo id phòng tại thời điểm {@code at}. */
  public Map<String, Long> occupantsAt(Instant at) {
    if (!at.isBefore(now)) return currentOccupants;
    Map<String, Long> result = new HashMap<>();
    for (List<Placement> history : placementsByStudent.values()) {
      String roomId = roomAt(history, at);
      if (roomId != null) result.merge(roomId, 1L, Long::sum);
    }
    return result;
  }

  /** Thời điểm dựng lịch sử. */
  public Instant now() {
    return now;
  }

  /** Phòng sinh viên ở tại thời điểm cho trước theo lịch sử. */
  private static String roomAt(List<Placement> history, Instant at) {
    String roomId = null;
    for (Placement placement : history) {
      if (placement.at().isAfter(at)) break;
      roomId = placement.roomId();
    }
    return roomId;
  }

  /** Một lần xếp phòng từ hồ sơ cư trú. */
  private static Placement placementOf(ResidencyRecord record) {
    String roomId =
        record.getRecordType() == ResidencyRecordType.CHECKOUT || record.getRoom() == null
            ? null
            : record.getRoom().getId();
    return new Placement(record.getEffectiveDate().toInstant(), roomId);
  }
}
