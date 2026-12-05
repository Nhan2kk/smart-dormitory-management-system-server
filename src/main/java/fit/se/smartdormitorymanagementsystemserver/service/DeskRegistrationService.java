package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.DeskRegistrationDtos.DeskBed;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.DeskRegistrationDtos.DeskCampaign;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.DeskRegistrationDtos.DeskRegistrationRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.DeskRegistrationDtos.DeskRoom;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.DeskRegistrationDtos.DeskRoomOptions;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.DeskRegistrationDtos.DeskRoomSearch;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.DeskRegistrationDtos.DeskStudent;
import fit.se.smartdormitorymanagementsystemserver.dto.registration.RegistrationResponse;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.BuildingStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.RoomStatus;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Registration;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaignAudience;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationCampaignRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RegistrationRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Nhân viên đăng ký hộ sinh viên tại quầy khi đợt đã đóng mà còn giường trống. Bỏ qua thời gian đăng ký, và chỉ tiêu đã
 * hết thì tự nâng; công nợ, khóa, giới tính và phạm vi tòa vẫn kiểm tra như khi sinh viên tự đăng ký. Đơn tạo ra chờ
 * thanh toán, sinh viên nhận phòng theo luồng bình thường sau khi thanh toán.
 */
@Service
@RequiredArgsConstructor
public class DeskRegistrationService {
    private final RegistrationService registrationService;
    private final CampaignQuotaPolicy quotaPolicy;
    private final DormSettlementService dormSettlementService;
    private final StudentCohortResolver cohortResolver;
    private final BedAvailabilityService bedAvailability;
    private final TermBedPolicy termBedPolicy;
    private final TermGenderService termGenderService;
    private final CurrentUserService currentUserService;
    private final SnapshotLocationResolver locations;
    private final StudentRepository studentRepository;
    private final RegistrationCampaignRepository campaignRepository;
    private final RegistrationRepository registrationRepository;
    private final BedRepository bedRepository;

    /** Các đợt đã đóng còn đăng ký hộ được. */
    @Transactional(readOnly = true)
    public List<DeskCampaign> campaigns() {
        return campaignRepository
                .findClosedBeforeTermEnd(OffsetDateTime.now(ZoneOffset.UTC), RegistrationService.today())
                .stream().map(DeskCampaign::from).toList();
    }

    /** Phòng còn giường trống cho sinh viên; sinh viên không đủ điều kiện đăng ký thì báo lỗi ngay. */
    @Transactional
    public DeskRoomOptions findRooms(DeskRoomSearch request) {
        Student student = requireStudent(request.studentCode());
        RegistrationCampaign campaign = campaignRepository.findById(request.campaignId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy đợt đăng ký"));
        requireClosed(campaign);
        requireEligible(student, campaign);
        Map<String, LocalDate> preBookable = termBedPolicy.preBookableBeds(campaign);
        Map<String, List<Bed>> bedsByRoom = selectableBeds(student, campaign, preBookable.keySet()).stream()
                .collect(Collectors.groupingBy(
                        bed -> bed.getRoom().getId(), LinkedHashMap::new, Collectors.toList()));
        List<DeskRoom> rooms = bedsByRoom.values().stream()
                .map(beds -> toRoom(campaign, beds, preBookable))
                .toList();
        return new DeskRoomOptions(DeskStudent.from(student), rooms);
    }

    /** Tạo đơn chờ thanh toán cho sinh viên, giữ giường và báo cho sinh viên. */
    @Transactional
    public RegistrationResponse register(DeskRegistrationRequest request) {
        User staff = currentUserService.requireCurrentUser();
        Student student = requireStudent(request.studentCode());
        RegistrationCampaign campaign = registrationService.lockForRegistration(request.campaignId(), student);
        requireClosed(campaign);
        RegistrationCampaignAudience audience = requireEligible(student, campaign);
        Bed bed = bedRepository.findByIdForUpdate(request.bedId())
                .filter(DeskRegistrationService::isUsable)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.CONFLICT, "Giường không còn sử dụng được, vui lòng chọn giường khác"));
        quotaPolicy.makeRoom(campaign, audience, bed.getRoom().getBuilding());
        Registration saved = registrationService.reserve(student, campaign, audience, bed, null);
        registrationService.notifyStudent(saved, "SUBMITTED", "Ban quản lý đã đăng ký KTX cho bạn",
                registrationService.placeOf(saved) + ". " + RegistrationService.payBefore(saved), NotifyKind.INFO);
        registrationService.auditCreated(saved, staff);
        return RegistrationResponse.from(locations, saved);
    }

    /** Sinh viên có tài khoản đang hoạt động theo mã sinh viên; không thấy thì 404. */
    private Student requireStudent(String studentCode) {
        return studentRepository.findByStudentCodeIgnoreCase(studentCode.trim())
                .filter(User::isActive)
                .filter(student -> student.getDeletedAt() == null)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy sinh viên có mã " + studentCode.trim()));
    }

    /** Đợt phải đã đóng đăng ký, có kỳ lưu trú và kỳ chưa kết thúc. */
    static void requireClosed(RegistrationCampaign campaign) {
        if (!"CLOSED".equals(RegistrationCampaignService.status(campaign, OffsetDateTime.now(ZoneOffset.UTC)))) {
            throw new ApiException(HttpStatus.CONFLICT, "Chỉ đăng ký hộ được khi đợt đăng ký đã đóng");
        }
        if (!campaign.hasStayTerm() || !campaign.getStayEndDate().isAfter(RegistrationService.today())) {
            throw new ApiException(HttpStatus.CONFLICT, "Kỳ lưu trú của đợt đăng ký đã kết thúc");
        }
    }

    /** Sinh viên hết công nợ, chưa có đơn đang hoạt động và thuộc khóa của đợt; trả nhóm đối tượng của sinh viên. */
    private RegistrationCampaignAudience requireEligible(Student student, RegistrationCampaign campaign) {
        dormSettlementService.requireClearedForRegistration(student);
        registrationService.requireCanRegister(student.getId(), campaign);
        return registrationService.requireAudience(campaign, cohortResolver.cohortOf(student));
    }

    /**
     * Giường sinh viên chọn được: đang trống hoặc đặt trước được, đúng giới tính, trong phạm vi đợt, chưa ai giữ hay
     * đặt cho đợt này.
     */
    private List<Bed> selectableBeds(Student student, RegistrationCampaign campaign, Set<String> preBookableIds) {
        Gender gender = cohortResolver.genderOf(student);
        TermGenders termGenders = termGenderService.forCampaign(campaign);
        Set<String> bookedBedIds = registrationRepository
                .findByCampaign_IdAndStatusIn(campaign.getId(), TermBedPolicy.HOLDING_STATUSES).stream()
                .map(registration -> registration.getBed().getId())
                .collect(Collectors.toSet());
        return bedRepository
                .findSelectableBeds(
                        BedStatus.AVAILABLE, preBookableIds, RoomStatus.MAINTENANCE, BuildingStatus.ACTIVE)
                .stream()
                .filter(bed -> {
                    Floor floor = bed.getRoom().getFloor();
                    Gender floorGender = termGenders.of(floor);
                    return (floorGender == null || floorGender == gender)
                            && RegistrationService.inScope(campaign, floor.getBuilding())
                            && !bookedBedIds.contains(bed.getId())
                            && !bedAvailability.heldByOther(bed.getId(), student.getId());
                })
                .toList();
    }

    /** Giường thuộc phòng không bảo trì và tòa đang hoạt động. */
    private static boolean isUsable(Bed bed) {
        return bed.getRoom().getStatus() != RoomStatus.MAINTENANCE
                && bed.getRoom().getBuilding().getStatus() == BuildingStatus.ACTIVE;
    }

    /** Phòng của các giường, kèm số tiền tính theo ngày đăng ký hôm nay. */
    private static DeskRoom toRoom(
            RegistrationCampaign campaign, List<Bed> beds, Map<String, LocalDate> preBookable) {
        Room room = beds.get(0).getRoom();
        var price = RegistrationService.pricePreview(campaign, room, RegistrationService.today());
        return new DeskRoom(
                room.getId(), room.getCode(), room.getBuilding().getName(), room.getFloor().getName(),
                price.billedMonths(), price.totalAmount(),
                beds.stream()
                        .map(bed -> new DeskBed(bed.getId(), bed.getCode(), preBookable.get(bed.getId())))
                        .toList());
    }
}
