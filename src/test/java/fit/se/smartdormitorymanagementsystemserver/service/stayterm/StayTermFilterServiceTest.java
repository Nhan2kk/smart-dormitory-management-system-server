package fit.se.smartdormitorymanagementsystemserver.service.stayterm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.StayTerm;
import fit.se.smartdormitorymanagementsystemserver.repository.StayTermRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

/** Ô lọc kỳ lưu trú: kỳ chọn sẵn khi mở màn và khoảng ngày của kỳ. */
class StayTermFilterServiceTest {
    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDate TODAY = LocalDate.now(VIETNAM_ZONE);

    private final StayTermRepository repository = mock(StayTermRepository.class);
    private final StayTermFilterService service = new StayTermFilterService(repository);

    @Test
    void defaultsToTermInProgress() {
        StayTerm upcoming = term("up", TODAY.plusMonths(6), TODAY.plusMonths(10));
        StayTerm current = term("now", TODAY.minusMonths(1), TODAY.plusMonths(3));
        StayTerm ended = term("old", TODAY.minusMonths(8), TODAY.minusMonths(2));
        givenTerms(upcoming, current, ended);

        var options = service.options();

        assertEquals("now", options.defaultStayTerm());
        assertEquals(List.of("UPCOMING", "IN_TERM", "ENDED"),
                options.terms().stream().map(item -> item.status()).toList());
    }

    @Test
    void defaultsToMostRecentEndedTermWhenNoneInProgress() {
        StayTerm upcoming = term("up", TODAY.plusMonths(1), TODAY.plusMonths(5));
        StayTerm recent = term("recent", TODAY.minusMonths(5), TODAY.minusDays(1));
        StayTerm older = term("older", TODAY.minusMonths(12), TODAY.minusMonths(6));
        givenTerms(upcoming, recent, older);

        assertEquals("recent", service.options().defaultStayTerm());
    }

    @Test
    void defaultsToNearestUpcomingTermWhenNoneStartedYet() {
        StayTerm later = term("later", TODAY.plusMonths(7), TODAY.plusMonths(11));
        StayTerm next = term("next", TODAY.plusMonths(1), TODAY.plusMonths(5));
        givenTerms(later, next);

        assertEquals("next", service.options().defaultStayTerm());
    }

    @Test
    void noDefaultWithoutTerms() {
        givenTerms();

        assertNull(service.options().defaultStayTerm());
    }

    @Test
    void blankOrAllMeansNoFilter() {
        assertTrue(service.window(null).isEmpty());
        assertTrue(service.window(" ").isEmpty());
        assertTrue(service.window("ALL").isEmpty());
    }

    @Test
    void unknownTermIsNotFound() {
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThrows(ApiException.class, () -> service.window("missing"));
    }

    @Test
    void windowCoversWholeDaysInVietnamTime() {
        LocalDate start = LocalDate.of(2026, 9, 1);
        LocalDate end = LocalDate.of(2027, 1, 31);
        when(repository.findById("t1")).thenReturn(Optional.of(term("t1", start, end)));

        StayTermWindow window = service.window("t1").orElseThrow();

        assertTrue(window.contains(start.atStartOfDay(VIETNAM_ZONE).toInstant()));
        assertTrue(window.contains(end.atTime(23, 59, 59).atZone(VIETNAM_ZONE).toInstant()));
        assertFalse(window.contains(start.atStartOfDay(VIETNAM_ZONE).minusSeconds(1).toInstant()));
        assertFalse(window.contains(end.plusDays(1).atStartOfDay(VIETNAM_ZONE).toInstant()));
        assertFalse(window.contains(null));
    }

    /** Kho trả các kỳ theo đúng thứ tự truyền vào (mới nhất trước). */
    private void givenTerms(StayTerm... terms) {
        when(repository.findAll(any(Sort.class))).thenReturn(List.of(terms));
    }

    private static StayTerm term(String id, LocalDate start, LocalDate end) {
        StayTerm term = new StayTerm();
        term.setId(id);
        term.setCode(id.toUpperCase());
        term.setName("Kỳ " + id);
        term.setStartDate(start);
        term.setEndDate(end);
        return term;
    }
}
