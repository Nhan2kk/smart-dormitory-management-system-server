package fit.se.smartdormitorymanagementsystemserver.dto.stayterm;

/** Bộ lọc tìm kỳ lưu trú; status: UPCOMING | IN_TERM | ENDED | ALL. */
public record StayTermSearchRequest(
        Integer page,
        Integer size,
        String keyword,
        String academicYear,
        String status,
        String sortBy,
        String sortDirection) {}
