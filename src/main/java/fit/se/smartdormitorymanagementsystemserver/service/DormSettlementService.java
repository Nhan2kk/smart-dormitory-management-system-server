package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.DormFinancialStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import java.math.BigDecimal;
import java.util.EnumSet;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Thủ tục tiền của sinh viên với KTX sau khi trả phòng: còn công nợ → UNSETTLED (ghi vào hồ sơ, chặn đăng ký lại KTX);
 * thanh toán hết → CLEARED và được đăng ký lại. */
@Service
public class DormSettlementService {
    public static final String DEBT_PAGE_PATH = "/student/debts";
    public static final String UNSETTLED_CODE = "DORM_DEBT_UNSETTLED";
    public static final String UNSETTLED_MESSAGE = "Chưa hoàn tất công nợ";

    private final BillService billService;
    private final StudentRepository studentRepository;
    private final BusinessNotifier notifier;

    /** Tạo dịch vụ quyết toán công nợ KTX của sinh viên. */
    public DormSettlementService(
            BillService billService, StudentRepository studentRepository, BusinessNotifier notifier) {
        this.billService = billService;
        this.studentRepository = studentRepository;
        this.notifier = notifier;
    }

    /** Tổng tiền hóa đơn chưa thanh toán của sinh viên. */
    @Transactional(readOnly = true)
    public BigDecimal outstandingDebt(String studentId) {
        return billService.sumByStatuses(
                billService.findAllForStudent(studentId), EnumSet.of(BillStatus.PENDING, BillStatus.FAILED));
    }

    /** Sinh viên đã rời KTX mà còn nợ → ghi nhận "chưa hoàn tất thủ tục tiền" vào hồ sơ và báo cho sinh viên. Trả về true nếu còn nợ. */
    @Transactional
    public boolean markUnsettledIfIndebted(Student student) {
        BigDecimal debt = outstandingDebt(student.getId());
        if (debt.signum() <= 0) {
            student.setDormFinancialStatus(DormFinancialStatus.CLEARED);
            studentRepository.save(student);
            return false;
        }
        if (student.getDormFinancialStatus() != DormFinancialStatus.UNSETTLED) {
            student.setDormFinancialStatus(DormFinancialStatus.UNSETTLED);
            studentRepository.save(student);
        }
        notifier.student("DORM_SETTLEMENT", student.getId(), "UNSETTLED", student.getId(),
                UNSETTLED_MESSAGE,
                "Bạn đã trả phòng nhưng còn công nợ " + debt.toPlainString()
                        + "đ chưa thanh toán. Vui lòng thanh toán để hoàn tất thủ tục và được đăng ký lại KTX.",
                NotifyKind.WARNING, NotificationPriority.IMPORTANT, DEBT_PAGE_PATH);
        notifier.staff("DORM_SETTLEMENT", student.getId(), "UNSETTLED",
                "Sinh viên chưa hoàn tất thủ tục tiền",
                "Sinh viên " + student.getStudentCode() + " đã rời KTX còn nợ " + debt.toPlainString() + "đ.",
                NotifyKind.WARNING, NotificationPriority.NORMAL, "/students");
        return true;
    }

    /** Gọi sau khi sinh viên thanh toán hoá đơn: hết nợ thì gỡ trạng thái UNSETTLED và thông báo được đăng ký lại. */
    @Transactional
    public void refreshAfterPayment(String studentId) {
        studentRepository.findById(studentId).ifPresent(this::clearIfNoDebt);
    }

    /** Chặn đăng ký KTX khi sinh viên còn công nợ từ lần ở trước. Tự cập nhật nếu nợ đã được thanh toán bằng đường khác. */
    @Transactional
    public void requireClearedForRegistration(Student student) {
        if (student.getDormFinancialStatus() != DormFinancialStatus.UNSETTLED) {
            return;
        }
        if (clearIfNoDebt(student)) {
            return;
        }
        throw new ApiException(
                HttpStatus.CONFLICT,
                UNSETTLED_MESSAGE + ": vui lòng thanh toán các khoản nợ từ lần ở trước để đăng ký lại KTX",
                UNSETTLED_CODE,
                DEBT_PAGE_PATH);
    }

    /** Hết nợ thì chuyển trạng thái tài chính về đã quyết toán; trả true nếu không còn nợ. */
    private boolean clearIfNoDebt(Student student) {
        if (student.getDormFinancialStatus() != DormFinancialStatus.UNSETTLED) {
            return true;
        }
        if (outstandingDebt(student.getId()).signum() > 0) {
            return false;
        }
        student.setDormFinancialStatus(DormFinancialStatus.CLEARED);
        studentRepository.save(student);
        notifier.student("DORM_SETTLEMENT", student.getId(), "CLEARED", student.getId(),
                "Đã hoàn tất công nợ",
                "Bạn đã thanh toán hết công nợ với KTX. Bạn có thể đăng ký lại KTX.",
                NotifyKind.SUCCESS, NotificationPriority.IMPORTANT, "/student/register-dorm");
        return true;
    }
}
