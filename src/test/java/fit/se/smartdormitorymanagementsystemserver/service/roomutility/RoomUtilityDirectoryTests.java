package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomUtilityAccountRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import fit.se.smartdormitorymanagementsystemserver.support.EntityReferenceFixtures;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Chỉ dùng repository giả lập; không nạp Spring hoặc kết nối cơ sở dữ liệu thật. */
class RoomUtilityDirectoryTests {
  @Test
  void onlyOccupiedBedsDetermineCurrentRoomMembers() {
    var beds = mock(BedRepository.class);
    var occupied = bed(BedStatus.OCCUPIED, "s1");
    var reserved = bed(BedStatus.RESERVED, "s2");
    var available = bed(BedStatus.AVAILABLE, "s3");
    var unassigned = bed(BedStatus.OCCUPIED, null);
    when(beds.findByRoom_IdOrderByCodeAsc("A102"))
        .thenReturn(List.of(occupied, reserved, available, unassigned, occupied));
    var directory = new RoomUtilityDirectory(
        beds, mock(UserRepository.class), mock(RoomUtilityAccountRepository.class));

    // Đặt chỗ chưa đồng nghĩa với đang ở; một sinh viên chỉ xuất hiện một lần.
    assertEquals(List.of("s1"), directory.members("A102"));
    assertEquals(List.of(), directory.members("A101"));
  }

  private Bed bed(BedStatus status, String studentId) {
    var bed = new Bed();
    bed.setStatus(status);
    bed.setStudent(EntityReferenceFixtures.reference(Student.class, studentId));
    return bed;
  }
}
