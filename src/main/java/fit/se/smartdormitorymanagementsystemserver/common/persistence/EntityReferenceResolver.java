package fit.se.smartdormitorymanagementsystemserver.common.persistence;

import fit.se.smartdormitorymanagementsystemserver.models.*;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

/** References within the caller's transaction; validation remains in the existing business flow. */
@Component
public class EntityReferenceResolver {
    private final EntityManager entityManager;

    /** Tạo bộ lấy tham chiếu entity dùng EntityManager hiện tại. */
    public EntityReferenceResolver(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** Tham chiếu (proxy) tới entity theo id mà không truy vấn DB, để gán khóa ngoại khi ghi; id null trả null. */
    public <T> T reference(Class<T> type, Object id) {
        // Preserve legacy values, including blank identifiers. Do not silently normalize stored data.
        return id == null ? null : entityManager.getReference(type, id);
    }

    /** Tham chiếu sinh viên theo id. */
    public Student student(String id) { return reference(Student.class, id); }
    /** Tham chiếu tài khoản theo id. */
    public User user(String id) { return reference(User.class, id); }
    /** Tham chiếu phòng theo id. */
    public Room room(String id) { return reference(Room.class, id); }
    /** Tham chiếu hóa đơn theo id. */
    public Bill bill(String id) { return reference(Bill.class, id); }
    /** Tham chiếu đơn đăng ký theo id. */
    public Registration registration(String id) { return reference(Registration.class, id); }
    /** Tham chiếu đợt đăng ký theo id. */
    public RegistrationCampaign registrationCampaign(String id) { return reference(RegistrationCampaign.class, id); }
    /** Tham chiếu yêu cầu chuyển phòng theo id. */
    public RoomTransferRequest roomTransferRequest(String id) { return reference(RoomTransferRequest.class, id); }
    /** Tham chiếu yêu cầu trả phòng theo id. */
    public RoomCheckoutRequest roomCheckoutRequest(String id) { return reference(RoomCheckoutRequest.class, id); }
    /** Tham chiếu biên bản nhận phòng theo id. */
    public CheckInRecord checkInRecord(String id) { return reference(CheckInRecord.class, id); }
    /** Tham chiếu tài sản theo id. */
    public Asset asset(String id) { return reference(Asset.class, id); }
    /** Tham chiếu hóa đơn điện nước theo id. */
    public RoomUtilityBill roomUtilityBill(String id) { return reference(RoomUtilityBill.class, id); }
    /** Tham chiếu lịch chốt điện nước theo id. */
    public RoomUtilitySchedule roomUtilitySchedule(String id) { return reference(RoomUtilitySchedule.class, id); }
    /** Tham chiếu phản ánh điện nước theo id. */
    public RoomUtilityReport roomUtilityReport(String id) { return reference(RoomUtilityReport.class, id); }
    /** Tham chiếu giao dịch SePay theo id. */
    public SepayTransaction sepayTransaction(Long id) { return reference(SepayTransaction.class, id); }
}
