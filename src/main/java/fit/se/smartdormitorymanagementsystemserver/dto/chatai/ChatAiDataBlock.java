package fit.se.smartdormitorymanagementsystemserver.dto.chatai;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * Khối số liệu hiển thị dưới câu trả lời Chat AI. Spring Boot dựng trực tiếp từ kết quả công cụ
 * (không qua model) nên con số luôn đúng với dữ liệu hệ thống. Nhãn do frontend dịch theo
 * {@code titleKey} và {@code key} của từng cột/chỉ số.
 *
 * @param type   stats | table
 * @param scope  personal | management
 * @param format của chỉ số/cột: money | number | percent | date | datetime | status | text
 */
public record ChatAiDataBlock(
        String type,
        String titleKey,
        String scope,
        List<Stat> stats,
        List<Column> columns,
        List<Map<String, Object>> rows,
        long totalRows,
        OffsetDateTime generatedAt) {

    /** Một chỉ số trong khối dữ liệu (khóa, giá trị, định dạng hiển thị). */
    public record Stat(String key, Object value, String format) {}

    /** Một cột trong bảng dữ liệu (khóa, định dạng hiển thị). */
    public record Column(String key, String format) {}

    /** Khối dữ liệu dạng danh sách chỉ số. */
    public static ChatAiDataBlock stats(String titleKey, String scope, List<Stat> stats) {
        return new ChatAiDataBlock(
                "stats", titleKey, scope, stats, List.of(), List.of(), stats.size(), OffsetDateTime.now());
    }

    /** Khối dữ liệu dạng bảng (cột và dòng). */
    public static ChatAiDataBlock table(
            String titleKey, String scope, List<Column> columns, List<Map<String, Object>> rows, long totalRows) {
        return new ChatAiDataBlock(
                "table", titleKey, scope, List.of(), columns, rows, totalRows, OffsetDateTime.now());
    }
}
