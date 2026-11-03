package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.DisciplineReason;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityDisciplineProposal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

/** Truy cập dữ liệu đề xuất kỷ luật điện nước (PostgreSQL). */
public interface RoomUtilityDisciplineProposalRepository
    extends JpaRepository<RoomUtilityDisciplineProposal, String> {
  /** Các bản ghi theo , sắp theo createdAt giảm dần. */
  @EntityGraph(attributePaths = "bill")
  List<RoomUtilityDisciplineProposal> findAllByOrderByCreatedAtDesc();

  /** Đề nghị theo phòng (studentId null) của một hóa đơn đã có chưa. */
  boolean existsByBill_IdAndStudent_IdIsNullAndReason(String billId, DisciplineReason reason);

  /** Đề nghị theo sinh viên của một hóa đơn đã có chưa. */
  boolean existsByBill_IdAndStudent_IdAndReason(
      String billId, String studentId, DisciplineReason reason);
  @Override
  @EntityGraph(attributePaths = "bill")
  Optional<RoomUtilityDisciplineProposal> findById(String id);
}
