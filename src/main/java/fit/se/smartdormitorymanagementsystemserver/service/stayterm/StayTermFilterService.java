package fit.se.smartdormitorymanagementsystemserver.service.stayterm;

import fit.se.smartdormitorymanagementsystemserver.dto.stayterm.StayTermFilterOptionsResponse;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.StayTerm;
import fit.se.smartdormitorymanagementsystemserver.repository.StayTermRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lọc danh sách quản lý theo kỳ lưu trú: danh sách kỳ, kỳ mặc định và quy kỳ ra khoảng ngày. */
@Service
public class StayTermFilterService {
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String ALL = "all";

    private final StayTermRepository termRepository;

    /** Tạo service dùng kho kỳ lưu trú. */
    public StayTermFilterService(StayTermRepository termRepository) {
        this.termRepository = termRepository;
    }

    /** Các kỳ (mới nhất trước) và kỳ chọn sẵn khi mở màn. */
    @Transactional(readOnly = true)
    public StayTermFilterOptionsResponse options() {
        LocalDate today = LocalDate.now(VIETNAM_ZONE);
        List<StayTerm> terms = newestFirst();
        List<StayTermFilterOptionsResponse.Term> items = terms.stream()
                .map(term -> new StayTermFilterOptionsResponse.Term(
                        term.getId(), term.getCode(), term.getName(), term.getStartDate(), term.getEndDate(),
                        status(term, today)))
                .toList();
        return new StayTermFilterOptionsResponse(items, defaultTerm(terms, today).map(StayTerm::getId).orElse(null));
    }

    /**
     * Khoảng ngày của kỳ {@code stayTermId}; bỏ trống hoặc "all" thì không lọc (rỗng). Mã kỳ không tồn tại thì 404.
     */
    @Transactional(readOnly = true)
    public Optional<StayTermWindow> window(String stayTermId) {
        if (stayTermId == null || stayTermId.isBlank() || stayTermId.trim().equalsIgnoreCase(ALL)) {
            return Optional.empty();
        }
        StayTerm term = termRepository.findById(stayTermId.trim())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy kỳ lưu trú"));
        return Optional.of(new StayTermWindow(term.getStartDate(), term.getEndDate()));
    }

    /** Kỳ đang diễn ra; không có thì kỳ đã kết thúc gần nhất; chưa kỳ nào kết thúc thì kỳ sắp tới gần nhất. */
    private static Optional<StayTerm> defaultTerm(List<StayTerm> newestFirst, LocalDate today) {
        return newestFirst.stream()
                .filter(term -> term.contains(today))
                .findFirst()
                .or(() -> newestFirst.stream().filter(term -> term.getEndDate().isBefore(today)).findFirst())
                .or(() -> newestFirst.stream().reduce((newer, older) -> older));
    }

    /** Trạng thái kỳ theo ngày hôm nay. */
    private static String status(StayTerm term, LocalDate today) {
        if (today.isBefore(term.getStartDate())) {
            return "UPCOMING";
        }
        return today.isAfter(term.getEndDate()) ? "ENDED" : "IN_TERM";
    }

    /** Mọi kỳ, ngày bắt đầu giảm dần. */
    private List<StayTerm> newestFirst() {
        return termRepository.findAll(Sort.by(Sort.Direction.DESC, "startDate"));
    }
}
