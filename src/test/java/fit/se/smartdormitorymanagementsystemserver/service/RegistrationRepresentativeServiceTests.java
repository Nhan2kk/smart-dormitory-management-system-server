package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.repository.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RegistrationRepresentativeServiceTests {
  @Mock RegistrationRepository registrations;
  @Mock RegistrationCampaignRepository campaigns;
  @Mock RoomRepository rooms;
  @Mock StudentRepository students;
  @Mock UserRepository users;
  @Mock BedRepository beds;
  @Mock RoomUtilityAccountRepository accounts;
  @Mock CurrentUserService current;
  @InjectMocks RegistrationRepresentativeService service;

  @Test
  void selectListsIncludeMasterDataWithoutRegistrations() {
    when(campaigns.findRepresentativeFilterOptions())
        .thenReturn(
            java.util.Collections.singletonList(
                new Object[] {"campaign-id", "DK2026", "Đợt 2026"}));
    when(rooms.findRepresentativeFilterOptions())
        .thenReturn(java.util.Collections.singletonList(new Object[] {"room-id", "A101"}));
    var result = service.options();
    assertEquals("campaign-id", result.campaigns().getFirst().value());
    assertEquals("DK2026 · Đợt 2026", result.campaigns().getFirst().label());
    assertEquals("room-id", result.rooms().getFirst().value());
    assertEquals("A101", result.rooms().getFirst().label());
    verify(current).requireStaff();
    verifyNoInteractions(registrations);
  }

  @Test
  void emptyMasterDataReturnsEmptyListsWithoutInventedChoices() {
    when(campaigns.findRepresentativeFilterOptions()).thenReturn(List.of());
    when(rooms.findRepresentativeFilterOptions()).thenReturn(List.of());
    var result = service.options();
    assertTrue(result.campaigns().isEmpty());
    assertTrue(result.rooms().isEmpty());
    verifyNoInteractions(registrations);
  }
}
