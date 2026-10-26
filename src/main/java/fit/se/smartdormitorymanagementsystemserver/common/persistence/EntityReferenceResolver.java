package fit.se.smartdormitorymanagementsystemserver.common.persistence;

import fit.se.smartdormitorymanagementsystemserver.models.*;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

/** References within the caller's transaction; validation remains in the existing business flow. */
@Component
public class EntityReferenceResolver {
    private final EntityManager entityManager;

    public EntityReferenceResolver(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public <T> T reference(Class<T> type, Object id) {
        // Preserve legacy values, including blank identifiers. Do not silently normalize stored data.
        return id == null ? null : entityManager.getReference(type, id);
    }

    public Student student(String id) { return reference(Student.class, id); }
    public User user(String id) { return reference(User.class, id); }
    public Room room(String id) { return reference(Room.class, id); }
    public Bill bill(String id) { return reference(Bill.class, id); }
    public Registration registration(String id) { return reference(Registration.class, id); }
    public RegistrationCampaign registrationCampaign(String id) { return reference(RegistrationCampaign.class, id); }
    public RoomTransferRequest roomTransferRequest(String id) { return reference(RoomTransferRequest.class, id); }
    public RoomCheckoutRequest roomCheckoutRequest(String id) { return reference(RoomCheckoutRequest.class, id); }
    public CheckInRecord checkInRecord(String id) { return reference(CheckInRecord.class, id); }
    public Asset asset(String id) { return reference(Asset.class, id); }
    public RoomUtilityBill roomUtilityBill(String id) { return reference(RoomUtilityBill.class, id); }
    public RoomUtilitySchedule roomUtilitySchedule(String id) { return reference(RoomUtilitySchedule.class, id); }
    public RoomUtilityReport roomUtilityReport(String id) { return reference(RoomUtilityReport.class, id); }
    public SepayTransaction sepayTransaction(Long id) { return reference(SepayTransaction.class, id); }
}
