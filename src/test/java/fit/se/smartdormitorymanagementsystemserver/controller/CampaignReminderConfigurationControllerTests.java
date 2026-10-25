package fit.se.smartdormitorymanagementsystemserver.controller;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import fit.se.smartdormitorymanagementsystemserver.exception.GlobalExceptionHandler;
import fit.se.smartdormitorymanagementsystemserver.repository.CampaignReminderConfigurationRepository;
import fit.se.smartdormitorymanagementsystemserver.service.AuditLogService;
import fit.se.smartdormitorymanagementsystemserver.service.CampaignReminderConfigurationService;
import fit.se.smartdormitorymanagementsystemserver.service.CurrentUserService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** JSON contract/validation tests; authorization is enforced by the controller's class-level PreAuthorize. */
class CampaignReminderConfigurationControllerTests {
    final CampaignReminderConfigurationService service = new CampaignReminderConfigurationService(
            mock(CampaignReminderConfigurationRepository.class), mock(AuditLogService.class), mock(CurrentUserService.class));
    final MockMvc mvc = MockMvcBuilders.standaloneSetup(new CampaignReminderConfigurationController(service))
            .setControllerAdvice(new GlobalExceptionHandler()).build();
    final String path = "/management/registration-campaigns/reminder-configuration";

    @Test void returnsDefaultDaysAndSavesSortedConfiguration() throws Exception {
        mvc.perform(post(path)).andExpect(status().isOk())
                .andExpect(content().json("{\"daysBefore\":[14,30,45]}"));
        mvc.perform(post(path + "/update").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"daysBefore\":[65,7,30]}"))
                .andExpect(status().isOk()).andExpect(content().json("{\"daysBefore\":[7,30,65]}"));
    }

    @Test void rejectsFractionalDuplicateMissingAndTooManyDays() throws Exception {
        for (String body : new String[] {"{\"daysBefore\":[14.5]}", "{\"daysBefore\":[14,14]}",
                "{}", "{\"daysBefore\":[]}", "{\"daysBefore\":[1,2,3,4,5,6,7,8,9,10,11]}"}) {
            mvc.perform(post(path + "/update").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
    }
}
