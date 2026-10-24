package fit.se.smartdormitorymanagementsystemserver.dto.dashboard;

import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentType;
import java.math.BigDecimal;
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

    public record TermAlerts(
            List<EndingTerm> endingWithoutNextCampaign,
            long uninspectedTermEndCount,
            long overdueTermEndCount) {
        public static TermAlerts empty() {
            return new TermAlerts(List.of(), 0, 0);
        }
    }

    /** Kỳ còn ≤ 45 ngày kết thúc mà chưa có đợt kế tiếp — thẻ có nút "Tạo đợt kỳ sau". */
    public record EndingTerm(
            String campaignId, String code, String name, java.time.LocalDate stayEndDate, long daysLeft) {
    }

    public record Campaign(String id, String name, OffsetDateTime endsAt) {
    }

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

    public record Payments(BigDecimal paid, BigDecimal pending, BigDecimal overdue) {
    }

    public record Incident(
            String id,
            IotIncidentType type,
            IotIncidentSeverity severity,
            String roomCode,
            OffsetDateTime detectedAt) {
    }
}
