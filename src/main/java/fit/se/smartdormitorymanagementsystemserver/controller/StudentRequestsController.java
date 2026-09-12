package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.myrequests.StudentRequestSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.service.MyRequestsService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/student/requests")
@PreAuthorize("hasRole('STUDENT') and hasAnyAuthority('chuyen_phong.xem', 'tra_phong.xem', 'bao_tri.xem')")
public class StudentRequestsController {
    private final MyRequestsService myRequestsService;

    public StudentRequestsController(MyRequestsService myRequestsService) {
        this.myRequestsService = myRequestsService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<StudentRequestSummaryResponse>> getMine(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String fromDate,
            @RequestParam(required = false) String toDate) {
        return ResponseEntity.ok(myRequestsService.getMine(page, size, kind, keyword, fromDate, toDate));
    }
}
