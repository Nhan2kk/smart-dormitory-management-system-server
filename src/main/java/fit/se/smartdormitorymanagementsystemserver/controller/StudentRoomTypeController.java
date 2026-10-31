package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos.Response;
import fit.se.smartdormitorymanagementsystemserver.dto.roomtype.RoomTypeDtos.Search;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.RoomTypeService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Bảng giá công khai cho sinh viên: chỉ loại phòng đang sử dụng. */
@RestController
@RequestMapping("/student/room-types")
@PreAuthorize("hasRole('STUDENT')")
public class StudentRoomTypeController {
    private final RoomTypeService service;

    public StudentRoomTypeController(RoomTypeService service) {
        this.service = service;
    }

    @ReadRateLimit(key = "studentRoomType.search")
    @PostMapping("/search")
    public PageResponse<Response> search(@Valid @RequestBody Search request) {
        return service.search(request, true);
    }
}
