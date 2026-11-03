package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bàn giao giường cho đơn theo kỳ vào ngày bắt đầu ở (mục 7.2 đặc tả):
 * <ul>
 *   <li>Gia hạn cùng giường: không giải phóng giường, không tạo biên bản; đơn kỳ cũ COMPLETED, hồ sơ lưu trú ghi
 *       bản ghi mới với kỳ mới.</li>
 *   <li>Giường đã trống (hoặc đang giữ chỗ cho chính sinh viên): chuyển Đang sử dụng, cập nhật hồ sơ sinh viên.</li>
 *   <li>Giường còn người cũ: đánh dấu chờ bàn giao, báo BQL và sinh viên (một lần); lần chạy sau thử lại.</li>
 * </ul>
 */
@Component
public class StayTermHandover {
    private final SnapshotLocationResolver locations;

    private final EntityReferenceResolver references;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final RegistrationRepository registrationRepository;
    private final BedRepository bedRepository;
    private final StudentRepository studentRepository;
    private final ResidencyRecordService residencyRecordService;
    private final BusinessNotifier notifier;
    private final AuditLogService auditLogService;

    /** Tạo bộ bàn giao giường khi bắt đầu kỳ ở. */
    public StayTermHandover(SnapshotLocationResolver locations, EntityReferenceResolver references,
            RegistrationRepository registrationRepository,
            BedRepository bedRepository,
            StudentRepository studentRepository,
            ResidencyRecordService residencyRecordService,
            BusinessNotifier notifier,
            AuditLogService auditLogService) {
        this.locations = locations;
        this.references = references;
        this.registrationRepository = registrationRepository;
        this.bedRepository = bedRepository;
        this.studentRepository = studentRepository;
        this.residencyRecordService = residencyRecordService;
        this.notifier = notifier;
        this.auditLogService = auditLogService;
    }

    /** @return true nếu đã bàn giao xong. */
    @Transactional
    public boolean handOver(Registration registration) {
        if (registration.getBedHandedOverAt() != null || registration.getStatus() != RegistrationStatus.APPROVED) {
            return registration.getBedHandedOverAt() != null;
        }
        Bed bed = registration.getBed();
        String studentId = registration.studentId();
        List<Registration> previousOnBed = registrationRepository
                .findByBedIdAndStatusIn(bed.getId(), List.of(RegistrationStatus.APPROVED)).stream()
                .filter(other -> !other.getId().equals(registration.getId())
                        && other.studentId().equals(studentId))
                .toList();
        boolean ownBed = studentId.equals(bed.studentId());
        boolean renewal = ownBed && bed.getStatus() == BedStatus.OCCUPIED && !previousOnBed.isEmpty();
        boolean wasPending = registration.isBedHandoverPending();

        if (!renewal && !ownBed && bed.getStatus() != BedStatus.AVAILABLE) {
            // Người cũ chưa trả phòng: giữ đơn chờ bàn giao.
            if (!wasPending) {
                registration.setBedHandoverPending(true);
                registrationRepository.save(registration);
                String place = placeOf(registration);
                notifier.staff("REGISTRATION", registration.getId(), "BED_HANDOVER_PENDING",
                        "Giường chưa bàn giao cho kỳ sau",
                        "Giường " + bed.getCode() + " (" + place + ") chưa được bàn giao cho sinh viên kỳ sau. Vui lòng"
                                + " xử lý trả phòng của người cũ hoặc đổi giường cho sinh viên mới.",
                        NotifyKind.WARNING, NotificationPriority.IMPORTANT, "/registrations/applications");
                notifier.student("REGISTRATION", registration.getId(), "BED_HANDOVER_PENDING", studentId,
                        "Giường chưa sẵn sàng",
                        "Giường " + place + " chưa được bàn giao do người ở kỳ trước chưa hoàn tất trả phòng. BQL sẽ"
                                + " thông báo khi giường sẵn sàng.",
                        NotifyKind.WARNING, NotificationPriority.IMPORTANT, "/student/check-in");
                audit(registration, "CHO_BAN_GIAO_GIUONG", "Giường chưa bàn giao cho sinh viên kỳ sau", false);
            }
            return false;
        }

        if (renewal) {
            // Gia hạn cùng giường: đơn kỳ cũ hết hiệu lực, giường giữ nguyên.
            previousOnBed.stream()
                    .filter(previous -> previous.getStayEndDate() == null
                            || previous.getStayEndDate().isBefore(registration.getStayStartDate()))
                    .forEach(previous -> previous.setStatus(RegistrationStatus.COMPLETED));
            registrationRepository.saveAll(previousOnBed);
        } else {
            bed.setStatus(BedStatus.OCCUPIED);
            bed.setStudent(references.student(studentId));
            bedRepository.save(bed);
            studentRepository.findById(studentId).ifPresent(student -> {
                boolean residing = student.getEndDate() == null && student.getBuilding() != null;
                if (residing) {
                    StudentPlacement.moveTo(student, locations.building(registration.getLocationSnapshot()), locations.floor(registration.getLocationSnapshot()),
                            registration.getRoom(), bed);
                } else {
                    StudentPlacement.startStay(student, locations.building(registration.getLocationSnapshot()), locations.floor(registration.getLocationSnapshot()),
                            registration.getRoom(), bed, registration.getStayStartDate());
                }
                studentRepository.save(student);
            });
        }
        residencyRecordService.recordNewStay(studentId, registration.getId(), locations.building(registration.getLocationSnapshot()),
                locations.floor(registration.getLocationSnapshot()), registration.getRoom(), bed);
        registration.setBedHandoverPending(false);
        registration.setBedHandedOverAt(OffsetDateTime.now(ZoneOffset.UTC));
        registrationRepository.save(registration);

        String end = registration.getStayEndDate().format(DATE);
        if (renewal) {
            notifier.student("REGISTRATION", registration.getId(), "TERM_RENEWED", studentId,
                    "Bắt đầu kỳ lưu trú mới",
                    "Bạn tiếp tục ở giường " + placeOf(registration) + ", ngày hết hạn ở mới: " + end + ".",
                    NotifyKind.SUCCESS, NotificationPriority.NORMAL, "/student/residency");
        } else if (wasPending) {
            notifier.student("REGISTRATION", registration.getId(), "BED_HANDED_OVER", studentId,
                    "Giường đã sẵn sàng",
                    "Giường " + placeOf(registration) + " đã được bàn giao. Bạn có thể nhận phòng.",
                    NotifyKind.SUCCESS, NotificationPriority.IMPORTANT, "/student/check-in");
        }
        audit(registration, renewal ? "GIA_HAN_CUNG_GIUONG" : "BAN_GIAO_GIUONG",
                renewal ? "Gia hạn kỳ lưu trú cùng giường" : "Bàn giao giường cho đơn theo kỳ", true);
        return true;
    }

    /** Ghi nhật ký hệ thống về bàn giao giường của đơn. */
    private void audit(Registration registration, String action, String description, boolean handedOver) {
        Map<String, Object> after = new HashMap<>();
        after.put("bedId", registration.getBed().getId());
        after.put("stayStartDate", String.valueOf(registration.getStayStartDate()));
        after.put("handedOver", handedOver);
        auditLogService.recordSuccessAfterCommit(AuditLogService.REGISTRATION_CATEGORY, action, description,
                "REGISTRATION", registration.getId(), registration.getId(), null, after, null,
                Map.of("actor", "system"));
    }

    /** Mô tả chỗ ở: tòa · phòng · giường. */
    String placeOf(Registration registration) {
        return locations.building(registration.getLocationSnapshot()).getName() + " · Phòng " + registration.getRoom().getCode()
                + " · Giường " + registration.getBed().getCode();
    }
}
