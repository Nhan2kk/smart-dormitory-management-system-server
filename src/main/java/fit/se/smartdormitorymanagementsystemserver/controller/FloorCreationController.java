package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.floor.FloorRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.floor.FloorResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomRequest;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.RoomType;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomTypeRepository;
import fit.se.smartdormitorymanagementsystemserver.service.FloorService;
import fit.se.smartdormitorymanagementsystemserver.service.RoomService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Wizard tạo tầng: tạo tầng và toàn bộ phòng trong một transaction, mỗi phòng chọn một loại phòng. */
@RestController
@RequestMapping("/management/floors")
public class FloorCreationController {
    public record RoomDraft(@NotBlank String code, @NotBlank String roomTypeId, @DecimalMin("0") BigDecimal area) {}

    public record Request(@NotNull @Valid FloorRequest data, @NotNull @Size(max = 100) List<@Valid RoomDraft> rooms) {}

    private final FloorService floors;
    private final RoomService rooms;
    private final RoomTypeRepository roomTypes;

    public FloorCreationController(FloorService floors, RoomService rooms, RoomTypeRepository roomTypes) {
        this.floors = floors;
        this.rooms = rooms;
        this.roomTypes = roomTypes;
    }

    @PostMapping("/create-with-rooms")
    @Transactional
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('co_so_vat_chat.quan_ly')")
    public FloorResponse create(@Valid @RequestBody Request request) {
        FloorResponse floor = floors.createFloor(request.data());
        for (RoomDraft draft : request.rooms()) {
            RoomType type = roomTypes.findById(draft.roomTypeId()).orElseThrow(() -> new ApiException(
                    HttpStatus.BAD_REQUEST, "Không tìm thấy loại phòng", "ROOM_TYPE_NOT_FOUND", null));
            rooms.createRoom(new RoomRequest(
                    draft.code(),
                    request.data().buildingId(),
                    floor.id(),
                    type.getName(),
                    draft.area(),
                    type.getCapacity(),
                    type.isHasBunkBeds(),
                    "EMPTY",
                    null,
                    null,
                    type.getId()));
        }
        return floors.getFloorById(floor.id());
    }
}
