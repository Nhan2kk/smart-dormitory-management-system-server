package fit.se.smartdormitorymanagementsystemserver.dto.stayterm;

import java.time.LocalDate;
import java.util.List;

/**
 * Giá trị cho ô lọc kỳ lưu trú ở các màn quản lý.
 *
 * @param terms            các kỳ, mới nhất trước
 * @param defaultStayTerm  kỳ chọn sẵn khi mở màn: kỳ đang diễn ra; không có thì kỳ đã kết thúc gần nhất; chưa kỳ
 *                         nào kết thúc thì kỳ sắp tới gần nhất; null khi chưa có kỳ nào
 */
public record StayTermFilterOptionsResponse(List<Term> terms, String defaultStayTerm) {

    /** Một kỳ trong ô lọc; status: UPCOMING | IN_TERM | ENDED. */
    public record Term(String id, String code, String name, LocalDate startDate, LocalDate endDate, String status) {}
}
