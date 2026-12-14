package fit.se.smartdormitorymanagementsystemserver.service.roomutility;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import fit.se.smartdormitorymanagementsystemserver.dto.roomutility.RoomUtilityDtos.ManagementSearch;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

/** Phân trang và thứ tự của danh sách hóa đơn điện nước ở màn BQL. */
class RoomUtilityBillQueryTest {

    @Test
    void defaultsToFirstPageNewestPeriodFirst() {
        var pageable = query(search(null, null, null, null)).pageable();

        assertEquals(0, pageable.getPageNumber());
        assertEquals(20, pageable.getPageSize());
        assertEquals(Sort.by(Sort.Direction.DESC, "periodTo").and(Sort.by("id")), pageable.getSort());
    }

    @Test
    void mapsTableColumnToProperty() {
        var pageable = query(search(2, 50, "period", "asc")).pageable();

        assertEquals(2, pageable.getPageNumber());
        assertEquals(50, pageable.getPageSize());
        assertEquals(Sort.by(Sort.Direction.ASC, "periodTo").and(Sort.by("id")), pageable.getSort());
    }

    @Test
    void rejectsUnknownSortColumn() {
        assertThrows(ApiException.class, () -> query(search(0, 20, "memberIds", "asc")).pageable());
    }

    private static RoomUtilityBillQuery query(ManagementSearch search) {
        return new RoomUtilityBillQuery(search, Optional.empty(), Instant.now());
    }

    private static ManagementSearch search(Integer page, Integer size, String sortBy, String direction) {
        return new ManagementSearch(null, false, null, null, null, page, size, sortBy, direction);
    }
}
