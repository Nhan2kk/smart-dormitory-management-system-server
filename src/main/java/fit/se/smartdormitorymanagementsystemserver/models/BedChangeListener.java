package fit.se.smartdormitorymanagementsystemserver.models;

import fit.se.smartdormitorymanagementsystemserver.service.BedAvailabilityService;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PostRemove;
import jakarta.persistence.PostUpdate;

/** Mọi thay đổi bản ghi giường (đặt, huỷ, nhận/trả phòng, bảo trì…) đều được phát realtime sau khi commit. */
public class BedChangeListener {
    @PostPersist
    @PostUpdate
    @PostRemove
    void changed(Bed bed) {
        BedAvailabilityService.notifyBedChanged(bed.getId());
    }
}
