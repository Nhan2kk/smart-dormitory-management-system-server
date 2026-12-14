package fit.se.smartdormitorymanagementsystemserver.dto.myrequests;

import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.Account;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.UnpaidBill;
import java.util.List;

/**
 * Điều kiện gửi yêu cầu chuyển/trả phòng: sinh viên phải bàn giao vai trò trưởng phòng và hết công nợ.
 *
 * @param ready          đủ điều kiện gửi yêu cầu
 * @param needsHandover  đang là trưởng phòng, cần bàn giao cho thành viên khác
 * @param account        tài khoản điện nước của phòng đang ở; null nếu chưa ở phòng nào
 * @param utilityBills   hóa đơn điện nước phòng chưa đóng
 * @param bills          hóa đơn cá nhân chưa thanh toán (đền bù, sửa chữa, chênh lệch phòng)
 */
public record DepartureCheckResponse(
        boolean ready,
        boolean needsHandover,
        Account account,
        List<UnpaidBill> utilityBills,
        List<BillResponse> bills) {}
