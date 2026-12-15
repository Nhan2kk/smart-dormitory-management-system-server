package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Phân khu nam/nữ khi chuyển phòng: tầng không phân khu hoặc đúng giới tính của sinh viên.
 *
 * <p>Dùng giới tính hiện tại của tầng ({@code floors.gender}), không dùng giới tính đặt riêng cho kỳ sau: sinh viên chỉ
 * có chỗ ở khi kỳ của mình đã bắt đầu và chuyển phòng có hiệu lực ngay khi duyệt. Kỳ mới bắt đầu thì
 * {@link TermGenderService#applyStartedTerms} đã chép giới tính của kỳ sang tầng, nên bước duyệt kiểm tra lại là đủ.
 */
@Component
public class TransferGenderPolicy {
    private final StudentCohortResolver cohortResolver;
    private final FloorRepository floorRepository;

    /** Tạo quy tắc phân khu khi chuyển phòng. */
    public TransferGenderPolicy(StudentCohortResolver cohortResolver, FloorRepository floorRepository) {
        this.cohortResolver = cohortResolver;
        this.floorRepository = floorRepository;
    }

    /**
     * Giới tính dùng để lọc danh sách phòng. Hồ sơ chưa có giới tính thì trả null (chỉ xem được tầng không phân khu);
     * mọi tầng đều đã phân khu thì báo lỗi để sinh viên biết cần cập nhật hồ sơ.
     */
    public Gender listingGender(Student student) {
        Gender gender = cohortResolver.genderOf(student);
        if (gender == null && !floorRepository.existsByGenderIsNull()) {
            throw genderMissing("Hồ sơ của bạn chưa có giới tính, vui lòng liên hệ BQL để cập nhật trước khi chuyển phòng");
        }
        return gender;
    }

    /** Điều kiện truy vấn: tầng không phân khu hoặc dành cho {@code studentGender} (null = chỉ tầng không phân khu). */
    static Predicate allowed(CriteriaBuilder cb, Path<Floor> floor, Gender studentGender) {
        Predicate unzoned = cb.isNull(floor.get("gender"));
        return studentGender == null ? unzoned : cb.or(unzoned, cb.equal(floor.get("gender"), studentGender));
    }

    /** Chặn sinh viên gửi yêu cầu tới phòng thuộc tầng khác giới tính. */
    public void requireForSubmit(Student student, Room desiredRoom) {
        require(student, desiredRoom,
                "Hồ sơ của bạn chưa có giới tính, vui lòng liên hệ BQL để cập nhật trước khi chuyển phòng");
    }

    /** Kiểm tra lại lúc BQL duyệt: phân khu của tầng hoặc hồ sơ sinh viên có thể đã đổi sau khi gửi yêu cầu. */
    public void requireForApproval(Student student, Room desiredRoom) {
        require(student, desiredRoom,
                "Hồ sơ sinh viên chưa có giới tính, vui lòng cập nhật hồ sơ trước khi duyệt chuyển phòng");
    }

    private void require(Student student, Room desiredRoom, String missingMessage) {
        Floor floor = desiredRoom.getFloor();
        Gender floorGender = floor != null ? floor.getGender() : null;
        if (floorGender == null) {
            return;
        }
        Gender studentGender = cohortResolver.genderOf(student);
        if (studentGender == null) {
            throw genderMissing(missingMessage);
        }
        if (studentGender != floorGender) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    floor.getName() + " của " + floor.getBuilding().getName() + " chỉ dành cho sinh viên "
                            + (floorGender == Gender.MALE ? "nam" : "nữ"),
                    "GENDER_MISMATCH", null);
        }
    }

    private static ApiException genderMissing(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, message, "GENDER_MISSING", null);
    }
}
