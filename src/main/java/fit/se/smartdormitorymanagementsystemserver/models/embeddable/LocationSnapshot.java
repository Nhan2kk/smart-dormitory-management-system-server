package fit.se.smartdormitorymanagementsystemserver.models.embeddable;

import jakarta.persistence.Embeddable;
import lombok.Getter;

/** Historical location IDs. Room identity is supplied by the immutable Bed.room relation. */
@Embeddable
@Getter
@lombok.EqualsAndHashCode
public class LocationSnapshot {
    private String buildingId;
    private String floorId;

    protected LocationSnapshot() {}

    public LocationSnapshot(String buildingId, String floorId) {
        this.buildingId = buildingId;
        this.floorId = floorId;
    }

    public static LocationSnapshot withBuilding(LocationSnapshot previous, String id) {
        return new LocationSnapshot(id, previous == null ? null : previous.floorId);
    }

    public static LocationSnapshot withFloor(LocationSnapshot previous, String id) {
        return new LocationSnapshot(previous == null ? null : previous.buildingId, id);
    }
}
