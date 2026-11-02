package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityAccountRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Tra cứu người liên quan tới điện nước phòng: thành viên, thành viên của kỳ, tên, MSSV, BQL. */
@Component
@RequiredArgsConstructor
public class RoomUtilityDirectory {
  private final BedRepository beds;
  private final UserRepository users;
  private final RoomUtilityAccountRepository accounts;

  /** Sinh viên đang ở phòng (giường OCCUPIED). */
  public List<String> members(String roomId) {
    return beds.findByRoom_IdOrderByCodeAsc(roomId).stream()
        .filter(b -> b.getStatus() == BedStatus.OCCUPIED && b.studentId() != null)
        .map(Bed::studentId)
        .distinct()
        .toList();
  }

  /** Toàn bộ sinh viên đang ở KTX (giường OCCUPIED): người nhận thông báo đổi giá, đổi lịch chốt. */
  public List<String> residentIds() {
    return beds.findStudentIdsByStatus(BedStatus.OCCUPIED);
  }

  /** Thành viên của kỳ hóa đơn (chụp lúc phát hành). */
  public List<String> billMembers(RoomUtilityBill b) {
    return Arrays.stream(b.getMemberIds().split(",")).filter(s -> !s.isBlank()).distinct().toList();
  }

  /** Người nhận thông báo của hóa đơn: thành viên của kỳ và thành viên đang ở phòng. */
  public Set<String> billRecipients(RoomUtilityBill b) {
    var ids = new LinkedHashSet<>(billMembers(b));
    ids.addAll(members(b.roomId()));
    return ids;
  }

  /** Trưởng phòng hiện tại (null nếu chưa có). */
  public String representativeOf(String roomId) {
    return accounts.findById(roomId).map(a -> a.representativeId()).orElse(null);
  }

  /** Họ tên theo id tài khoản; không thấy thì trả id. */
  public String name(String id) {
    return id == null ? "" : users.findById(id).map(User::getFullName).orElse(id);
  }

  /** Mã số sinh viên (null nếu không phải sinh viên). */
  public String studentCode(String id) {
    if (id == null) return null;
    return users.findById(id).map(u -> u instanceof Student s ? s.getStudentCode() : null).orElse(null);
  }

  /** Tài khoản BQL đang hoạt động (ADMIN, EMPLOYEE). */
  public List<String> staffIds() {
    return users.findByRoleInAndActiveTrue(List.of(UserRole.ADMIN, UserRole.EMPLOYEE)).stream()
        .map(User::getId)
        .toList();
  }
}
