package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.dto.bill.BillResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.myrequests.DepartureCheckResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.DepartureIssues;
import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Điều kiện gửi yêu cầu chuyển/trả phòng: không còn là trưởng phòng, không còn nợ điện nước và công nợ cá nhân. Kiểm
 * tra ngay khi sinh viên mở form và khi gửi, để không đợi tới lúc BQL duyệt mới báo.
 */
@Service
public class DepartureCheckService {
    public static final String NOT_READY_CODE = "DEPARTURE_NOT_READY";

    private final RoomUtilityService roomUtilities;
    private final BillService billService;
    private final ResidencyRecordService residencyRecordService;
    private final CurrentUserService currentUserService;

    /** Tạo dịch vụ kiểm tra điều kiện rời phòng. */
    public DepartureCheckService(
            RoomUtilityService roomUtilities,
            BillService billService,
            ResidencyRecordService residencyRecordService,
            CurrentUserService currentUserService) {
        this.roomUtilities = roomUtilities;
        this.billService = billService;
        this.residencyRecordService = residencyRecordService;
        this.currentUserService = currentUserService;
    }

    /** Việc sinh viên đang đăng nhập còn phải xử lý trước khi gửi yêu cầu. */
    @Transactional(readOnly = true)
    public DepartureCheckResponse mine() {
        String studentId = currentUserService.getCurrentStudent().getId();
        String roomId = residencyRecordService
                .findCurrent(studentId)
                .map(record -> record.getRoom() == null ? null : record.getRoom().getId())
                .orElse(null);
        return check(studentId, roomId);
    }

    /** Chưa đủ điều kiện thì 409 với mã {@value #NOT_READY_CODE}, kèm chi tiết để giao diện hiện việc cần làm. */
    @Transactional(readOnly = true)
    public void requireReady(String studentId, String roomId) {
        DepartureCheckResponse check = check(studentId, roomId);
        if (check.ready()) {
            return;
        }
        List<String> tasks = new ArrayList<>();
        if (check.needsHandover()) {
            tasks.add("bàn giao vai trò trưởng phòng và được bạn cùng phòng chấp nhận");
        }
        if (!check.utilityBills().isEmpty()) {
            tasks.add("thanh toán hóa đơn điện nước của phòng");
        }
        if (!check.bills().isEmpty()) {
            tasks.add("thanh toán công nợ cá nhân");
        }
        throw new ApiException(
                HttpStatus.CONFLICT,
                "Trước khi gửi yêu cầu, bạn cần " + String.join("; ", tasks),
                NOT_READY_CODE,
                null,
                check);
    }

    /** Gom việc điện nước của phòng và hóa đơn cá nhân chưa thanh toán. */
    private DepartureCheckResponse check(String studentId, String roomId) {
        DepartureIssues issues = roomId == null
                ? new DepartureIssues(false, null, List.of())
                : roomUtilities.departureIssues(roomId, studentId);
        List<BillResponse> bills = billService.findAllForStudent(studentId).stream()
                .filter(bill -> bill.getStatus() == BillStatus.PENDING || bill.getStatus() == BillStatus.FAILED)
                .map(BillResponse::from)
                .toList();
        return new DepartureCheckResponse(
                !issues.needsHandover() && issues.unpaidBills().isEmpty() && bills.isEmpty(),
                issues.needsHandover(),
                issues.account(),
                issues.unpaidBills(),
                bills);
    }
}
