package fit.se.smartdormitorymanagementsystemserver.dto.registration;

import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** DTO cho nhân viên đăng ký hộ sinh viên tại quầy khi đợt đăng ký đã đóng. */
public final class DeskRegistrationDtos {
    /** Lớp gom DTO, không tạo đối tượng. */
    private DeskRegistrationDtos() {}

    /** Đợt đã đóng nhưng còn trong kỳ lưu trú nên vẫn đăng ký hộ được. */
    public record DeskCampaign(String id, String code, String name, LocalDate stayStartDate, LocalDate stayEndDate) {
        /** Tạo dữ liệu trả về từ RegistrationCampaign. */
        public static DeskCampaign from(RegistrationCampaign campaign) {
            return new DeskCampaign(campaign.getId(), campaign.getCode(), campaign.getName(),
                    campaign.getStayStartDate(), campaign.getStayEndDate());
        }
    }

    /** Thông tin để nhân viên đối chiếu đúng sinh viên trước khi đăng ký. */
    public record DeskStudent(String studentCode, String fullName, String className, String faculty) {
        /** Tạo dữ liệu trả về từ Student. */
        public static DeskStudent from(Student student) {
            return new DeskStudent(student.getStudentCode(), student.getFullName(), student.getClassName(),
                    student.getFaculty());
        }
    }

    /** Sinh viên và đợt cần tìm giường trống. */
    public record DeskRoomSearch(
            @NotBlank(message = "Mã sinh viên không được để trống") String studentCode,
            @NotBlank(message = "Đợt đăng ký không được để trống") String campaignId) {}

    /** Giường chọn được; {@code availableFrom}: ngày trống của giường đang có người ở kỳ trước, null nếu đã trống. */
    public record DeskBed(String id, String code, LocalDate availableFrom) {}

    /** Phòng còn giường trống sinh viên ở được, kèm số tiền phải đóng nếu đăng ký hôm nay. */
    public record DeskRoom(
            String id, String code, String buildingName, String floorName,
            BigDecimal billedMonths, BigDecimal totalAmount, List<DeskBed> beds) {}

    /** Sinh viên vừa tra cứu và các phòng còn giường cho sinh viên đó. */
    public record DeskRoomOptions(DeskStudent student, List<DeskRoom> rooms) {}

    /** Yêu cầu đăng ký hộ. */
    public record DeskRegistrationRequest(
            @NotBlank(message = "Mã sinh viên không được để trống") String studentCode,
            @NotBlank(message = "Đợt đăng ký không được để trống") String campaignId,
            @NotBlank(message = "Giường không được để trống") String bedId) {}
}
