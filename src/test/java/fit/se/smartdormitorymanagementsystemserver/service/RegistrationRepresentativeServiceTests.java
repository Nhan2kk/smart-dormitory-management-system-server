package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.se.smartdormitorymanagementsystemserver.models.*;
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
  RegistrationService service;

  @org.junit.jupiter.api.BeforeEach
  void consolidatedService() {
    service = new RegistrationService(registrations, campaigns, null, null, null, rooms, beds, students, current,
                null, null, null, null, null, null, null, null, null, null, null, null, null,
                users, accounts, "24h");
  }

  @Test
  void selectListsUseCurrentCampaignsWithoutRegistrations() {
    var campaign = new RegistrationCampaign();
    campaign.setId("campaign-id");
    campaign.setCode("DK2026");
    campaign.setName("Đợt 2026");
    when(campaigns.findOpen(any(java.time.OffsetDateTime.class))).thenReturn(List.of(campaign));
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
    when(campaigns.findOpen(any(java.time.OffsetDateTime.class))).thenReturn(List.of());
    when(rooms.findRepresentativeFilterOptions()).thenReturn(List.of());
    var result = service.options();
    assertTrue(result.campaigns().isEmpty());
    assertTrue(result.rooms().isEmpty());
    verifyNoInteractions(registrations);
  }
}
