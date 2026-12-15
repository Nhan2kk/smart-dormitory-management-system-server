package fit.se.smartdormitorymanagementsystemserver.controller;

import fit.se.smartdormitorymanagementsystemserver.dto.building.BuildingResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.building.BuildingSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.common.PageResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.floor.FloorResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.floor.FloorSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomResponse;
import fit.se.smartdormitorymanagementsystemserver.dto.room.RoomSearchRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.Gender;
import fit.se.smartdormitorymanagementsystemserver.ratelimit.ReadRateLimit;
import fit.se.smartdormitorymanagementsystemserver.service.BuildingService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import fit.se.smartdormitorymanagementsystemserver.service.FloorService;
import fit.se.smartdormitorymanagementsystemserver.service.RoomService;
import fit.se.smartdormitorymanagementsystemserver.service.TermGenderService;
import fit.se.smartdormitorymanagementsystemserver.service.TransferGenderPolicy;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read-only room availability endpoints used by student registration and transfer flows. */
@RestController
@RequestMapping("/student/facilities")
@PreAuthorize("hasRole('STUDENT') and hasAuthority('phong.xem')")
public class StudentFacilityController {
    private final BuildingService buildingService;
    private final FloorService floorService;
    private final RoomService roomService;
    private final TermGenderService termGenderService;
    private final CurrentUserService currentUserService;
    private final TransferGenderPolicy transferGenderPolicy;

    /** Tạo controller dùng các service tòa, tầng, phòng. */
    public StudentFacilityController(
            BuildingService buildingService,
            FloorService floorService,
            RoomService roomService,
            TermGenderService termGenderService,
            CurrentUserService currentUserService,
            TransferGenderPolicy transferGenderPolicy) {
        this.buildingService = buildingService;
        this.floorService = floorService;
        this.roomService = roomService;
        this.termGenderService = termGenderService;
        this.currentUserService = currentUserService;
        this.transferGenderPolicy = transferGenderPolicy;
    }

    /** Tòa nhà để sinh viên chọn khi đăng ký (campaignId: giới tính theo kỳ của đợt) hoặc chuyển phòng (forTransfer: chỉ tòa hợp giới tính). */
    @ReadRateLimit(key = "studentFacility.getBuildings")
    @PostMapping("/buildings/searchRequest")
    public ResponseEntity<PageResponse<BuildingResponse>> getBuildings(
            @Valid @RequestBody BuildingSearchRequest request) {
        if (Boolean.TRUE.equals(request.forTransfer())) {
            return ResponseEntity.ok(buildingService.getBuildingsForTransfer(
                    request.page(), request.size(), request.keyword(), request.status(),
                    request.sortBy(), request.sortDirection(), transferGender()));
        }
        return ResponseEntity.ok(buildingService.getBuildings(
                request.page(), request.size(), request.keyword(), request.status(),
                request.sortBy(), request.sortDirection(), termGenderService.forCampaignId(request.campaignId())));
    }

    /** Tầng của tòa để sinh viên chọn; có campaignId thì giới tính theo kỳ của đợt. */
    @ReadRateLimit(key = "studentFacility.getFloors")
    @PostMapping("/floors/searchRequest")
    public ResponseEntity<PageResponse<FloorResponse>> getFloors(
            @Valid @RequestBody FloorSearchRequest request) {
        return ResponseEntity.ok(floorService.getFloorsForTerm(
                request.page(), request.size(), request.buildingId(), request.status(),
                request.keyword(), request.sortBy(), request.sortDirection(),
                termGenderService.forCampaignId(request.campaignId())));
    }

    /** Phòng để sinh viên chọn; forTransfer thì chỉ lấy phòng hợp giới tính để chuyển tới. */
    @ReadRateLimit(key = "studentFacility.getRooms")
    @PostMapping("/rooms/searchRequest")
    public ResponseEntity<PageResponse<RoomResponse>> getRooms(
            @Valid @RequestBody RoomSearchRequest request) {
        if (Boolean.TRUE.equals(request.forTransfer())) {
            return ResponseEntity.ok(roomService.getRoomsForTransfer(
                    request.page(), request.size(), request.keyword(), request.buildingId(),
                    request.floorId(), request.status(), request.sortBy(), request.sortDirection(),
                    transferGender()));
        }
        return ResponseEntity.ok(roomService.getRooms(
                request.page(), request.size(), request.keyword(), request.buildingId(),
                request.floorId(), request.status(), request.sortBy(), request.sortDirection()));
    }

    /** Giới tính của sinh viên đang đăng nhập, dùng lọc phòng chuyển tới. */
    private Gender transferGender() {
        return transferGenderPolicy.listingGender(currentUserService.getCurrentStudent());
    }
}
