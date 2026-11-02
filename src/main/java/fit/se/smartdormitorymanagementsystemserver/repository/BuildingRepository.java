package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.Building;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Truy cập dữ liệu tòa nhà (PostgreSQL). */
public interface BuildingRepository
        extends JpaRepository<Building, String>, JpaSpecificationExecutor<Building> {}
