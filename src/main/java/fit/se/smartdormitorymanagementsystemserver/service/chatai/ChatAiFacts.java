package fit.se.smartdormitorymanagementsystemserver.service.chatai;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Phát biểu tài chính chuẩn dựng thẳng từ dữ liệu có cấu trúc (không qua model), gửi kèm kết quả
 * công cụ trong trường {@code facts}. AI service dùng chúng để:
 * <ul>
 *   <li>đối chiếu mọi số tiền model nêu (kể cả 0 đ và số nhỏ);</li>
 *   <li>chặn khẳng định "không còn nợ" khi còn khoản {@link #OUTSTANDING} lớn hơn 0;</li>
 *   <li>thay câu trả lời không xác minh được bằng chính các câu này (đọc độc lập được trong lịch sử).</li>
 * </ul>
 */
public final class ChatAiFacts {
    /** Tổng tiền còn phải trả/còn phải thu: khẳng định "hết nợ" chỉ đúng khi tổng này bằng 0. */
    public static final String OUTSTANDING = "outstanding";
    /** Số tiền khác (đã trả, quá hạn, doanh thu...). */
    public static final String MONEY = "money";

    private final ChatAiDataShaper shaper;
    private final ArrayNode facts;
    private final boolean english;

    /** Danh sách dữ kiện (đã định dạng theo ngôn ngữ) gửi kèm câu trả lời. */
    public ChatAiFacts(ChatAiDataShaper shaper, String language) {
        this.shaper = shaper;
        this.facts = shaper.array();
        this.english = "en".equals(language);
    }

    /**
     * @param vietnamese mẫu câu tiếng Việt, {@code %s} là số tiền đã định dạng
     * @param english    mẫu câu tiếng Anh tương ứng
     */
    public ChatAiFacts add(String kind, Number amount, String vietnamese, String english) {
        BigDecimal value = amount == null ? BigDecimal.ZERO : new BigDecimal(amount.toString());
        ObjectNode fact = shaper.object();
        fact.put("kind", kind);
        fact.put("amount", value);
        fact.put("text", String.format(this.english ? english : vietnamese, money(value)));
        facts.add(fact);
        return this;
    }

    /** Các dữ kiện dạng JSON. */
    public ArrayNode toJson() {
        return facts;
    }

    /** Số tiền định dạng theo ngôn ngữ (VNĐ). */
    private String money(BigDecimal value) {
        NumberFormat format = NumberFormat.getIntegerInstance(english ? Locale.US : Locale.forLanguageTag("vi-VN"));
        String number = format.format(value);
        return english ? number + " VND" : number + " đ";
    }
}
