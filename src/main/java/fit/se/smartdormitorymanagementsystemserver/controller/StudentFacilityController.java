package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.building.BuildingResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.floor.FloorResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomResponse;
import fit.se.smartdormitorymanagementsystemserver.service.BuildingService;
import fit.se.smartdormitorymanagementsystemserver.service.FloorService;
import fit.se.smartdormitorymanagementsystemserver.service.RoomService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only room availability endpoints used by student registration and transfer flows. */
@RestController
@RequestMapping("/student/facilities")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('co_so_vat_chat.xem')")
public class StudentFacilityController {
    private final BuildingService buildingService;
    private final FloorService floorService;
    private final RoomService roomService;

    public StudentFacilityController(
            BuildingService buildingService,
            FloorService floorService,
            RoomService roomService) {
        this.buildingService = buildingService;
        this.floorService = floorService;
        this.roomService = roomService;
    }

    @GetMapping("/buildings")
    public ResponseEntity<PageResponse<BuildingResponse>> getBuildings(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(buildingService.getBuildings(page, size, keyword, status));
    }

    @GetMapping("/floors")
    public ResponseEntity<PageResponse<FloorResponse>> getFloors(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size,
            @RequestParam(required = false) String buildingId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        return ResponseEntity.ok(floorService.getFloors(page, size, buildingId, status, keyword));
    }

    @GetMapping("/rooms")
    public ResponseEntity<PageResponse<RoomResponse>> getRooms(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String buildingId,
            @RequestParam(required = false) String floorId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(roomService.getRooms(page, size, keyword, buildingId, floorId, status));
    }
}
