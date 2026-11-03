package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.CheckInStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.CheckInType;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomCheckoutStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.StudentStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.CheckInRecord;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RoomCheckoutRequest;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Trạng thái lưu trú hiển thị ở danh sách sinh viên (admin), suy ra từ hồ sơ sinh viên + đăng ký KTX + biên bản
 * nhận phòng + yêu cầu trả phòng. Thứ tự ưu tiên (trạng thái đầu tiên khớp được chọn):
 * <ol>
 *   <li>{@code checkout_pending} — Chờ trả phòng: có yêu cầu trả phòng chưa kết thúc.</li>
 *   <li>{@code awaiting_check_in} — Chờ nhận phòng: đăng ký đã duyệt, biên bản nhận phòng lần đầu còn chờ.</li>
 *   <li>{@code resident} — Đang lưu trú: đang có phòng và chưa hết hạn lưu trú.</li>
 *   <li>{@code registering} — Đang đăng ký: có đăng ký chờ thanh toán / đã thanh toán chờ duyệt.</li>
 *   <li>{@code checked_out} — Đã trả phòng.</li>
 *   <li>{@code not_registered} — Chưa đăng ký KTX: sinh viên chưa có thao tác nào với KTX.</li>
 * </ol>
 * {@link #resolve} (tính cho 1 trang) và {@link #filter} (lọc ở DB) phải giữ đúng cùng thứ tự này.
 */
@Component
public class StudentResidencyResolver {
    public static final String CHECKOUT_PENDING = "checkout_pending";
    public static final String AWAITING_CHECK_IN = "awaiting_check_in";
    public static final String RESIDENT = "resident";
    public static final String REGISTERING = "registering";
    public static final String CHECKED_OUT = "checked_out";
    public static final String NOT_REGISTERED = "not_registered";
    public static final List<String> ALL =
            List.of(CHECKOUT_PENDING, AWAITING_CHECK_IN, RESIDENT, REGISTERING, CHECKED_OUT, NOT_REGISTERED);

    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final List<RegistrationStatus> REGISTERING_STATUSES =
            List.of(RegistrationStatus.PENDING_PAYMENT, RegistrationStatus.PAID);
    private static final List<RoomCheckoutStatus> CHECKOUT_IN_PROGRESS = List.of(
            RoomCheckoutStatus.PENDING,
            RoomCheckoutStatus.INSPECTION_SCHEDULED,
            RoomCheckoutStatus.INSPECTED,
            RoomCheckoutStatus.AWAITING_SETTLEMENT);

    private final EntityManager entityManager;

    /** Tạo bộ xác định trạng thái lưu trú của sinh viên. */
    public StudentResidencyResolver(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /** Trạng thái lưu trú của từng sinh viên trong danh sách — 3 truy vấn cho cả trang, tránh N+1. */
    public Map<String, String> resolve(Collection<Student> students) {
        Map<String, String> result = new HashMap<>();
        if (students.isEmpty()) {
            return result;
        }
        List<String> ids = students.stream().map(Student::getId).toList();
        Set<String> checkoutPending = new HashSet<>(entityManager.createQuery(
                        "select distinct r.student.id from RoomCheckoutRequest r where r.student.id in :ids and "
                                + "(r.status in :inProgress or (r.status = :approved and r.vacatedAt is null))",
                        String.class)
                .setParameter("ids", ids)
                .setParameter("inProgress", CHECKOUT_IN_PROGRESS)
                .setParameter("approved", RoomCheckoutStatus.APPROVED)
                .getResultList());
        Set<String> awaitingCheckIn = new HashSet<>(entityManager.createQuery(
                        "select distinct c.registration.student.id from CheckInRecord c where c.registration.student.id in :ids "
                                + "and c.checkInType = :type and c.status = :pending and c.lockedAt is null",
                        String.class)
                .setParameter("ids", ids)
                .setParameter("type", CheckInType.REGISTRATION)
                .setParameter("pending", CheckInStatus.PENDING)
                .getResultList());
        Set<String> registering = new HashSet<>(entityManager.createQuery(
                        "select distinct r.student.id from Registration r where r.student.id in :ids "
                                + "and r.status in :statuses",
                        String.class)
                .setParameter("ids", ids)
                .setParameter("statuses", REGISTERING_STATUSES)
                .getResultList());
        LocalDate today = LocalDate.now(VIETNAM);
        for (Student student : students) {
            String id = student.getId();
            boolean expired = student.getEndDate() != null && student.getEndDate().isBefore(today);
            String status;
            if (checkoutPending.contains(id)) {
                status = CHECKOUT_PENDING;
            } else if (awaitingCheckIn.contains(id)) {
                status = AWAITING_CHECK_IN;
            } else if (student.getStatus() == StudentStatus.ACTIVE && student.getRoomNumber() != null && !expired) {
                status = RESIDENT;
            } else if (registering.contains(id)) {
                status = REGISTERING;
            } else if (student.getStatus() == StudentStatus.INACTIVE || expired) {
                status = CHECKED_OUT;
            } else {
                status = NOT_REGISTERED;
            }
            result.put(id, status);
        }
        return result;
    }

    /** Trạng thái lưu trú của một sinh viên. */
    public String resolve(Student student) {
        return resolve(List.of(student)).get(student.getId());
    }

    /** Điều kiện lọc ở DB tương ứng 1 trạng thái; null/"all" → không lọc. */
    public Specification<Student> filter(String residencyStatus) {
        if (residencyStatus == null || residencyStatus.isBlank() || residencyStatus.equalsIgnoreCase("all")) {
            return null;
        }
        String wanted = residencyStatus.trim().toLowerCase(Locale.ROOT);
        // Giá trị cũ "pending" (trước đây hiển thị "Chưa xếp phòng") = chưa đăng ký KTX.
        String target = wanted.equals("pending") ? NOT_REGISTERED : wanted;
        int index = ALL.indexOf(target);
        if (index < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Trạng thái lưu trú không hợp lệ");
        }
        return (root, query, cb) -> {
            LocalDate today = LocalDate.now(VIETNAM);
            List<Predicate> conditions = List.of(
                    activeCheckout(root, query, cb),
                    pendingCheckIn(root, query, cb),
                    resident(root, cb, today),
                    registering(root, query, cb),
                    // endDate NULL phải ra false (không phải NULL) để phép NOT phía sau vẫn đúng.
                    cb.or(cb.equal(root.get("status"), StudentStatus.INACTIVE),
                            cb.and(cb.isNotNull(root.get("endDate")),
                                    cb.lessThan(root.<LocalDate>get("endDate"), today))));
            // Khớp điều kiện của trạng thái cần lọc và không khớp mọi trạng thái ưu tiên cao hơn.
            Predicate[] parts = new Predicate[index + (index < conditions.size() ? 1 : 0)];
            for (int i = 0; i < index; i++) {
                parts[i] = cb.not(conditions.get(i));
            }
            if (index < conditions.size()) {
                parts[index] = conditions.get(index);
            }
            return parts.length == 0 ? cb.conjunction() : cb.and(parts);
        };
    }

    /** Điều kiện đang ở: hoạt động, có phòng, chưa hết hạn ở. */
    private Predicate resident(Root<Student> root, CriteriaBuilder cb, LocalDate today) {
        return cb.and(
                cb.equal(root.get("status"), StudentStatus.ACTIVE),
                cb.isNotNull(root.get("roomNumber")),
                cb.or(cb.isNull(root.get("endDate")), cb.greaterThanOrEqualTo(root.<LocalDate>get("endDate"), today)));
    }

    /** Điều kiện đang có yêu cầu trả phòng chưa rời giường. */
    private Predicate activeCheckout(Root<Student> root, CriteriaQuery<?> query, CriteriaBuilder cb) {
        Subquery<String> sub = query.subquery(String.class);
        Root<RoomCheckoutRequest> request = sub.from(RoomCheckoutRequest.class);
        sub.select(request.get("student").get("id")).where(
                cb.equal(request.get("student").get("id"), root.get("id")),
                cb.or(
                        request.get("status").in(CHECKOUT_IN_PROGRESS),
                        cb.and(cb.equal(request.get("status"), RoomCheckoutStatus.APPROVED),
                                cb.isNull(request.get("vacatedAt")))));
        return cb.exists(sub);
    }

    /** Điều kiện đang chờ xác nhận nhận phòng. */
    private Predicate pendingCheckIn(Root<Student> root, CriteriaQuery<?> query, CriteriaBuilder cb) {
        Subquery<String> sub = query.subquery(String.class);
        Root<CheckInRecord> record = sub.from(CheckInRecord.class);
        sub.select(record.get("registration").get("student").get("id")).where(
                cb.equal(record.get("registration").get("student").get("id"), root.get("id")),
                cb.equal(record.get("checkInType"), CheckInType.REGISTRATION),
                cb.equal(record.get("status"), CheckInStatus.PENDING),
                cb.isNull(record.get("lockedAt")));
        return cb.exists(sub);
    }

    /** Điều kiện đang có đơn đăng ký chưa xong. */
    private Predicate registering(Root<Student> root, CriteriaQuery<?> query, CriteriaBuilder cb) {
        Subquery<String> sub = query.subquery(String.class);
        Root<Registration> registration = sub.from(Registration.class);
        sub.select(registration.get("student").get("id")).where(
                cb.equal(registration.get("student").get("id"), root.get("id")),
                registration.get("status").in(REGISTERING_STATUSES));
        return cb.exists(sub);
    }
}
