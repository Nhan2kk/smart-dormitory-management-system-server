package fit.se.smartdormitorymanagementsystemserver.dto.residency;

/** Bộ lọc cho số đếm hồ sơ theo loại; schoolYear dạng "2023-2024", bỏ trống hoặc "all" = mọi niên khóa. */
public record ResidencyRecordSummaryRequest(String studentId, String keyword, String schoolYear, String stayTermId) {
    /** Body rỗng: không lọc. */
    public static ResidencyRecordSummaryRequest defaults() {
        return new ResidencyRecordSummaryRequest(null, null, null, null);
    }
}
