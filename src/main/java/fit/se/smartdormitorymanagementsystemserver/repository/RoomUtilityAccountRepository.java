package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityAccount;
import org.springframework.data.jpa.repository.JpaRepository;

/** Truy cập dữ liệu tài khoản điện nước của phòng (PostgreSQL). */
public interface RoomUtilityAccountRepository extends JpaRepository<RoomUtilityAccount, String> {}
