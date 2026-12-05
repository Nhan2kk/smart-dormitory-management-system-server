package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import java.util.Map;

/**
 * Giới tính tầng áp dụng cho một kỳ lưu trú: tầng có giới tính riêng của kỳ thì dùng giá trị đó (null = không phân
 * khu), còn lại dùng giới tính mặc định của tầng. {@link #NONE}: không theo kỳ (kỳ đã bắt đầu hoặc đợt không có kỳ),
 * mọi tầng dùng giới tính hiện tại.
 */
public final class TermGenders {
    /** Không có giới tính riêng theo kỳ. */
    public static final TermGenders NONE = new TermGenders(null, Map.of());

    private final String stayTermId;
    /** floorId → giới tính của kỳ; giá trị null hợp lệ (không phân khu) nên dùng containsKey. */
    private final Map<String, Gender> overrides;

    /** Tạo bảng tra giới tính cho kỳ {@code stayTermId}. */
    TermGenders(String stayTermId, Map<String, Gender> overrides) {
        this.stayTermId = stayTermId;
        this.overrides = overrides;
    }

    /** Kỳ đang tra; null với {@link #NONE}. */
    public String stayTermId() {
        return stayTermId;
    }

    /** Kỳ có tầng đặt giới tính khác mặc định (client không dùng số giường trống theo giới tính mặc định được). */
    public boolean hasOverrides() {
        return !overrides.isEmpty();
    }

    /** Giới tính của tầng trong kỳ. */
    public Gender of(Floor floor) {
        return of(floor.getId(), floor.getGender());
    }

    /** Giới tính của tầng {@code floorId} trong kỳ; {@code defaultGender}: giới tính hiện tại của tầng. */
    public Gender of(String floorId, Gender defaultGender) {
        return overrides.containsKey(floorId) ? overrides.get(floorId) : defaultGender;
    }

    /** Tầng có giới tính riêng trong kỳ. */
    public boolean overridden(String floorId) {
        return overrides.containsKey(floorId);
    }
}
