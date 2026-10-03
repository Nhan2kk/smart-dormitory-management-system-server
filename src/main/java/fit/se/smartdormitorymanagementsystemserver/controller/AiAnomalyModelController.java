package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.service.AiAnomalyModelClient;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** Xem và train lại model AI phát hiện bất thường điện/nước. */
@RestController
@RequestMapping("/management/ai/anomaly-models")
@RequiredArgsConstructor
public class AiAnomalyModelController {

    private final AiAnomalyModelClient aiAnomalyModelClient;
    private final CurrentUserService currentUserService;
    private final AuditLogService auditLogService;

    @PostMapping("/status")
    @PreAuthorize("hasRole('ADMIN') or hasAnyAuthority('iot.xem', 'ai.xem')")
    public ResponseEntity<JsonNode> getStatus() {
        return ResponseEntity.ok(aiAnomalyModelClient.getStatus());
    }

    @PostMapping("/retrain")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('iot.quan_ly')")
    public ResponseEntity<JsonNode> retrain() {
        User actor = currentUserService.requireCurrentUser();
        JsonNode job = aiAnomalyModelClient.retrain(actor.getUsername());
        auditLogService.recordSuccess(
                AuditLogService.AI_MODEL_CATEGORY,
                "RETRAIN_ANOMALY_MODEL",
                "Yêu cầu train lại model AI phát hiện bất thường điện nước",
                "AI_ANOMALY_MODEL",
                job.path("id").asText(),
                job.path("previousVersion").asText(),
                null,
                null,
                actor,
                Map.of("previousVersion", job.path("previousVersion").asText()));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(job);
    }
}
