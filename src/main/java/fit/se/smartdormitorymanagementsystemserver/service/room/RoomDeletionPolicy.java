package fit.se.smartdormitorymanagementsystemserver.service.room;

import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.IotDevice;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityAccount;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityBill;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityReport;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityViolation;
import fit.se.smartdormitorymanagementsystemserver.models.RoomUtilityDisciplineProposal;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.metamodel.EntityType;
import jakarta.persistence.metamodel.SingularAttribute;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quyết định một phòng có được xóa cứng hay không. Duyệt metamodel JPA để đếm mọi entity tham chiếu tới phòng
 * hoặc giường của phòng, nên entity nghiệp vụ mới có quan hệ tới Room/Bed tự động được tính mà không cần sửa
 * lớp này.
 */
@Component
public class RoomDeletionPolicy {
    /** Một loại dữ liệu đang tham chiếu tới phòng và số lượng. */
    public record RoomUsage(String code, String label, long count) {}

    /** Kết quả xét xóa phòng: xóa được không và các dữ liệu đang dùng phòng. */
    public record Deletability(String roomId, boolean deletable, List<RoomUsage> usages, String code) {}

    /** Mã + nhãn hiển thị cho các entity đã biết; entity khác dùng tên entity. */
    private record UsageLabel(String code, String label) {}

    /**
     * Không tính là "phát sinh dữ liệu": giường (kiểm riêng theo trạng thái), thiết bị IoT (được gỡ gán khi xóa)
     * và tài khoản điện nước rỗng (được dọn bởi RoomUtilityService).
     */
    private static final Set<Class<?>> IGNORED = Set.of(Bed.class, IotDevice.class, RoomUtilityAccount.class);

    private static final Set<Class<?>> ROOM_THROUGH_BILL = Set.of(
            RoomUtilityReport.class, RoomUtilityViolation.class, RoomUtilityDisciplineProposal.class);

    private static final Map<String, UsageLabel> LABELS = Map.ofEntries(
            Map.entry("Registration", new UsageLabel("REGISTRATIONS", "Đơn đăng ký")),
            Map.entry("ResidencyRecord", new UsageLabel("RESIDENCY_RECORDS", "Lịch sử cư trú")),
            Map.entry("CheckInRecord", new UsageLabel("CHECK_INS", "Lượt nhận phòng")),
            Map.entry("RoomTransferRequest", new UsageLabel("TRANSFER_REQUESTS", "Yêu cầu chuyển phòng")),
            Map.entry("RoomCheckoutRequest", new UsageLabel("CHECKOUT_REQUESTS", "Yêu cầu trả phòng")),
            Map.entry("SupportMaintenanceRequest", new UsageLabel("MAINTENANCE_REQUESTS", "Yêu cầu bảo trì")),
            Map.entry("Asset", new UsageLabel("ASSETS", "Tài sản")),
            Map.entry("RoomUtilityBill", new UsageLabel("UTILITY_BILLS", "Hóa đơn điện nước")),
            Map.entry("RoomUtilityReport", new UsageLabel("UTILITY_REPORTS", "Báo cáo điện nước")),
            Map.entry("RoomUtilityViolation", new UsageLabel("UTILITY_VIOLATIONS", "Vi phạm điện nước")),
            Map.entry("RoomUtilityDisciplineProposal", new UsageLabel("UTILITY_DISCIPLINE", "Đề xuất kỷ luật")),
            Map.entry("RoomUtilityHandover", new UsageLabel("UTILITY_HANDOVERS", "Lịch sử bàn giao")),
            Map.entry("IotIncident", new UsageLabel("IOT_INCIDENTS", "Sự cố IoT")));

    private final EntityManager entityManager;

    /** Tạo chính sách xóa phòng dùng metamodel JPA. */
    public RoomDeletionPolicy(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** Đếm mọi dữ liệu tham chiếu tới phòng (qua quan hệ JPA) để quyết định có xóa được không. */
    @Transactional(readOnly = true)
    public Deletability inspect(String roomId) {
        List<RoomUsage> usages = new ArrayList<>();
        long busyBeds = countBusyBeds(roomId);
        if (busyBeds > 0) {
            usages.add(new RoomUsage("OCCUPIED_BEDS", "Giường đã có người/giữ chỗ/bảo trì", busyBeds));
        }
        for (EntityType<?> entity : entityManager.getMetamodel().getEntities()) {
            if (IGNORED.contains(entity.getJavaType())) continue;
            long count = countRoomReferences(entity, roomId);
            if (count > 0) {
                UsageLabel label = LABELS.getOrDefault(entity.getName(), new UsageLabel(
                        entity.getName().toUpperCase(Locale.ROOT), "Dữ liệu " + entity.getName()));
                usages.add(new RoomUsage(label.code(), label.label(), count));
            }
        }
        usages.sort(Comparator.comparing(RoomUsage::code));
        boolean deletable = usages.isEmpty();
        return new Deletability(roomId, deletable, List.copyOf(usages), deletable ? null : "ROOM_IN_USE");
    }

    /** Giường còn được bản ghi nghiệp vụ nào tham chiếu thì không được xóa khi giảm sức chứa. */
    public boolean hasBedReferences(String bedId) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        for (EntityType<?> entity : entityManager.getMetamodel().getEntities()) {
            List<String> bedAttributes = attributesOfType(entity, Bed.class);
            if (bedAttributes.isEmpty()) continue;
            CriteriaQuery<Long> query = cb.createQuery(Long.class);
            Root<?> root = query.from(entity.getJavaType());
            Predicate[] references = bedAttributes.stream()
                    .map(name -> cb.equal(root.join(name, JoinType.LEFT).get("id"), bedId))
                    .toArray(Predicate[]::new);
            query.select(cb.countDistinct(root)).where(cb.or(references));
            if (entityManager.createQuery(query).getSingleResult() > 0) return true;
        }
        return false;
    }

    /** Số giường của phòng đang có người hoặc đang giữ chỗ. */
    private long countBusyBeds(String roomId) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<Bed> bed = query.from(Bed.class);
        query.select(cb.count(bed)).where(
                cb.equal(bed.get("room").get("id"), roomId),
                cb.or(cb.isNotNull(bed.get("student")), cb.notEqual(bed.get("status"), BedStatus.AVAILABLE)));
        return entityManager.createQuery(query).getSingleResult();
    }

    /** Đếm bản ghi của một entity trỏ tới phòng trực tiếp hoặc qua giường của phòng (đếm distinct). */
    private long countRoomReferences(EntityType<?> entity, String roomId) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<?> root = query.from(entity.getJavaType());
        List<Predicate> references = new ArrayList<>();
        for (String name : attributesOfType(entity, Room.class)) {
            references.add(cb.equal(root.get(name).get("id"), roomId));
        }
        for (String name : attributesOfType(entity, Bed.class)) {
            // LEFT join giữ lại bản ghi khi tham chiếu phòng/giường còn lại là null.
            references.add(cb.equal(root.join(name, JoinType.LEFT).get("room").get("id"), roomId));
        }
        if (ROOM_THROUGH_BILL.contains(entity.getJavaType())) {
            for (String name : attributesOfType(entity, RoomUtilityBill.class)) {
                references.add(cb.equal(root.join(name, JoinType.LEFT).get("room").get("id"), roomId));
            }
        }
        if (references.isEmpty()) return 0;
        query.select(cb.countDistinct(root)).where(cb.or(references.toArray(Predicate[]::new)));
        return entityManager.createQuery(query).getSingleResult();
    }

    /** Các thuộc tính của entity có kiểu cho trước. */
    private static List<String> attributesOfType(EntityType<?> entity, Class<?> type) {
        return entity.getSingularAttributes().stream()
                .filter(attribute -> attribute.getJavaType() == type)
                .map(SingularAttribute::getName)
                .toList();
    }
}
