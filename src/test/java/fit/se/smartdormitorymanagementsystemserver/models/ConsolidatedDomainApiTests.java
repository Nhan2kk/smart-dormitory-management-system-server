package fit.se.smartdormitorymanagementsystemserver.models;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/** Exercises the moved methods through the existing FE/internal HTTP contracts and real database. */
class ConsolidatedDomainApiTests extends RelationshipApiTestSupport {
    private static final ObjectMapper JSON = new ObjectMapper();

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(String path, Object body) {
        return post(path).contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body));
    }

    @Test
    void roomResidentsKeepTheirExistingResponseAndAuthorization() throws Exception {
        mvc.perform(json("/management/rooms/residents", Map.of("id", room.getId()))
                        .header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].studentId").value(org.hamcrest.Matchers.hasItem(student.getId())));
        mvc.perform(json("/management/rooms/residents", Map.of("id", room.getId()))
                        .header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentCreateAndImportKeepValidationDuplicateHandlingAndResponse() throws Exception {
        String code = "T" + UUID.randomUUID().toString().replace("-", "").substring(0, 15).toUpperCase(java.util.Locale.ROOT);
        var input = Map.of("studentCode", code, "fullName", "Test enrollment", "gender", "male");
        mvc.perform(json("/management/students/create", input).header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.studentCode").value(code));
        mvc.perform(json("/management/students/create", input).header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isConflict());
        mvc.perform(json("/management/students/import", Map.of("rows", List.of(
                        Map.of("rowNumber", 2, "student", input),
                        Map.of("rowNumber", 3, "student", Map.of("studentCode", code + "N", "fullName", "Test import", "gender", "female")))))
                        .header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.created").value(1)).andExpect(jsonPath("$.errors[0].rowNumber").value(2));
    }

    @Test
    void campaignStudentViewStillUsesTheStudentToken() throws Exception {
        mvc.perform(post("/student/registration-campaigns/current").header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.state").isString())
                .andExpect(jsonPath("$.campaigns").isArray());
        mvc.perform(post("/student/registration-campaigns/current").header(HttpHeaders.AUTHORIZATION, token(employee)))
                .andExpect(status().isForbidden());
    }

    @Test
    void registrationRepresentativeQueriesStillWorkAfterTheMove() throws Exception {
        mvc.perform(post("/management/registrations/representatives/options").header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.campaigns").isArray()).andExpect(jsonPath("$.rooms").isArray());
        mvc.perform(json("/management/registrations/representatives/search", Map.of("page", 0, "size", 10, "studentName", student.getFullName()))
                        .header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void tariffPreviewAndHistoricalActorLabelsRemainCompatible() throws Exception {
        mvc.perform(json("/management/utility-tariffs/preview", Map.of("consumption", 60, "pricingMode", "PROGRESSIVE", "tiers", List.of(
                        Map.of("lowerInclusive", 0, "upperExclusive", 50, "unitPrice", 1728),
                        Map.of("lowerInclusive", 50, "unitPrice", 1786))))
                        .header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estimatedCost").value(104260));
        String id = new TransactionTemplate(transactionManager).execute(status -> {
            try {
                var fixtures = new EntityRelationshipMappingTests.Fixtures(entityManager.unwrap(org.hibernate.Session.class));
                var tariff = (UtilityTariffVersion) fixtures.build(UtilityTariffVersion.class);
                tariff.setCreatedBy("deleted-account");
                entityManager.persist(tariff);
                return tariff.getId();
            } catch (Exception error) { throw new IllegalStateException(error); }
        });
        mvc.perform(json("/management/utility-tariffs/search", Map.of("size", 100)).header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.id == '" + id + "')].createdBy").value(org.hamcrest.Matchers.contains("deleted-account")));
    }

    @Test
    void internalRoomSnapshotStillRequiresTheServiceToken() throws Exception {
        mvc.perform(post("/internal/iot/rooms/snapshot").header("X-Service-Token", "relationship-test-only"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rooms").isArray());
        mvc.perform(post("/internal/iot/rooms/snapshot").header("X-Service-Token", "invalid"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deletingARoomWithAnIotIncidentIsBlockedAndRetainsAllRelations() throws Exception {
        String[] ids = new TransactionTemplate(transactionManager).execute(status -> {
            try {
                var fixtures = new EntityRelationshipMappingTests.Fixtures(entityManager.unwrap(org.hibernate.Session.class));
                var emptyRoom = (Room) fixtures.persist(Room.class);
                var account = new RoomUtilityAccount();
                account.setRoom(emptyRoom);
                entityManager.persist(account);
                var device = (IotDevice) fixtures.build(IotDevice.class);
                device.setRoom(emptyRoom);
                device.setRoomCode(emptyRoom.getCode());
                entityManager.persist(device);
                var historicalIncident = (IotIncident) fixtures.build(IotIncident.class);
                historicalIncident.setRoom(emptyRoom);
                historicalIncident.setRoomCode(emptyRoom.getCode());
                entityManager.persist(historicalIncident);
                return new String[] {emptyRoom.getId(), device.getId(), historicalIncident.getId(), emptyRoom.getCode()};
            } catch (Exception error) { throw new IllegalStateException(error); }
        });
        mvc.perform(json("/management/rooms/delete", Map.of("id", ids[0])).header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROOM_IN_USE"));
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            org.junit.jupiter.api.Assertions.assertNotNull(entityManager.find(Room.class, ids[0]));
            org.junit.jupiter.api.Assertions.assertNotNull(entityManager.find(RoomUtilityAccount.class, ids[0]));
            var device = entityManager.find(IotDevice.class, ids[1]);
            var retained = entityManager.find(IotIncident.class, ids[2]);
            org.junit.jupiter.api.Assertions.assertNotNull(device);
            org.junit.jupiter.api.Assertions.assertNotNull(retained);
            org.junit.jupiter.api.Assertions.assertNotNull(device.getRoom());
            org.junit.jupiter.api.Assertions.assertNotNull(retained.getRoom());
            org.junit.jupiter.api.Assertions.assertEquals(ids[3], retained.getRoomCode());
        });
    }

    @Test
    void roomHandoverHistoryPreventsDeletionWithoutLosingRows() throws Exception {
        String[] ids = new TransactionTemplate(transactionManager).execute(status -> {
            try {
                var fixtures = new EntityRelationshipMappingTests.Fixtures(entityManager.unwrap(org.hibernate.Session.class));
                var emptyRoom = (Room) fixtures.persist(Room.class);
                var handover = (RoomUtilityHandover) fixtures.build(RoomUtilityHandover.class);
                handover.setRoom(emptyRoom);
                entityManager.persist(handover);
                return new String[] {emptyRoom.getId(), handover.getId()};
            } catch (Exception error) { throw new IllegalStateException(error); }
        });
        mvc.perform(json("/management/rooms/delete", Map.of("id", ids[0])).header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isConflict());
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            org.junit.jupiter.api.Assertions.assertNotNull(entityManager.find(Room.class, ids[0]));
            org.junit.jupiter.api.Assertions.assertNotNull(entityManager.find(RoomUtilityHandover.class, ids[1]));
        });
    }
}
