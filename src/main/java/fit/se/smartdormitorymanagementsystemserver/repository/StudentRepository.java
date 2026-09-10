package fit.se.smartdormitorymanagementsystemserver.repository;

import fit.se.smartdormitorymanagementsystemserver.models.Student;
import java.util.Optional;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface StudentRepository
        extends JpaRepository<Student, String>, JpaSpecificationExecutor<Student> {
    Optional<Student> findByUsername(String username);

    List<Student> findByBuildingIn(Collection<String> buildings);

    List<Student> findByRoomNumberIn(Collection<String> roomNumbers);

    List<Student> findByBuildingAndFloor(String building, Integer floor);
}
