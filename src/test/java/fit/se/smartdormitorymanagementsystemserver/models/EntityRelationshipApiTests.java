package fit.se.smartdormitorymanagementsystemserver.models;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/** JWT filter, method authorization, actual services/repositories, transactions and HTTP JSON. */
class EntityRelationshipApiTests extends RelationshipApiTestSupport {
    private static final ObjectMapper JSON = new ObjectMapper();

    /** POST với body JSON — mọi API đọc dữ liệu đều dùng POST. */
    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(String path, Object body)
            throws Exception {
        return post(path).contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body));
    }

    @Test
    void billDetailAndSearchKeepStringStudentIds() throws Exception {
        mvc.perform(json("/student/bills/detail", Map.of("id", bill.getId())).header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.studentId").value(student.getId()))
                .andExpect(jsonPath("$.student").doesNotExist());
        mvc.perform(json("/management/bills/search", Map.of("studentId", student.getId()))
                        .header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(bill.getId()))
                .andExpect(jsonPath("$.content[0].studentId").value(student.getId()));
    }

    @Test
    void registrationResponseKeepsStudentRoomAndBedIds() throws Exception {
        mvc.perform(json("/student/registrations/detail", Map.of("id", registration.getId()))
                        .header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.studentId").value(student.getId()))
                .andExpect(jsonPath("$.roomId").value(room.getId()))
                .andExpect(jsonPath("$.bedId").isString());
    }

    @Test
    void residencyResponseUsesLoggedInStudentAndPreservesRegistrationLink() throws Exception {
        mvc.perform(post("/student/residency-records").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(Map.of("studentId", otherStudent.getId())))
                        .header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.studentId").value(student.getId()))
                .andExpect(jsonPath("$.registrationId").value(registration.getId()));
        mvc.perform(json("/management/residency-records/search", Map.of("studentId", student.getId(), "schoolYear", "2025-2026"))
                       .header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(residency.getId()));
    }

    @Test
    void transferAndCheckoutResponsesPreserveStudentAndCheckInLinks() throws Exception {
        mvc.perform(json("/student/room-transfer-requests/detail", Map.of("id", transfer.getId()))
                        .header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.studentId").value(student.getId()))
                .andExpect(jsonPath("$.originCheckInId").value(checkIn.getId()));
        mvc.perform(json("/student/room-checkout-requests/detail", Map.of("id", checkout.getId()))
                        .header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.studentId").value(student.getId()));
    }

    @Test
    void maintenanceResponseLinksToTheActualAssetAndBill() throws Exception {
        mvc.perform(json("/student/maintenance-requests/detail", Map.of("id", maintenance.getId()))
                        .header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.studentId").value(student.getId()))
                .andExpect(jsonPath("$.originCheckInAssetId").value(maintenance.originCheckInAssetId()))
                .andExpect(jsonPath("$.billId").value(bill.getId()));
    }

    @Test
    void roomUtilityAndIotResponsesExposeIdentifiersRatherThanEntityGraphs() throws Exception {
        mvc.perform(post("/management/room-utilities/bill").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(Map.of("id", roomBill.getId())))
                        .header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roomId").value(room.getId()))
                .andExpect(jsonPath("$.representativeId").value(student.getId()));
        mvc.perform(post("/management/iot-incidents/details").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(Map.of("id", incident.getId())))
                        .header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.roomId").value(room.getId()))
                .andExpect(jsonPath("$.acknowledgedBy").value(admin.getId()))
                .andExpect(jsonPath("$.room").doesNotExist());
    }

    @Test
    void anonymousAndInvalidJwtRequestsRemainUnauthorized() throws Exception {
        mvc.perform(json("/student/bills/detail", Map.of("id", bill.getId()))).andExpect(status().isUnauthorized());
        mvc.perform(json("/student/bills/detail", Map.of("id", bill.getId())).header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void readEndpointsAcceptPostOnly() throws Exception {
        for (String path : new String[] {"/student/profile", "/student/bills/search", "/management/bills/detail",
                "/student/check-in", "/management/students/statistics"}) {
            mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, token(admin)))
                    .andExpect(status().isMethodNotAllowed());
        }
    }

    @Test
    void anotherStudentCannotReadPrivateBillsOrRequests() throws Exception {
        for (String[] target : new String[][] {
                {"/student/bills/detail", bill.getId()},
                {"/student/registrations/detail", registration.getId()},
                {"/student/room-transfer-requests/detail", transfer.getId()},
                {"/student/room-checkout-requests/detail", checkout.getId()},
                {"/student/maintenance-requests/detail", maintenance.getId()}}) {
            mvc.perform(json(target[0], Map.of("id", target[1])).header(HttpHeaders.AUTHORIZATION, token(otherStudent)))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void studentCannotReadManagementEndpointsAndEmployeeNeedsPermission() throws Exception {
        mvc.perform(json("/management/bills/search", Map.of()).header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/management/iot-incidents/details").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(Map.of("id", incident.getId())))
                        .header(HttpHeaders.AUTHORIZATION, token(employee)))
                .andExpect(status().isForbidden());
    }

    @Test
    void missingIdentifiersAndInvalidInputRetain404And400Responses() throws Exception {
        mvc.perform(json("/student/bills/detail", Map.of("id", "does-not-exist")).header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").isString());
        mvc.perform(json("/student/bills/search", Map.of("page", -1))
                        .header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/student/room-utilities/propose").contentType(MediaType.APPLICATION_JSON)
                        .content("{}").header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void representativeProposalAndAcceptanceWriteTheExpectedRelations() throws Exception {
        // An unpaid bill intentionally blocks changing representatives; settle the test bill first.
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var current = entityManager.find(RoomUtilityBill.class, roomBill.getId());
            current.setStatus(RoomUtilityBill.STATUS_PAID);
            current.setPaidAt(Instant.now());
        });
        mvc.perform(post("/student/room-utilities/propose").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(Map.of("roomId", room.getId(), "studentId", otherStudent.getId())))
                        .header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proposedRepresentativeId").value(otherStudent.getId()));
        mvc.perform(post("/student/room-utilities/accept").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(Map.of("roomId", room.getId())))
                        .header(HttpHeaders.AUTHORIZATION, token(otherStudent)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.representativeId").value(otherStudent.getId()));
        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                assertEquals(otherStudent.getId(), entityManager.find(RoomUtilityAccount.class, room.getId()).representativeId()));
    }

    @Test
    void employeePermissionUpdatesReuseTheSharedPrimaryKeyConfiguration() throws Exception {
        String path = "/management/access-control/users/" + employee.getId() + "/permissions";
        mvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content("{\"permissionCodes\":[\"hoa_don.xem\"]}")
                        .header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.permissionCodes[0]").value("hoa_don.xem"));
        OffsetDateTime firstConfiguredAt = new TransactionTemplate(transactionManager).execute(status ->
                entityManager.find(UserPermissionConfiguration.class, employee.getId()).getConfiguredAt());
        mvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content("{\"permissionCodes\":[]}")
                        .header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.permissionCodes").isEmpty());
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var config = entityManager.find(UserPermissionConfiguration.class, employee.getId());
            assertNotNull(config);
            assertEquals(employee.getId(), config.userId());
            assertEquals(admin.getId(), config.configuredById());
            assertTrue(config.getConfiguredAt().isAfter(firstConfiguredAt));
        });
    }

    @Test
    void firstRoomAccountIsCreatedUsingItsAssignedRoomId() throws Exception {
        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                entityManager.createQuery("delete from RoomUtilityAccount a where a.roomId = :id")
                        .setParameter("id", room.getId()).executeUpdate());
        mvc.perform(post("/management/room-utilities/assign").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(Map.of("roomId", room.getId(), "studentId", student.getId())))
                        .header(HttpHeaders.AUTHORIZATION, token(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.representativeId").value(student.getId()));
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var account = entityManager.find(RoomUtilityAccount.class, room.getId());
            assertEquals(room.getId(), account.roomId());
            assertNotNull(account.getVersion());
        });
    }

    @Test
    void maintenanceCreationPersistsTheLoggedInStudent() throws Exception {
        mvc.perform(post("/student/maintenance-requests").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"issueType":"electrical","issueLocation":"room","priority":"medium",
                                 "title":"Test electrical issue","description":"Test maintenance request","attachmentIds":[]}
                                """)
                        .header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.studentId").value(student.getId()))
                .andExpect(jsonPath("$.room").value(room.getCode()));
    }

    @Test
    void utilityReportPersistsRoomBillAndStudentRelations() throws Exception {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            var current = entityManager.find(RoomUtilityBill.class, roomBill.getId());
            current.setDueAt(Instant.now().minusSeconds(3600));
            current.setGraceEndsAt(Instant.now().plusSeconds(86400));
        });
        mvc.perform(post("/student/room-utilities/report").contentType(MediaType.APPLICATION_JSON)
                        .content(JSON.writeValueAsString(Map.of("billId", roomBill.getId(),
                                "accusedStudentId", otherStudent.getId(), "content", "A test report with enough detail")))
                        .header(HttpHeaders.AUTHORIZATION, token(student)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.billId").value(roomBill.getId()))
                .andExpect(jsonPath("$.reporterId").value(student.getId()))
                .andExpect(jsonPath("$.accusedStudentId").value(otherStudent.getId()));
    }

    @Test
    @EnabledIfSystemProperty(named = "mapping.test.api.driver", matches = "org.postgresql.Driver")
    void signedSepayWebhookPersistsNumericTransactionLinksAndRemainsIdempotent() throws Exception {
        String paymentCode = "KTX12345678";
        var attempt = new BillPaymentAttempt();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            attempt.setBill(entityManager.getReference(Bill.class, bill.getId()));
            attempt.setPaymentCode(paymentCode);
            attempt.setAmountVnd(1);
            attempt.setQrExpiresAt(OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(15));
            entityManager.persist(attempt);
        });
        long transactionId = 81000001L;
        byte[] body = JSON.writeValueAsBytes(Map.of("id", transactionId, "gateway", "TEST",
                "accountNumber", "0000000000", "code", paymentCode, "content", paymentCode,
                "transferAmount", 1, "transferType", "in"));
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("relationship-test-only-sepay-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        mac.update((timestamp + ".").getBytes(StandardCharsets.UTF_8));
        String signature = "sha256=" + HexFormat.of().formatHex(mac.doFinal(body));
        for (int retry = 0; retry < 2; retry++) {
            mvc.perform(post("/integrations/sepay/bank-webhook").contentType(MediaType.APPLICATION_JSON).content(body)
                            .header("X-SePay-Timestamp", timestamp).header("X-SePay-Signature", signature))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
        }
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertEquals(transactionId, entityManager.find(BillPaymentAttempt.class, attempt.getId()).sepayTransactionId());
            assertEquals(bill.getId(), entityManager.find(SepayTransaction.class, transactionId).billId());
            assertEquals(fit.se.smartdormitorymanagementsystemserver.enums.BillStatus.PAID,
                    entityManager.find(Bill.class, bill.getId()).getStatus());
            assertEquals(1L, entityManager.createQuery("select count(t) from SepayTransaction t where t.id = :id", Long.class)
                    .setParameter("id", transactionId).getSingleResult());
        });
    }
}
