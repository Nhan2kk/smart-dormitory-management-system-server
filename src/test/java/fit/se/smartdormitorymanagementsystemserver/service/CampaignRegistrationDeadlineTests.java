package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import fit.se.smartdormitorymanagementsystemserver.dto.registrationcampaign.RegistrationCampaignSaveRequest;
import fit.se.smartdormitorymanagementsystemserver.exception.ApiException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

class CampaignRegistrationDeadlineTests {
    private RegistrationCampaignSaveRequest request(String closesAt) {
        return new RegistrationCampaignSaveRequest("Term", null, OffsetDateTime.parse(closesAt), null,
                1, null, null, null, null, null, null,
                LocalDate.of(2026, 10, 24), LocalDate.of(2026, 11, 24));
    }

    @Test void exactly24HoursBeforeEndDateIsAllowed() {
        assertDoesNotThrow(() -> RegistrationCampaignService.validateStayTerm(request("2026-11-23T00:00:00+07:00")));
    }

    @Test void oneMinuteLessThan24HoursIsRejected() {
        assertThrows(ApiException.class, () ->
                RegistrationCampaignService.validateStayTerm(request("2026-11-23T00:01:00+07:00")));
    }

    @Test void deadlineUsesVietnamTimeRegardlessOfRequestOffset() {
        assertDoesNotThrow(() -> RegistrationCampaignService.validateStayTerm(request("2026-11-22T17:00:00Z")));
        assertThrows(ApiException.class, () ->
                RegistrationCampaignService.validateStayTerm(request("2026-11-22T17:00:01Z")));
    }

    @Test void closingOnTermEndDateIsRejected() {
        assertThrows(ApiException.class, () ->
                RegistrationCampaignService.validateStayTerm(request("2026-11-24T00:00:00+07:00")));
    }
}
