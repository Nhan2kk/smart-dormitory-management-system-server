package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.enums.UserRole;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, String> {
    Optional<User> findByUsername(String username);

    Optional<User> findFirstByEmailIgnoreCaseAndActiveTrue(String email);

    boolean existsByUsername(String username);

    List<User> findByIdInAndActiveTrue(Collection<String> ids);

    List<User> findByRoleInAndActiveTrue(Collection<UserRole> roles);

    List<User> findByRole(UserRole role);

    List<User> findByRoleIn(Collection<UserRole> roles);

    long countByRoleAndActiveTrue(UserRole role);
}
