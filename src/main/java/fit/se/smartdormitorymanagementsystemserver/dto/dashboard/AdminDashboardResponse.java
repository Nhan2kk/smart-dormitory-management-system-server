package fit.se.smartdormitorymanagementsystemserver.dto.dashboard;

import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Số liệu tổng quan cho dashboard admin.
 * {@code snapshot}, {@code buildings}, {@code pendingTasks} và sự cố là trạng thái tại thời điểm gọi;
 * {@code revenue}, {@code trend} và {@code payments} tính theo khoảng {@code from}–{@code to}.
 */
public record AdminDashboardResponse(
        OffsetDateTime generatedAt,
        String from,
        String to,
        String granularity,
        Campaign campaign,
        Snapshot snapshot,
        BigDecimal revenue,
        BigDecimal previousRevenue,
        boolean utilityAvailable,
        List<TrendPoint> trend,
        List<BuildingOccupancy> buildings,
        List<PendingTask> pendingTasks,
        Payments payments,
        long openIncidentCount,
        List<Incident> incidents,
        /** Cảnh báo kỳ lưu trú: kỳ sắp kết thúc chưa có đợt kế tiếp, yêu cầu Hết kỳ chưa kiểm tra. */
        TermAlerts termAlerts) {

    /** Cảnh báo kỳ ở sắp kết thúc trên bảng điều khiển. */
    public record TermAlerts(
            List<EndingTerm> endingWithoutNextCampaign,
            long uninspectedTermEndCount,
            long overdueTermEndCount) {
        /** Không có cảnh báo nào. */
        public static TermAlerts empty() {
            return new TermAlerts(List.of(), 0, 0);
        }
    }

    /** Kỳ trong khoảng nhắc theo mốc lớn nhất đã cấu hình, chưa có đợt kế tiếp. */
    public record EndingTerm(
            String campaignId, String code, String name, LocalDate stayEndDate, long daysLeft) {
    }

    /** Đợt đăng ký đang mở trên bảng điều khiển. */
    public record Campaign(String id, String name, OffsetDateTime endsAt) {
    }

    /** Số liệu tổng quan: giường, phòng, sinh viên, yêu cầu đang chờ. */
    public record Snapshot(
            long residents,
            long capacity,
            long vacantBeds,
            long maintenanceBeds,
            BigDecimal overdueAmount,
            long overdueStudents) {
    }

    /**
     * Một mốc trên biểu đồ; {@code timestamp} là {@code YYYY-MM-DDTHH:00} khi chia theo giờ, còn lại là
     * ngày bắt đầu của mốc ({@code YYYY-MM-DD}). Điện nước là {@code null} khi IoT service không phản hồi.
     */
    public record TrendPoint(
            String timestamp,
            BigDecimal revenue,
            Double electricity,
            Double water,
            BigDecimal previousRevenue,
            Double previousElectricity,
            Double previousWater) {
    }

    /** {@code available}: giường trống (AVAILABLE); sức chứa còn gồm giường bảo trì và đang giữ chỗ. */
    public record BuildingOccupancy(String building, long occupied, long available, long capacity) {
    }

    /** {@code id}: roomTransfers, roomCheckouts, maintenance, expiringRecords. */
    public record PendingTask(String id, long count) {
    }

    /** Tổng tiền đã thu, chờ thu, quá hạn. */
    public record Payments(BigDecimal paid, BigDecimal pending, BigDecimal overdue) {
    }

    /** Sự cố IoT gần đây trên bảng điều khiển. */
    public record Incident(
            String id,
            IotIncidentType type,
            IotIncidentSeverity severity,
            String roomCode,
            OffsetDateTime detectedAt) {
    }
}
