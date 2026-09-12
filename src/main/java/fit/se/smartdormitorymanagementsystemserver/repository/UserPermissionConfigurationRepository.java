package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.UserPermissionConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserPermissionConfigurationRepository
        extends JpaRepository<UserPermissionConfiguration, String> {}
