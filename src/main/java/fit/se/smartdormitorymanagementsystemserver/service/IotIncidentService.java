package fit.se.smartdormitorymanagementsystemserver.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import fit.se.smartdormitorymanagementsystemserver.common.persistence.EntityReferenceResolver;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotIncidentIngestRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotIncidentResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.ResolveIncidentRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentSeverity;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.IotIncidentVerdict;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationPriority;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifyKind;
import fit.se.smartdormitorymanagementsystemserver.enums.NotifySourceType;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.IotDevice;
import fit.se.smartdormitorymanagementsystemserver.models.IotIncident;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.IotDeviceRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.IotIncidentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.NotifyRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.ResidencyRecordRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Quản lý sự cố IoT: tiếp nhận từ IoT Service, gộp, thông báo, tiếp nhận, giải quyết và đo độ chính xác AI. */
@Slf4j
@Service
@RequiredArgsConstructor
public class IotIncidentService {
    private final EntityReferenceResolver references;
    /** Dưới số kết luận này thì precision thực tế chưa đáng tin để hiển thị. */
    private static final int MIN_VERDICTS_FOR_ACCURACY = 20;


    private final IotIncidentRepository iotIncidentRepository;
    private final NotifyRepository notifyRepository;
    private final CurrentUserService currentUserService;
    private final PlatformTransactionManager transactionManager;
    private final IotDeviceRepository iotDeviceRepository;
    private final RoomRepository roomRepository;
    private final ResidencyRecordRepository residencyRecordRepository;
    private final UserRepository userRepository;
    private final NotifyService notifyService;
    private final IotRealtimePublisher realtimePublisher;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    /**
     * Tiếp nhận sự cố (chống trùng theo eventId; gộp vào sự cố đang mở cùng phòng/loại), thông báo BQL và sinh viên.
     */
    @Transactional
    public IotIncidentResponse ingestIncident(IotIncidentIngestRequest request) {
        log.info("Processing IoT incident ingest event: eventId={}, deviceId={}, roomCode={}",
                request.getEventId(), request.getDeviceId(), request.getRoomCode());

        // Validate device exists and room assignment
        Optional<IotDevice> deviceOpt = iotDeviceRepository.findByDeviceId(request.getDeviceId());
        if (deviceOpt.isPresent()) {
            IotDevice dev = deviceOpt.get();
            if (dev.getRoomCode() != null && !dev.getRoomCode().equalsIgnoreCase(request.getRoomCode())) {
                log.warn("Device-room mismatch detected: deviceId={} is assigned to room {}, but reported for room {}. Overriding roomCode.",
                        request.getDeviceId(), dev.getRoomCode(), request.getRoomCode());
                request.setRoomCode(dev.getRoomCode());
            }
            request.setDataSource("SIMULATED".equalsIgnoreCase(request.getDataSource())
                    ? "SIMULATED" : "REAL");
        } else if (!"SIMULATED".equalsIgnoreCase(request.getDataSource())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Thiết bị IoT chưa đăng ký: " + request.getDeviceId());
        }

        // Retries of the same event and reading must not inflate occurrenceCount.
        Optional<IotIncident> existing = iotIncidentRepository.findByEventId(request.getEventId());
        if (existing.isPresent()) {
            log.info("Event {} already exists. Merging only new evidence.", request.getEventId());
            return mergeIntoIncident(existing.get(), request);
        }

        // Resolve room and roomId
        String roomCode = request.getRoomCode();
        String roomId = null;
        Optional<Room> roomOpt = roomRepository.findByCodeIgnoreCase(roomCode);
        if (roomOpt.isPresent()) {
            roomId = roomOpt.get().getId();
            roomCode = roomOpt.get().getCode();
        }

        // Bất thường kéo dài (vd. bồn cầu rò nhiều giờ) gửi lên mỗi giờ với eventId mới: gộp vào sự cố
        // cùng loại còn mở của phòng để BQL/sinh viên không bị thông báo lặp lại mỗi giờ.
        String resolvedRoomCode = roomCode;
        Optional<IotIncident> ongoing = iotIncidentRepository
                .findByRoomCodeAndStatusIn(resolvedRoomCode,
                        List.of(IotIncidentStatus.OPEN, IotIncidentStatus.ACKNOWLEDGED))
                .stream()
                .filter(incident -> incident.getType() == request.getType())
                .findFirst();
        if (ongoing.isPresent()) {
            log.info("Event {} merged into ongoing incident {} of room {}",
                    request.getEventId(), ongoing.get().getId(), resolvedRoomCode);
            return mergeIntoIncident(ongoing.get(), request);
        }

        // Serialize readingIds and reasons to JSON
        String readingIdsJson = null;
        String reasonsJson = null;
        try {
            if (request.getReadingIds() != null) {
                readingIdsJson = objectMapper.writeValueAsString(request.getReadingIds());
            }
            if (request.getReasons() != null) {
                reasonsJson = objectMapper.writeValueAsString(request.getReasons());
            }
        } catch (JsonProcessingException e) {
            log.error("Failed to serialize incident details to JSON", e);
        }

        OffsetDateTime detectedAt = request.getDetectedAt() != null
                ? request.getDetectedAt()
                : OffsetDateTime.now(ZoneOffset.UTC);

        IotIncident incident = IotIncident.builder()
                .eventId(request.getEventId())
                .deviceId(request.getDeviceId())
                .roomCode(roomCode)
                .room(references.room(roomId))
                .dataSource(request.getDataSource() != null ? request.getDataSource() : "REAL")
                .type(request.getType())
                .severity(request.getSeverity())
                .riskScore(request.getRiskScore())
                .ruleRisk(request.getRuleRisk())
                .mlElectricRisk(request.getMlElectricRisk())
                .mlWaterRisk(request.getMlWaterRisk())
                .status(IotIncidentStatus.OPEN)
                .firstDetectedAt(detectedAt)
                .lastDetectedAt(detectedAt)
                .occurrenceCount(1)
                .readingIdsJson(readingIdsJson)
                .reasonsJson(reasonsJson)
                .modelVersion(request.getModelVersion())
                .notificationStatus("PENDING")
                .build();

        incident = iotIncidentRepository.save(incident);

        scheduleAlertNotifications(incident.getId(), request.getReasons());

        IotIncidentResponse response = IotIncidentResponse.from(incident);

        broadcastAfterCommit(response);

        return response;
    }

    /** Gộp sự cố mới vào sự cố đang mở: nâng mức rủi ro/mức độ, cộng lý do; lên mức nguy hiểm thì thông báo lại. */
    private IotIncidentResponse mergeIntoIncident(IotIncident incident, IotIncidentIngestRequest request) {
        boolean wasDanger = incident.getSeverity() == IotIncidentSeverity.DANGER;
        if (request.getRiskScore() != null
                && (incident.getRiskScore() == null || request.getRiskScore() > incident.getRiskScore())) {
            incident.setRiskScore(request.getRiskScore());
        }
        if (request.getSeverity() != null && "DANGER".equalsIgnoreCase(request.getSeverity().name())) {
            incident.setSeverity(request.getSeverity());
        }

        boolean hasNewReading = false;
        if (request.getReadingIds() != null && !request.getReadingIds().isEmpty()) {
            try {
                List<String> currentIds = incident.getReadingIdsJson() != null
                        ? objectMapper.readValue(incident.getReadingIdsJson(),
                                new TypeReference<List<String>>() {})
                        : new ArrayList<>();
                for (String readingId : request.getReadingIds()) {
                    if (!currentIds.contains(readingId)) {
                        currentIds.add(readingId);
                        hasNewReading = true;
                    }
                }
                incident.setReadingIdsJson(objectMapper.writeValueAsString(currentIds));
            } catch (Exception e) {
                log.error("Failed to merge readingIds for existing incident", e);
            }
        }

        if (hasNewReading) {
            incident.setOccurrenceCount(incident.getOccurrenceCount() + 1);
            OffsetDateTime detectedAt = request.getDetectedAt() != null
                    ? request.getDetectedAt() : OffsetDateTime.now(ZoneOffset.UTC);
            if (incident.getLastDetectedAt() == null || detectedAt.isAfter(incident.getLastDetectedAt())) {
                incident.setLastDetectedAt(detectedAt);
            }
        }

        if (request.getReasons() != null && !request.getReasons().isEmpty()) {
            try {
                List<String> currentReasons = incident.getReasonsJson() != null
                        ? objectMapper.readValue(incident.getReasonsJson(),
                                new TypeReference<List<String>>() {})
                        : new ArrayList<>();
                for (String reason : request.getReasons()) {
                    if (!currentReasons.contains(reason)) {
                        currentReasons.add(reason);
                    }
                }
                incident.setReasonsJson(objectMapper.writeValueAsString(currentReasons));
            } catch (Exception e) {
                log.error("Failed to merge reasons for existing incident", e);
            }
        }

        incident = iotIncidentRepository.save(incident);
        boolean escalatedToDanger = !wasDanger && incident.getSeverity() == IotIncidentSeverity.DANGER;
        if ("FAILED".equalsIgnoreCase(incident.getNotificationStatus()) || escalatedToDanger) {
            scheduleAlertNotifications(incident.getId(), request.getReasons());
        }
        IotIncidentResponse response = IotIncidentResponse.from(incident);
        broadcastAfterCommit(response);
        return response;
    }

    /** Tự đóng các sự cố đang mở của phòng khi thiết bị báo chỉ số đã an toàn. */
    @Transactional
    public void autoResolveByRoom(String roomCode, String incidentType, String reason) {
        List<IotIncident> openIncidents = iotIncidentRepository.findByRoomCodeAndStatusIn(
                roomCode, List.of(IotIncidentStatus.OPEN, IotIncidentStatus.ACKNOWLEDGED));
        for (IotIncident incident : openIncidents) {
            boolean manualResolutionRequired = incident.getType().name().equals("LEAK_SUSPECTED")
                    || incident.getType().name().equals("SENSOR_ERROR")
                    || incident.getType().name().equals("DEVICE_OFFLINE");
            boolean matchingType = incidentType == null || incidentType.isBlank()
                    || incident.getType().name().equalsIgnoreCase(incidentType);
            if (!manualResolutionRequired && matchingType) {
                incident.setStatus(IotIncidentStatus.RESOLVED);
                incident.setResolutionNote("Tự động giải quyết (Auto-resolved): " + reason);
                incident.setResolvedAt(OffsetDateTime.now(ZoneOffset.UTC));
                iotIncidentRepository.save(incident);
                log.info("Auto-resolved incident {} for room {}", incident.getId(), roomCode);
                broadcastAfterCommit(IotIncidentResponse.from(incident));
            }
        }
    }

    /** Gửi thông báo sự cố sau khi giao dịch commit (giao dịch riêng). */
    private void scheduleAlertNotifications(String incidentId, List<String> reasons) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /** Gửi thông báo sự cố trong giao dịch mới. */
            @Override
            public void afterCommit() {
                TransactionTemplate transaction = new TransactionTemplate(transactionManager);
                transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
                try {
                    transaction.executeWithoutResult(status -> {
                        IotIncident committed = iotIncidentRepository.findById(incidentId).orElseThrow();
                        dispatchAlertNotifications(committed, reasons);
                        committed.setNotificationStatus("SENT");
                        iotIncidentRepository.save(committed);
                    });
                } catch (Exception exception) {
                    log.error("Failed to dispatch alert notifications for incident {}", incidentId, exception);
                    transaction.executeWithoutResult(status -> iotIncidentRepository.findById(incidentId)
                            .ifPresent(committed -> {
                                committed.setNotificationStatus("FAILED");
                                iotIncidentRepository.save(committed);
                            }));
                }
            }
        });
    }

    /** Đẩy sự cố realtime sau khi giao dịch commit. */
    private void broadcastAfterCommit(IotIncidentResponse response) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            /** Đẩy sự cố qua WebSocket; lỗi chỉ ghi log. */
            @Override
            public void afterCommit() {
                try {
                    realtimePublisher.publishIncident(response);
                } catch (Exception exception) {
                    log.error("Failed to broadcast incident {}", response.getId(), exception);
                }
            }
        });
    }

    /** Gửi thông báo sự cố tới nhân viên có quyền IoT và sinh viên đang ở phòng. */
    private void dispatchAlertNotifications(IotIncident incident, List<String> reasons) {
        Map<String, User> recipientMap = new LinkedHashMap<>();

        // 1. All active managers (ADMIN, EMPLOYEE)
        List<User> managers = userRepository.findByRoleInAndActiveTrue(List.of(UserRole.ADMIN, UserRole.EMPLOYEE));
        for (User manager : managers) {
            recipientMap.put(manager.getId(), manager);
        }

        // 2. Sinh viên đang cư trú trong phòng xảy ra sự cố.
        List<String> studentIds = residencyRecordRepository.findActiveStudentIdsByRoomCode(incident.getRoomCode());
        if (!studentIds.isEmpty()) {
            for (User student : userRepository.findByIdInAndActiveTrue(studentIds)) {
                recipientMap.put(student.getId(), student);
            }
        }

        List<User> recipients = new ArrayList<>(recipientMap.values());
        if (recipients.isEmpty()) {
            log.warn("No active recipients found for incident {}", incident.getId());
            return;
        }

        String title = String.format("[CẢNH BÁO IOT] Phát hiện %s tại phòng %s",
                incident.getType().name(), incident.getRoomCode());

        StringBuilder contentBuilder = new StringBuilder();
        contentBuilder.append(String.format("Mức độ: %s (Điểm rủi ro: %.2f)\n",
                incident.getSeverity().name(), incident.getRiskScore()));
        if (reasons != null && !reasons.isEmpty()) {
            contentBuilder.append("Nguyên nhân nhận diện:\n");
            for (String reason : reasons) {
                contentBuilder.append("• ").append(reason).append("\n");
            }
        }

        NotificationPriority priority = incident.getSeverity() == IotIncidentSeverity.DANGER
                ? NotificationPriority.URGENT
                : NotificationPriority.IMPORTANT;

        NotifyKind kind = incident.getSeverity() == IotIncidentSeverity.DANGER
                ? NotifyKind.DANGER
                : NotifyKind.WARNING;

        List<User> staffRecipients = recipients.stream().filter(user -> user.getRole() != UserRole.STUDENT).toList();
        List<User> studentRecipients = recipients.stream().filter(user -> user.getRole() == UserRole.STUDENT).toList();
        if (!staffRecipients.isEmpty()) notifyService.createSystemNotify(
                incident.getEventId(),
                title,
                contentBuilder.toString().trim(),
                kind,
                priority,
                "/management/iot-incidents/" + incident.getId(),
                true,
                staffRecipients
        );
        if (!studentRecipients.isEmpty()) notifyService.createSystemNotify(
                incident.getEventId(), title, contentBuilder.toString().trim(), kind, priority,
                "/student/iot-incidents/" + incident.getId(), true, studentRecipients);
    }

    /** Sự cố thuộc phòng sinh viên đang ở; không thì 404. */
    @Transactional(readOnly = true)
    public IotIncidentResponse getStudentIncidentById(String id) {
        String studentId = currentUserService.getCurrentStudent().getId();
        IotIncident incident = iotIncidentRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy sự cố"));
        if (!notifyRepository.existsBySourceTypeAndSourceIdAndRecipientId(
                NotifySourceType.SYSTEM, incident.getEventId(), studentId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy sự cố của bạn");
        }
        return IotIncidentResponse.from(incident);
    }

    /** Tìm sự cố theo phòng, trạng thái, mức độ. */
    @Transactional(readOnly = true)
    public PageResponse<IotIncidentResponse> searchIncidents(
            String roomCode, IotIncidentStatus status, IotIncidentSeverity severity, Pageable pageable) {
        Specification<IotIncident> specification = (root, query, cb) -> cb.conjunction();
        if (roomCode != null && !roomCode.isBlank()) {
            String normalizedRoomCode = roomCode.trim().toLowerCase(Locale.ROOT);
            specification = specification.and((root, query, cb) ->
                    cb.equal(cb.lower(root.get("roomCode")), normalizedRoomCode));
        }
        if (status != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }
        if (severity != null) {
            specification = specification.and((root, query, cb) -> cb.equal(root.get("severity"), severity));
        }
        Page<IotIncident> page = iotIncidentRepository.findAll(specification, pageable);
        return PageResponse.from(page.map(IotIncidentResponse::from));
    }

    /** Chi tiết sự cố; không thấy thì 404. */
    @Transactional(readOnly = true)
    public IotIncidentResponse getIncidentById(String id) {
        IotIncident incident = iotIncidentRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy sự cố IoT với ID: " + id));
        return IotIncidentResponse.from(incident);
    }

    /** Tiếp nhận sự cố đang mở, ghi người tiếp nhận. */
    @Transactional
    public IotIncidentResponse acknowledgeIncident(String id, User currentUser) {
        IotIncident incident = iotIncidentRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy sự cố IoT với ID: " + id));

        if (incident.getStatus() != IotIncidentStatus.OPEN) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Chỉ có thể tiếp nhận sự cố đang ở trạng thái OPEN. Trạng thái hiện tại: " + incident.getStatus());
        }

        incident.setStatus(IotIncidentStatus.ACKNOWLEDGED);
        incident.setAcknowledgedBy(references.user(currentUser.getId()));
        incident.setAcknowledgedAt(OffsetDateTime.now(ZoneOffset.UTC));
        incident = iotIncidentRepository.save(incident);

        IotIncidentResponse response = IotIncidentResponse.from(incident);
        realtimePublisher.publishIncident(response);
        return response;
    }

    /**
     * Độ chính xác thực tế từ kết luận của nhân viên: precision = sự cố thật / (sự cố thật + báo
     * nhầm). Trả theo 7 ngày, 30 ngày, toàn bộ và theo phiên bản model.
     */
    @Transactional(readOnly = true)
    public Map<String, Object> realAccuracy() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        List<IotIncident> all = iotIncidentRepository.findByVerdictIsNotNull();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("last7Days", verdictSummary(all.stream()
                .filter(item -> item.getResolvedAt() != null && item.getResolvedAt().isAfter(now.minusDays(7)))
                .toList()));
        result.put("last30Days", verdictSummary(all.stream()
                .filter(item -> item.getResolvedAt() != null && item.getResolvedAt().isAfter(now.minusDays(30)))
                .toList()));
        result.put("allTime", verdictSummary(all));
        Map<String, List<IotIncident>> byModel = new TreeMap<>();
        for (IotIncident item : all) {
            byModel.computeIfAbsent(String.valueOf(item.getModelVersion()), key -> new ArrayList<>()).add(item);
        }
        List<Map<String, Object>> models = new ArrayList<>();
        byModel.forEach((version, items) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("modelVersion", version);
            row.putAll(verdictSummary(items));
            models.add(row);
        });
        result.put("byModelVersion", models);
        result.put("minimumVerdicts", MIN_VERDICTS_FOR_ACCURACY);
        return result;
    }

    /** Khung giờ đã kết luận (báo nhầm / sự cố thật) gửi sang AI khi train lại. */
    @Transactional(readOnly = true)
    public List<Map<String, Object>> verdictFeedback() {
        return iotIncidentRepository
                .findByVerdictIn(List.of(IotIncidentVerdict.FALSE_ALARM, IotIncidentVerdict.TRUE_INCIDENT))
                .stream()
                .map(item -> {
                    Map<String, Object> window = new LinkedHashMap<>();
                    window.put("deviceId", item.getDeviceId());
                    window.put("start", item.getFirstDetectedAt().toString());
                    window.put("end", item.getLastDetectedAt().toString());
                    window.put("verdict", item.getVerdict().name());
                    return window;
                })
                .toList();
    }

    /** Số sự cố thật/báo nhầm/không rõ và độ chính xác. */
    private static Map<String, Object> verdictSummary(List<IotIncident> items) {
        long trueIncidents = items.stream().filter(i -> i.getVerdict() == IotIncidentVerdict.TRUE_INCIDENT).count();
        long falseAlarms = items.stream().filter(i -> i.getVerdict() == IotIncidentVerdict.FALSE_ALARM).count();
        long unknown = items.stream().filter(i -> i.getVerdict() == IotIncidentVerdict.UNKNOWN).count();
        long decided = trueIncidents + falseAlarms;
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("trueIncidents", trueIncidents);
        summary.put("falseAlarms", falseAlarms);
        summary.put("unknown", unknown);
        summary.put("total", items.size());
        summary.put("precision", decided == 0 ? null : Math.round(trueIncidents * 10000.0 / decided) / 10000.0);
        summary.put("enoughData", decided >= MIN_VERDICTS_FOR_ACCURACY);
        return summary;
    }

    /** Đóng sự cố kèm kết luận đúng/sai cảnh báo và ghi chú, ghi người giải quyết. */
    @Transactional
    public IotIncidentResponse resolveIncident(String id, ResolveIncidentRequest request, User currentUser) {
        IotIncident incident = iotIncidentRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Không tìm thấy sự cố IoT với ID: " + id));

        if (incident.getStatus() == IotIncidentStatus.RESOLVED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Sự cố này đã được xử lý xong trước đó");
        }

        incident.setStatus(IotIncidentStatus.RESOLVED);
        incident.setResolvedBy(references.user(currentUser.getId()));
        incident.setResolvedAt(OffsetDateTime.now(ZoneOffset.UTC));
        incident.setResolutionNote(request.getResolutionNote());
        incident.setVerdict(request.getVerdict());
        incident.setVerdictBy(references.user(currentUser.getId()));
        incident.setVerdictAt(incident.getResolvedAt());
        incident = iotIncidentRepository.save(incident);

        IotIncidentResponse response = IotIncidentResponse.from(incident);
        realtimePublisher.publishIncident(response);
        return response;
    }
}
