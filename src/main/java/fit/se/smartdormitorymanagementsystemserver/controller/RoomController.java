package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.room.BedUpdateRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.service.RoomService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/management/rooms")
@PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.xem')")
public class RoomController {
    private final RoomService roomService;

    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<RoomResponse>> getRooms(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String buildingId,
            @RequestParam(required = false) String floorId,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(roomService.getRooms(page, size, keyword, buildingId, floorId, status));
    }

    @PostMapping({"/searchRequest", "/search"})
    public ResponseEntity<PageResponse<RoomResponse>> searchRooms(
            @Valid @RequestBody RoomSearchRequest request) {
        return ResponseEntity.ok(roomService.getRooms(
                request.page(),
                request.size(),
                request.keyword(),
                request.buildingId(),
                request.floorId(),
                request.status()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<RoomResponse> getRoomById(@PathVariable String id) {
        return ResponseEntity.ok(roomService.getRoomById(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<RoomResponse> createRoom(@Valid @RequestBody RoomRequest request) {
        return ResponseEntity.ok(roomService.createRoom(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<RoomResponse> updateRoom(
            @PathVariable String id, @Valid @RequestBody RoomRequest request) {
        return ResponseEntity.ok(roomService.updateRoom(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<Void> deleteRoom(@PathVariable String id) {
        roomService.deleteRoom(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{roomId}/beds/{bedId}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public ResponseEntity<RoomResponse> updateBed(
            @PathVariable String roomId,
            @PathVariable String bedId,
            @Valid @RequestBody BedUpdateRequest request) {
        return ResponseEntity.ok(roomService.updateBedStatus(roomId, bedId, request));
    }
}
