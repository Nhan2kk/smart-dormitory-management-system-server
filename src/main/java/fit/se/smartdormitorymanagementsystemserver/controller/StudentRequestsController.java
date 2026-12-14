package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.myrequests.DepartureCheckResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.myrequests.StudentRequestSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.myrequests.StudentRequestSummaryResponse;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.DepartureCheckService;
import fit.se.smartdormitorymanagementsystemserver.service.MyRequestsService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** API tổng hợp các yêu cầu của sinh viên (chuyển phòng, trả phòng, bảo trì). */
@RestController
@RequestMapping("/student/requests")
@PreAuthorize("hasRole('STUDENT') and hasAnyAuthority('chuyen_phong.xem', 'tra_phong.xem', 'bao_tri.xem')")
public class StudentRequestsController {
    private final MyRequestsService myRequestsService;
    private final DepartureCheckService departureCheckService;

    /** Tạo controller dùng service tổng hợp yêu cầu. */
    public StudentRequestsController(
            MyRequestsService myRequestsService, DepartureCheckService departureCheckService) {
        this.myRequestsService = myRequestsService;
        this.departureCheckService = departureCheckService;
    }

    /** Việc còn phải xử lý (bàn giao trưởng phòng, công nợ) trước khi gửi yêu cầu chuyển/trả phòng. */
    @PostMapping("/departure-check")
    public ResponseEntity<DepartureCheckResponse> departureCheck() {
        return ResponseEntity.ok(departureCheckService.mine());
    }

    /** Các yêu cầu của sinh viên theo loại, trạng thái; phân trang. */
    @ReadRateLimit(key = "studentRequests.getMine")
    @PostMapping("/search")
    public ResponseEntity<PageResponse<StudentRequestSummaryResponse>> getMine(
            @RequestBody(required = false) StudentRequestSearchRequest request) {
        StudentRequestSearchRequest filter = request == null ? StudentRequestSearchRequest.defaults() : request;
        return ResponseEntity.ok(myRequestsService.getMine(
                filter.page(), filter.size(), filter.kind(), filter.keyword(), filter.fromDate(), filter.toDate()));
    }
}
