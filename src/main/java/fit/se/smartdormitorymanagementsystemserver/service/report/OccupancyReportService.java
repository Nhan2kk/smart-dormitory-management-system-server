package fit.se.smartdormitorymanagementsystemserver.service.report;

import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.AcademicYearRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.MonthlyOccupants;
import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.OccupancyResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.OccupancyRow;
import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.RoomRow;
import fit.se.smartdormitorymanagementsystemserver.dto.report.ReportDtos.RoomsResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.ResidencyRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.ResidencyRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Thống kê phòng ở và công suất phòng. Số người ở từng tháng tính tại cuối tháng (tháng đang diễn
 * ra tính tại hiện tại) bằng {@link RoomOccupancyTimeline}; tháng chưa tới không có dữ liệu.
 */
@Service
public class OccupancyReportService {
  private static final List<String> SEMESTERS =
      List.of(AcademicTerm.SEMESTER_1, AcademicTerm.SEMESTER_2);

  private final RoomRepository rooms;
  private final BedRepository beds;
  private final ResidencyRecordRepository records;

  /** Tạo dịch vụ báo cáo phòng và tỷ lệ lấp đầy. */
  public OccupancyReportService(
      RoomRepository rooms, BedRepository beds, ResidencyRecordRepository records) {
    this.rooms = rooms;
    this.beds = beds;
    this.records = records;
  }

  /** Dữ liệu dùng chung của một lần thống kê: danh sách phòng, sức chứa và lịch sử lưu trú. */
  private record Snapshot(
      List<Room> rooms,
      Map<String, Integer> capacityByRoom,
      RoomOccupancyTimeline timeline,
      List<String> academicYears) {

    /** Mốc tính số người ở của tháng: cuối tháng, hoặc hiện tại nếu tháng chưa hết. */
    Instant evaluationTime(YearMonth month) {
      Instant end = AcademicTerm.endOf(month);
      return end.isBefore(timeline.now()) ? end : timeline.now();
    }

    /** Tháng đã bắt đầu chưa. */
    boolean started(YearMonth month) {
      return AcademicTerm.startOf(month).isBefore(timeline.now());
    }

    /** Các phòng đã tồn tại tại thời điểm cho trước. */
    List<Room> roomsExistingAt(Instant at) {
      return rooms.stream()
          .filter(r -> r.getCreatedAt() == null || !r.getCreatedAt().toInstant().isAfter(at))
          .toList();
    }
  }

  /** Báo cáo phòng: số người ở, sức chứa và trạng thái từng phòng. */
  @Transactional(readOnly = true)
  public RoomsResponse rooms(AcademicYearRequest request) {
    AcademicTerm term = AcademicTerm.parse(request == null ? null : request.academicYear());
    Snapshot snapshot = snapshot();
    List<RoomRow> rows = new ArrayList<>();
    for (String semester : SEMESTERS) {
      List<YearMonth> months = term.months(semester).stream().filter(snapshot::started).toList();
      if (months.isEmpty()) continue;
      Map<YearMonth, Map<String, Long>> occupantsByMonth = new LinkedHashMap<>();
      months.forEach(
          m -> occupantsByMonth.put(m, snapshot.timeline().occupantsAt(snapshot.evaluationTime(m))));
      Instant end = snapshot.evaluationTime(months.getLast());
      for (Room room : snapshot.roomsExistingAt(end)) {
        List<MonthlyOccupants> monthly =
            months.stream()
                .map(
                    m ->
                        new MonthlyOccupants(
                            m.getYear(),
                            m.getMonthValue(),
                            occupantsByMonth.get(m).getOrDefault(room.getId(), 0L)))
                .toList();
        long occupants = monthly.getLast().occupants();
        rows.add(
            new RoomRow(
                term.label() + "-" + semester + "-" + room.getId(),
                term.label(),
                semester,
                buildingOf(room),
                floorOf(room),
                room.getCode(),
                roomTypeOf(room),
                snapshot.capacityByRoom().getOrDefault(room.getId(), 0),
                occupants,
                statusOf(room, occupants),
                monthly));
      }
    }
    rows.sort(Comparator.comparing(RoomRow::building).thenComparing(RoomRow::room));
    return new RoomsResponse(term.label(), snapshot.academicYears(), rows);
  }

  /** Tỷ lệ lấp đầy theo tháng trong năm học. */
  @Transactional(readOnly = true)
  public OccupancyResponse occupancy(AcademicYearRequest request) {
    AcademicTerm term = AcademicTerm.parse(request == null ? null : request.academicYear());
    Snapshot snapshot = snapshot();
    return new OccupancyResponse(
        term.label(),
        term.previous().label(),
        snapshot.academicYears(),
        occupancyRows(term, snapshot),
        occupancyRows(term.previous(), snapshot));
  }

  /** Các dòng lấp đầy theo tháng. */
  private List<OccupancyRow> occupancyRows(AcademicTerm term, Snapshot snapshot) {
    List<OccupancyRow> rows = new ArrayList<>();
    for (YearMonth month : term.months()) {
      if (!snapshot.started(month)) continue;
      Instant at = snapshot.evaluationTime(month);
      Map<String, Long> occupants = snapshot.timeline().occupantsAt(at);
      Map<List<String>, List<Room>> groups =
          snapshot.roomsExistingAt(at).stream()
              .collect(
                  Collectors.groupingBy(
                      r -> List.of(buildingOf(r), roomTypeOf(r)),
                      LinkedHashMap::new,
                      Collectors.toList()));
      groups.forEach(
          (key, groupRooms) -> {
            long totalBeds = 0;
            long occupied = 0;
            for (Room room : groupRooms) {
              int capacity = snapshot.capacityByRoom().getOrDefault(room.getId(), 0);
              totalBeds += capacity;
              occupied += Math.min(capacity, occupants.getOrDefault(room.getId(), 0L));
            }
            rows.add(
                new OccupancyRow(
                    term.label() + "-" + month + "-" + key.get(0) + "-" + key.get(1),
                    term.label(),
                    AcademicTerm.semesterOf(month),
                    month.getYear(),
                    month.getMonthValue(),
                    key.get(0),
                    key.get(1),
                    groupRooms.size(),
                    totalBeds,
                    occupied));
          });
    }
    return rows;
  }

  /** Ảnh chụp phòng, giường và lịch sử cư trú tại thời điểm hiện tại. */
  private Snapshot snapshot() {
    Instant now = Instant.now();
    List<Room> allRooms = rooms.findAll();
    List<Bed> allBeds = beds.findAll();
    List<ResidencyRecord> history = records.findAll();
    Map<String, Long> bedsByRoom =
        allBeds.stream()
            .collect(Collectors.groupingBy(b -> b.getRoom().getId(), Collectors.counting()));
    Map<String, Integer> capacity =
        allRooms.stream()
            .collect(
                Collectors.toMap(
                    Room::getId,
                    r ->
                        r.getCapacity() > 0
                            ? r.getCapacity()
                            : bedsByRoom.getOrDefault(r.getId(), 0L).intValue()));
    Instant earliest =
        history.stream()
            .map(ResidencyRecord::getEffectiveDate)
            .filter(Objects::nonNull)
            .map(d -> d.toInstant())
            .min(Comparator.naturalOrder())
            .orElse(null);
    return new Snapshot(
        allRooms,
        capacity,
        RoomOccupancyTimeline.of(history, allBeds, now),
        AcademicTerm.labelsSince(earliest));
  }

  /** Trạng thái phòng: bảo trì, đầy, còn chỗ, trống. */
  private static String statusOf(Room room, long occupants) {
    if (room.getStatus() == RoomStatus.MAINTENANCE) return "maintenance";
    return occupants > 0 ? "occupied" : "vacant";
  }

  /** Tên tòa của phòng. */
  static String buildingOf(Room room) {
    return room.getBuilding() == null ? "" : room.getBuilding().getName();
  }

  /** Tên tầng của phòng. */
  static String floorOf(Room room) {
    Floor floor = room.getFloor();
    if (floor == null) return "";
    return floor.getName() != null && !floor.getName().isBlank()
        ? floor.getName()
        : floor.getSymbol();
  }

  /** Loại phòng; không có thì rỗng. */
  private static String roomTypeOf(Room room) {
    return room.getType() == null ? "" : room.getType().trim();
  }
}
