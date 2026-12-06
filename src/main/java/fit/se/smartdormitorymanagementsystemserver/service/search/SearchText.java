package fit.se.smartdormitorymanagementsystemserver.service.search;

import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Collectors;

/** Ghép các phần chữ của dòng phụ, bỏ phần trống. */
final class SearchText {
    private static final String SEPARATOR = " · ";

    /** Lớp tiện ích, không tạo đối tượng. */
    private SearchText() {}

    /** Nối các phần khác rỗng bằng " · ". */
    static String join(String... parts) {
        return Arrays.stream(parts)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(part -> !part.isEmpty())
                .collect(Collectors.joining(SEPARATOR));
    }
}
