package fit.se.smartdormitorymanagementsystemserver.service;

import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class StudentUtilitiesService {
    private final CurrentUserService currentUserService;
    private final ResidencyRecordService residencyRecordService;
    private final UtilityTelemetryClient telemetryClient;

    public StudentUtilitiesService(
            CurrentUserService currentUserService,
            ResidencyRecordService residencyRecordService,
            UtilityTelemetryClient telemetryClient) {
        this.currentUserService = currentUserService;
        this.residencyRecordService = residencyRecordService;
        this.telemetryClient = telemetryClient;
    }

    public String getMyUtilities(String month) {
        if (month == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Thiếu tháng cần xem");
        }
        YearMonth selectedMonth;
        try {
            selectedMonth = YearMonth.parse(month);
        } catch (DateTimeParseException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tháng phải có dạng YYYY-MM");
        }
        if (selectedMonth.getYear() < 2000 || selectedMonth.getYear() > 2100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Năm không hợp lệ");
        }

        String studentId = currentUserService.getCurrentStudent().getId();
        String roomCode = residencyRecordService.getCurrentOrThrow(studentId).roomCode();
        if (roomCode == null || roomCode.isBlank()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Sinh viên chưa có phòng hiện tại");
        }

        return telemetryClient.post("rooms/monthly-usage", Map.of(
                "roomCode", roomCode,
                "month", selectedMonth.getMonthValue(),
                "year", selectedMonth.getYear()));
    }
}
