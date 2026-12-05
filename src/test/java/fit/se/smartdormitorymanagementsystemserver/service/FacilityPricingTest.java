package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.building.BuildingRequest;
import fit.se.smartdormitorymanagementsystemserver.dto.floor.FloorRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.PriceSource;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.Room;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Quy tắc giá Tòa → Tầng → Phòng: giá cập nhật sau cùng thắng, lưu lại cùng số tiền không phải bản mới. */
class FacilityPricingTest {
    private final BuildingRepository buildings = mock(BuildingRepository.class);
    private final FloorRepository floors = mock(FloorRepository.class);
    private final RoomRepository rooms = mock(RoomRepository.class);
    private final BedRepository beds = mock(BedRepository.class);
    private final FloorService floorService =
            new FloorService(floors, buildings, rooms, beds, mock(TermGenderService.class));
    private final BuildingService buildingService = new BuildingService(buildings, floors, rooms, beds, floorService);
    private Building building;

    @BeforeEach
    void setUp() {
        building = new Building();
        building.setId("b1");
        building.setName("Tòa A");
        building.setBaseRoomPrice(new BigDecimal("1000000"));
        when(buildings.findById("b1")).thenReturn(Optional.of(building));
        when(buildings.save(any(Building.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(floors.save(any(Floor.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void changedIgnoresSameAmountAndMissingValue() {
        assertFalse(FacilityPricing.changed(new BigDecimal("1000000.00"), new BigDecimal("1000000")));
        assertFalse(FacilityPricing.changed(new BigDecimal("1000000"), null));
        assertTrue(FacilityPricing.changed(null, new BigDecimal("1")));
        assertTrue(FacilityPricing.changed(new BigDecimal("1000000"), new BigDecimal("1100000")));
    }

    @Test
    void newBuildingPriceOverridesEveryFloorAndRoom() {
        buildingService.updateBuilding("b1", new BuildingRequest("Tòa A", null, new BigDecimal("1100000"), null));

        verify(floors).applyPriceToBuilding(
                eq("b1"), eq(new BigDecimal("1100000")), eq(PriceSource.BUILDING), any(OffsetDateTime.class));
        verify(rooms).applyPriceToBuilding(
                eq("b1"), eq(new BigDecimal("1100000")), eq(PriceSource.BUILDING), any(OffsetDateTime.class));
        assertNotNull(building.getPriceUpdatedAt());
    }

    @Test
    void savingBuildingWithSamePriceKeepsCustomPrices() {
        OffsetDateTime before = OffsetDateTime.parse("2026-01-01T00:00:00Z");
        building.setPriceUpdatedAt(before);

        buildingService.updateBuilding("b1", new BuildingRequest("Tòa A mới", null, new BigDecimal("1000000.00"), null));

        verify(floors, never()).applyPriceToBuilding(anyString(), any(), any(), any());
        verify(rooms, never()).applyPriceToBuilding(anyString(), any(), any(), any());
        assertEquals(before, building.getPriceUpdatedAt());
    }

    @Test
    void newFloorWithoutOwnPriceFollowsBuilding() {
        floorService.createFloor(new FloorRequest("Tầng 1", "T1", "b1", null, null, null, null));
        Floor created = captureSavedFloor();

        assertEquals(new BigDecimal("1000000"), created.getBaseRoomPrice());
        assertEquals(PriceSource.BUILDING, created.getPriceSource());
    }

    @Test
    void newFloorWithDifferentPriceHasOwnPrice() {
        floorService.createFloor(new FloorRequest("Tầng 2", "T2", "b1", null, null, new BigDecimal("1200000"), null));
        Floor created = captureSavedFloor();

        assertEquals(PriceSource.FLOOR, created.getPriceSource());
        verify(rooms, never()).applyPriceToFloor(anyString(), any(), any(), any());
    }

    @Test
    void newFloorPriceOverridesEveryRoomOfFloor() {
        Floor floor = existingFloor(new BigDecimal("1000000"), PriceSource.BUILDING);

        floorService.updateFloor("f1", new FloorRequest("Tầng 1", "T1", "b1", null, null, new BigDecimal("1200000"), null));

        assertEquals(PriceSource.FLOOR, floor.getPriceSource());
        verify(rooms).applyPriceToFloor(
                eq("f1"), eq(new BigDecimal("1200000")), eq(PriceSource.FLOOR), any(OffsetDateTime.class));
    }

    @Test
    void savingFloorWithSamePriceKeepsRoomPricesAndSource() {
        Floor floor = existingFloor(new BigDecimal("1000000"), PriceSource.BUILDING);

        floorService.updateFloor("f1", new FloorRequest("Tầng 1", "T1", "b1", null, null, new BigDecimal("1000000"), null));

        assertEquals(PriceSource.BUILDING, floor.getPriceSource());
        verify(rooms, never()).applyPriceToFloor(anyString(), any(), any(), any());
    }

    @Test
    void roomInheritsSourceOfFloorAndOwnPriceBecomesRoomSource() {
        Floor floor = new Floor();
        floor.setBuilding(building);
        floor.setBaseRoomPrice(new BigDecimal("1200000"));
        floor.setPriceSource(PriceSource.FLOOR);
        Room room = new Room();
        OffsetDateTime at = OffsetDateTime.parse("2026-11-05T00:00:00Z");

        FacilityPricing.inheritFloor(room, floor, at);
        assertEquals(new BigDecimal("1200000"), room.getPrice());
        assertEquals(PriceSource.FLOOR, room.getPriceSource());

        FacilityPricing.setOwnPrice(room, new BigDecimal("1500000"), at);
        assertEquals(PriceSource.ROOM, room.getPriceSource());
    }

    @Test
    void legacyRowsWithoutSourceAreDerivedFromPrices() {
        Floor floor = new Floor();
        floor.setBuilding(building);
        assertEquals(new BigDecimal("1000000"), FacilityPricing.effectiveFloorPrice(floor));
        assertEquals(PriceSource.BUILDING, FacilityPricing.effectiveFloorSource(floor));

        Room room = new Room();
        room.setFloor(floor);
        room.setPrice(new BigDecimal("1000000"));
        assertEquals(PriceSource.BUILDING, FacilityPricing.effectiveRoomSource(room));
        room.setPrice(new BigDecimal("900000"));
        assertEquals(PriceSource.ROOM, FacilityPricing.effectiveRoomSource(room));
    }

    private Floor existingFloor(BigDecimal price, PriceSource source) {
        Floor floor = new Floor();
        floor.setId("f1");
        floor.setName("Tầng 1");
        floor.setBuilding(building);
        floor.setBaseRoomPrice(price);
        floor.setPriceSource(source);
        when(floors.findById("f1")).thenReturn(Optional.of(floor));
        return floor;
    }

    private Floor captureSavedFloor() {
        var captor = org.mockito.ArgumentCaptor.forClass(Floor.class);
        verify(floors).save(captor.capture());
        return captor.getValue();
    }
}
