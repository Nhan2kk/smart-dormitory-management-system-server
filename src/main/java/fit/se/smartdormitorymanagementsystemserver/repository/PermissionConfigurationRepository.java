package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.PermissionConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PermissionConfigurationRepository
        extends JpaRepository<PermissionConfiguration, String> {}
