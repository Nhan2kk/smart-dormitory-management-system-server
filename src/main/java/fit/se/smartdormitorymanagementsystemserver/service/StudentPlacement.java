package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.StudentStatus;
import fit.se.smartdormitorymanagementsystemserver.models.Bed;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Đồng bộ vị trí lưu trú hiện tại (tòa/tầng/phòng/giường) và thời gian lưu trú vào hồ sơ sinh viên — các cột
 * hiển thị ở "Chi tiết sinh viên" và danh sách người ở trong phòng.
 * <ul>
 *   <li>startDate: ngày bắt đầu lưu trú (ngày bắt đầu tính tiền phòng của biên bản nhận phòng đăng ký).</li>
 *   <li>endDate: ngày rời KTX — chỉ có giá trị sau khi trả phòng; đang ở thì để trống.</li>
 * </ul>
 */
final class StudentPlacement {
    private static final Pattern NUMBER = Pattern.compile("\\d+");

    /** Lớp tiện ích, không tạo đối tượng. */
    private StudentPlacement() {}

    /** Vào ở mới (đăng ký được duyệt): gán vị trí, ngày bắt đầu và xoá ngày kết thúc của lần ở trước. */
    static void startStay(Student student, Building building, Floor floor, Room room, Bed bed, LocalDate startDate) {
        moveTo(student, building, floor, room, bed);
        student.setStartDate(startDate);
        student.setEndDate(null);
    }

    /** Chuyển phòng: đổi vị trí, giữ ngày bắt đầu lưu trú (vẫn là cùng một đợt ở KTX). */
    static void moveTo(Student student, Building building, Floor floor, Room room, Bed bed) {
        student.setBuilding(building != null ? building.getName() : null);
        student.setFloor(floorNumber(floor));
        student.setRoomNumber(room != null ? room.getCode() : null);
        student.setBedNumber(bed != null ? bed.getCode() : null);
        student.setStatus(StudentStatus.ACTIVE);
    }

    /** Trả phòng: xoá vị trí, ghi ngày rời KTX. */
    static void endStay(Student student, LocalDate endDate) {
        student.setBuilding(null);
        student.setFloor(null);
        student.setRoomNumber(null);
        student.setBedNumber(null);
        student.setStatus(StudentStatus.INACTIVE);
        student.setEndDate(endDate);
    }

    /** Số tầng lấy từ ký hiệu ("T3", "3") hoặc tên tầng ("Tầng 3"); không đọc được thì để trống. */
    static Integer floorNumber(Floor floor) {
        if (floor == null) {
            return null;
        }
        for (String text : new String[] {floor.getSymbol(), floor.getName()}) {
            if (text == null) {
                continue;
            }
            Matcher matcher = NUMBER.matcher(text);
            if (matcher.find()) {
                try {
                    return Integer.valueOf(matcher.group());
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        }
        return null;
    }
}
