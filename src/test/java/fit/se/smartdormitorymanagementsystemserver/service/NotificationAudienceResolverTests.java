package fit.se.smartdormitorymanagementsystemserver.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.notification.AudienceRequest;
import fit.se.smartdormitorymanagementsystemserver.enums.BedStatus;
import fit.se.smartdormitorymanagementsystemserver.enums.NotificationAudienceType;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import fit.se.smartdormitorymanagementsystemserver.models.Building;
import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.models.User;
import fit.se.smartdormitorymanagementsystemserver.repository.BedRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.BuildingRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.FloorRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.RoomRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.repository.UserRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NotificationAudienceResolverTests {
    private final StudentRepository studentRepository = mock(StudentRepository.class);
    private final BuildingRepository buildingRepository = mock(BuildingRepository.class);
    private final BedRepository bedRepository = mock(BedRepository.class);
    private NotificationAudienceResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new NotificationAudienceResolver(
                mock(UserRepository.class), studentRepository, buildingRepository,
                mock(FloorRepository.class), mock(RoomRepository.class), bedRepository);
        Building building = new Building();
        building.setId("building-a");
        when(buildingRepository.findAllById(anyCollection())).thenReturn(List.of(building));
    }

    @Test
    void buildingAudienceTargetsStudentsCurrentlyLivingThereFromOccupiedBeds() {
        Student resident = student("s1");
        when(bedRepository.findStudentIdsInBuildings(BedStatus.OCCUPIED, List.of("building-a")))
                .thenReturn(List.of("s1"));
        when(studentRepository.findAllById(List.of("s1"))).thenReturn(List.of(resident));

        List<User> recipients = resolver.resolve(
                new AudienceRequest(NotificationAudienceType.BUILDINGS, List.of("building-a")));

        assertThat(recipients).extracting(User::getId).containsExactly("s1");
    }

    @Test
    void emptyBuildingIsRejectedOnSendButCountsAsZeroInPreview() {
        when(bedRepository.findStudentIdsInBuildings(BedStatus.OCCUPIED, List.of("building-a")))
                .thenReturn(List.of());
        AudienceRequest audience = new AudienceRequest(NotificationAudienceType.BUILDINGS, List.of("building-a"));

        assertThat(resolver.resolveCandidates(audience)).isEmpty();
        assertThatThrownBy(() -> resolver.resolve(audience)).isInstanceOf(ApiException.class);
    }

    @Test
    void inactiveAccountsAreNeverRecipients() {
        Student locked = student("s2");
        locked.setActive(false);
        when(bedRepository.findStudentIdsInBuildings(BedStatus.OCCUPIED, List.of("building-a")))
                .thenReturn(List.of("s2"));
        when(studentRepository.findAllById(List.of("s2"))).thenReturn(List.of(locked));

        assertThat(resolver.resolveCandidates(
                new AudienceRequest(NotificationAudienceType.BUILDINGS, List.of("building-a")))).isEmpty();
    }

    private static Student student(String id) {
        Student student = new Student();
        student.setId(id);
        student.setActive(true);
        return student;
    }
}
