package fit.se.smartdormitorymanagementsystemserver.common.persistence;

import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Floor;
import fit.se.smartdormitorymanagementsystemserver.models.embeddable.LocationSnapshot;
import jakarta.persistence.EntityManager;
import java.util.Collection;
import java.util.Objects;
import org.springframework.stereotype.Component;

/** Resolves historical IDs inside the caller's transaction; entities never look up repositories. */
@Component
public class SnapshotLocationResolver {
    private final EntityManager entityManager;

    public SnapshotLocationResolver(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    public Building building(LocationSnapshot location) {
        return location == null || location.getBuildingId() == null ? null
                : entityManager.getReference(Building.class, location.getBuildingId());
    }

    public Floor floor(LocationSnapshot location) {
        return location == null || location.getFloorId() == null ? null
                : entityManager.getReference(Floor.class, location.getFloorId());
    }

    /** Load directory names once per page, including old/current/desired locations. */
    public void prefetch(Collection<LocationSnapshot> locations) {
        var buildings = locations.stream().filter(Objects::nonNull).map(LocationSnapshot::getBuildingId)
                .filter(Objects::nonNull).distinct().toList();
        var floors = locations.stream().filter(Objects::nonNull).map(LocationSnapshot::getFloorId)
                .filter(Objects::nonNull).distinct().toList();
        if (!buildings.isEmpty()) {
            entityManager.createQuery("from Building where id in :ids", Building.class)
                    .setParameter("ids", buildings).getResultList();
        }
        if (!floors.isEmpty()) {
            entityManager.createQuery("from Floor where id in :ids", Floor.class)
                    .setParameter("ids", floors).getResultList();
        }
    }
}
