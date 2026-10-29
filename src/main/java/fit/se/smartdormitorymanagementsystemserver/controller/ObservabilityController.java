package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.observability.ObservabilityDtos.*;
import fit.se.smartdormitorymanagementsystemserver.observability.ObservabilityService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Diagnostic reads deliberately remain available when the Redis rate-limit dependency is down. */
@RestController
@RequestMapping("/management/observability")
@PreAuthorize("hasRole('ADMIN')")
public class ObservabilityController {
    private final ObservabilityService service;

    public ObservabilityController(ObservabilityService service) { this.service = service; }

    @PostMapping("/rate-limit-events/search")
    public PageResponse<RateLimitEvent> events(@Valid @RequestBody(required = false) Search request) {
        return service.events(request);
    }

    @PostMapping("/redis-logs/search")
    public PageResponse<RedisLog> redisLogs(@Valid @RequestBody(required = false) Search request) {
        return service.redisLogs(request);
    }

    @PostMapping("/status")
    public Status status() { return service.status(); }
}
