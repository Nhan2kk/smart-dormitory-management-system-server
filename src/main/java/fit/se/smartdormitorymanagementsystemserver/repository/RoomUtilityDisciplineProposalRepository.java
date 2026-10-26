package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.DisciplineReason;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityDisciplineProposal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoomUtilityDisciplineProposalRepository
    extends JpaRepository<RoomUtilityDisciplineProposal, String> {
  List<RoomUtilityDisciplineProposal> findAllByOrderByCreatedAtDesc();

  /** Đề nghị theo phòng (studentId null) của một hóa đơn đã có chưa. */
  boolean existsByBill_IdAndStudent_IdIsNullAndReason(String billId, DisciplineReason reason);

  /** Đề nghị theo sinh viên của một hóa đơn đã có chưa. */
  boolean existsByBill_IdAndStudent_IdAndReason(
      String billId, String studentId, DisciplineReason reason);
}
