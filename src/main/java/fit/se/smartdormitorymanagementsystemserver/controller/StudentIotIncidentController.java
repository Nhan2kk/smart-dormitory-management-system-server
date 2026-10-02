package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotIncidentDetailsRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.iot.IotIncidentResponse;
import fit.se.smartdormitorymanagementsystemserver.service.IotIncidentService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/student/iot-incidents")
@PreAuthorize("hasRole('STUDENT')")
public class StudentIotIncidentController {
    private final IotIncidentService service;

    public StudentIotIncidentController(IotIncidentService service) {
        this.service = service;
    }

    @PostMapping("/details")
    public ResponseEntity<IotIncidentResponse> details(@Valid @RequestBody IotIncidentDetailsRequest request) {
        return ResponseEntity.ok(service.getStudentIncidentById(request.id()));
    }
}
