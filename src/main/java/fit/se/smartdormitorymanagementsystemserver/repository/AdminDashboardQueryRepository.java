package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BillStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BuildingStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomTransferStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.SupportMaintenanceStatus;
import fit.se.smartdormitorymanagementsystemserver.models.IotIncident;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;

/** Các truy vấn tổng hợp (đếm, cộng tiền) cho dashboard admin; chỉ đọc, không trả entity ra API. */
@Repository
public class AdminDashboardQueryRepository {

    /** Đã thanh toán tiền phòng: các trạng thái sau khi SePay xác nhận. */
    public static final List<RegistrationStatus> PAID_REGISTRATION_STATUSES =
            List.of(RegistrationStatus.PAID, RegistrationStatus.APPROVED, RegistrationStatus.COMPLETED);

    public static final List<RoomTransferStatus> OPEN_TRANSFER_STATUSES = List.of(
            RoomTransferStatus.PENDING, RoomTransferStatus.INSPECTION_SCHEDULED,
            RoomTransferStatus.INSPECTED, RoomTransferStatus.AWAITING_SETTLEMENT);

    public static final List<RoomCheckoutStatus> OPEN_CHECKOUT_STATUSES = List.of(
            RoomCheckoutStatus.PENDING, RoomCheckoutStatus.INSPECTION_SCHEDULED,
            RoomCheckoutStatus.INSPECTED, RoomCheckoutStatus.AWAITING_SETTLEMENT);

    public static final List<SupportMaintenanceStatus> OPEN_MAINTENANCE_STATUSES = List.of(
            SupportMaintenanceStatus.PENDING, SupportMaintenanceStatus.RECEIVED, SupportMaintenanceStatus.REOPENED);

    /** Một khoản tiền đã thu: thời điểm thu và số tiền. */
    public record PaidAmount(OffsetDateTime paidAt, BigDecimal amount) {
    }

    public record BuildingBedCount(String building, long occupied, long capacity) {
    }

    private final EntityManager entityManager;

    public AdminDashboardQueryRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** Số giường theo trạng thái, chỉ tính các tòa đang hoạt động. */
    public Map<BedStatus, Long> countBedsByStatus() {
        List<Object[]> rows = entityManager.createQuery("""
                        select b.status, count(b) from Bed b
                        where b.room.building.status = :active
                        group by b.status""", Object[].class)
                .setParameter("active", BuildingStatus.ACTIVE)
                .getResultList();
        Map<BedStatus, Long> counts = new EnumMap<>(BedStatus.class);
        for (Object[] row : rows) counts.put((BedStatus) row[0], (Long) row[1]);
        return counts;
    }

    public List<BuildingBedCount> countBedsByBuilding() {
        return entityManager.createQuery("""
                        select new fit.se.smartdormitorymanagementsystemserver.repository.AdminDashboardQueryRepository$BuildingBedCount(
                            bd.name,
                            sum(case when b.status = :occupied then 1L else 0L end),
                            count(b))
                        from Bed b join b.room r join r.building bd
                        where bd.status = :active
                        group by bd.id, bd.name
                        order by bd.name""", BuildingBedCount.class)
                .setParameter("occupied", BedStatus.OCCUPIED)
                .setParameter("active", BuildingStatus.ACTIVE)
                .getResultList();
    }

    /** Tổng tiền và số sinh viên còn hóa đơn chưa thanh toán đã quá hạn. */
    public Object[] sumOverdueBills(OffsetDateTime now) {
        return entityManager.createQuery("""
                        select coalesce(sum(b.amount), 0), count(distinct b.studentId) from Bill b
                        where b.status = :pending and b.dueDate < :now""", Object[].class)
                .setParameter("pending", BillStatus.PENDING)
                .setParameter("now", now)
                .getSingleResult();
    }

    /** Các khoản đã thu trong [start, end): tiền phòng của đơn đăng ký và hóa đơn phát sinh. */
    public List<PaidAmount> findPaidAmounts(OffsetDateTime start, OffsetDateTime end) {
        List<PaidAmount> registrations = entityManager.createQuery("""
                        select new fit.se.smartdormitorymanagementsystemserver.repository.AdminDashboardQueryRepository$PaidAmount(
                            r.paidAt, r.totalAmount)
                        from Registration r
                        where r.status in :statuses and r.paidAt >= :start and r.paidAt < :end""", PaidAmount.class)
                .setParameter("statuses", PAID_REGISTRATION_STATUSES)
                .setParameter("start", start)
                .setParameter("end", end)
                .getResultList();
        List<PaidAmount> bills = entityManager.createQuery("""
                        select new fit.se.smartdormitorymanagementsystemserver.repository.AdminDashboardQueryRepository$PaidAmount(
                            b.paidAt, b.amount)
                        from Bill b
                        where b.status = :paid and b.paidAt >= :start and b.paidAt < :end""", PaidAmount.class)
                .setParameter("paid", BillStatus.PAID)
                .setParameter("start", start)
                .setParameter("end", end)
                .getResultList();
        return java.util.stream.Stream.concat(registrations.stream(), bills.stream()).toList();
    }

    /** Tiền chờ thanh toán phát sinh trong kỳ: đơn đăng ký chưa trả + hóa đơn chưa tới hạn. */
    public BigDecimal sumPendingInRange(OffsetDateTime start, OffsetDateTime end, OffsetDateTime now) {
        BigDecimal registrations = entityManager.createQuery("""
                        select coalesce(sum(r.totalAmount), 0) from Registration r
                        where r.status = :pendingPayment and r.createdAt >= :start and r.createdAt < :end""",
                        BigDecimal.class)
                .setParameter("pendingPayment", RegistrationStatus.PENDING_PAYMENT)
                .setParameter("start", start)
                .setParameter("end", end)
                .getSingleResult();
        BigDecimal bills = entityManager.createQuery("""
                        select coalesce(sum(b.amount), 0) from Bill b
                        where b.status = :pending and b.createdAt >= :start and b.createdAt < :end
                          and (b.dueDate is null or b.dueDate >= :now)""", BigDecimal.class)
                .setParameter("pending", BillStatus.PENDING)
                .setParameter("start", start)
                .setParameter("end", end)
                .setParameter("now", now)
                .getSingleResult();
        return registrations.add(bills);
    }

    /** Hóa đơn phát sinh trong kỳ đã quá hạn mà chưa thanh toán. */
    public BigDecimal sumOverdueInRange(OffsetDateTime start, OffsetDateTime end, OffsetDateTime now) {
        return entityManager.createQuery("""
                        select coalesce(sum(b.amount), 0) from Bill b
                        where b.status = :pending and b.createdAt >= :start and b.createdAt < :end
                          and b.dueDate < :now""", BigDecimal.class)
                .setParameter("pending", BillStatus.PENDING)
                .setParameter("start", start)
                .setParameter("end", end)
                .setParameter("now", now)
                .getSingleResult();
    }

    /** Đơn đã thanh toán, chờ cán bộ duyệt xếp phòng. */
    public long countRegistrationsAwaitingApproval() {
        return entityManager.createQuery(
                        "select count(r) from Registration r where r.status = :paid", Long.class)
                .setParameter("paid", RegistrationStatus.PAID)
                .getSingleResult();
    }

    public long countOpenRoomTransfers() {
        return countByStatuses("RoomTransferRequest", OPEN_TRANSFER_STATUSES);
    }

    public long countOpenRoomCheckouts() {
        return countByStatuses("RoomCheckoutRequest", OPEN_CHECKOUT_STATUSES);
    }

    public long countOpenMaintenanceRequests() {
        return countByStatuses("SupportMaintenanceRequest", OPEN_MAINTENANCE_STATUSES);
    }

    /** Sinh viên đang ở có thời hạn lưu trú kết thúc trong [today, until]. */
    public long countResidentsExpiringBetween(LocalDate today, LocalDate until) {
        return entityManager.createQuery("""
                        select count(s) from Student s
                        where s.endDate >= :today and s.endDate <= :until
                          and s.id in (select b.studentId from Bed b where b.status = :occupied)""", Long.class)
                .setParameter("today", today)
                .setParameter("until", until)
                .setParameter("occupied", BedStatus.OCCUPIED)
                .getSingleResult();
    }

    public long countUnresolvedIncidents() {
        return entityManager.createQuery(
                        "select count(i) from IotIncident i where i.status <> :resolved", Long.class)
                .setParameter("resolved", IotIncidentStatus.RESOLVED)
                .getSingleResult();
    }

    /** Sự cố chưa xử lý xong, mức nguy hiểm trước, mới nhất trước. */
    public List<IotIncident> findTopUnresolvedIncidents(int limit) {
        return entityManager.createQuery("""
                        select i from IotIncident i
                        where i.status <> :resolved
                        order by case i.severity
                                    when fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity.DANGER then 0
                                    when fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity.WARNING then 1
                                    else 2 end,
                                 i.lastDetectedAt desc""", IotIncident.class)
                .setParameter("resolved", IotIncidentStatus.RESOLVED)
                .setMaxResults(limit)
                .getResultList();
    }

    /** Đợt có thời gian đăng ký bao trùm {@code now}; trạng thái đóng sớm/hủy được lọc ở service. */
    public List<RegistrationCampaign> findCampaignsInWindow(OffsetDateTime now) {
        return entityManager.createQuery("""
                        select c from RegistrationCampaign c
                        where c.registrationStart <= :now and c.registrationEnd > :now
                        order by c.registrationEnd""", RegistrationCampaign.class)
                .setParameter("now", now)
                .getResultList();
    }

    private long countByStatuses(String entity, Collection<? extends Enum<?>> statuses) {
        return entityManager.createQuery(
                        "select count(e) from " + entity + " e where e.status in :statuses", Long.class)
                .setParameter("statuses", statuses)
                .getSingleResult();
    }
}
