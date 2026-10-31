package fit.se.smartdormitorymanagementsystemserver.models;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import fit.se.smartdormitorymanagementsystemserver.enums.AssetCondition;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.*;

/** Production controllers, JWT/method permissions and isolated H2, with a scripted AI client. */
class ManagementUpdatesApiTests extends RelationshipApiTestSupport {
    private static final ObjectMapper JSON=new ObjectMapper();
    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder json(String path,Object data){return post(path).contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(data));}
    private JsonNode adminPost(String path,Object data)throws Exception{return JSON.readTree(mvc.perform(json(path,data).header(HttpHeaders.AUTHORIZATION,token(admin))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());}
    private JsonNode type()throws Exception{return adminPost("/management/room-types/create",Map.of("code","API-"+UUID.randomUUID().toString().substring(0,8),"name","Phòng kiểm thử","capacity",3,"hasBunkBeds",true,"monthlyPrice",450000,"status","ACTIVE"));}

    @Test void roomCreationUsesTypeDefaultsAndDeletionPreviewReturnsBusinessReasons()throws Exception {
        var type=type();var created=adminPost("/management/rooms",Map.of("code","API-"+UUID.randomUUID().toString().substring(0,8),"buildingId",room.getFloor().getBuilding().getId(),"floorId",room.getFloor().getId(),"roomTypeId",type.path("id").asText(),"price",999999));
        assertEquals(3,created.path("capacity").asInt());assertTrue(created.path("hasBunkBeds").asBoolean());assertEquals(450000,created.path("price").asInt());assertEquals(3,created.path("beds").size());
        var usage=adminPost("/management/rooms/deletability",Map.of("id",room.getId()));assertFalse(usage.path("deletable").asBoolean());assertTrue(usage.path("usages").size()>0);
        mvc.perform(json("/management/rooms/delete",Map.of("id",created.path("id").asText())).header(HttpHeaders.AUTHORIZATION,token(admin))).andExpect(status().isNoContent());
    }
    @Test void employeeAccountCanLoginThenIsDeniedAfterStatusChangeAndSoftDeletion()throws Exception {
        new TransactionTemplate(transactionManager).executeWithoutResult(s->entityManager.createNativeQuery("create sequence if not exists employee_code_seq start with 1 increment by 1").executeUpdate());
        String username="nv-"+UUID.randomUUID();var result=adminPost("/management/employees/create",Map.of("username",username,"fullName","Nhân viên API","position","Bảo vệ","role","EMPLOYEE","buildingIds",List.of(room.getBuilding().getId())));
        String id=result.path("employee").path("id").asText(),password=result.path("temporaryPassword").asText();assertFalse(password.isBlank());assertFalse(result.path("employee").has("passwordHash"));
        var login=JSON.readTree(mvc.perform(json("/auth/login",Map.of("username",username,"password",password))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var detail=adminPost("/management/employees/detail",Map.of("id",id));assertFalse(detail.path("employee").path("lastLoginAt").isNull());assertEquals(1,detail.path("employee").path("buildings").size());
        adminPost("/management/employees/status",Map.of("id",id,"status","INACTIVE","reason","Nghỉ việc"));
        mvc.perform(post("/auth/me").header(HttpHeaders.AUTHORIZATION,"Bearer "+login.path("accessToken").asText())).andExpect(status().isUnauthorized());
        mvc.perform(json("/auth/refresh",Map.of("refreshToken",login.path("refreshToken").asText()))).andExpect(status().isUnauthorized());
        mvc.perform(json("/auth/login",Map.of("username",username,"password",password))).andExpect(status().isForbidden());
        mvc.perform(json("/management/employees/delete",Map.of("id",id)).header(HttpHeaders.AUTHORIZATION,token(admin))).andExpect(status().isOk());
        mvc.perform(json("/management/employees/detail",Map.of("id",id)).header(HttpHeaders.AUTHORIZATION,token(admin))).andExpect(status().isNotFound());
        mvc.perform(post("/management/employees/statistics").header(HttpHeaders.AUTHORIZATION,token(employee))).andExpect(status().isForbidden());
    }
    @Test void transferPreviewKeepsFrozenPricesAndLegacyAcknowledgedAmount()throws Exception {
        new TransactionTemplate(transactionManager).executeWithoutResult(s->{
            var stored=entityManager.find(RoomTransferRequest.class,transfer.getId());stored.setStatus(fit.se.smartdormitorymanagementsystemserver.enums.RoomTransferStatus.PENDING);
            stored.setOldMonthlyPrice(new java.math.BigDecimal("500000"));stored.setNewMonthlyPrice(new java.math.BigDecimal("600000"));
            stored.setPriceRemainingMonths(new java.math.BigDecimal("2.5"));stored.setPriceTotalMonths(new java.math.BigDecimal("6"));
            stored.setAcknowledgedPriceDifference(new java.math.BigDecimal("250000"));stored.getDesiredRoom().setPrice(new java.math.BigDecimal("900000"));
        });
        var preview=adminPost("/management/room-transfer-requests/price-preview",Map.of("id",transfer.getId()));
        assertEquals(500000,preview.path("currentRoomPrice").asInt());assertEquals(600000,preview.path("desiredRoomPrice").asInt());assertEquals(250000,preview.path("priceDifferenceAmount").asInt());assertEquals(2.5,preview.path("remainingMonths").asDouble());
        new TransactionTemplate(transactionManager).executeWithoutResult(s->{var stored=entityManager.find(RoomTransferRequest.class,transfer.getId());stored.setOldMonthlyPrice(null);stored.setNewMonthlyPrice(null);});
        var legacy=adminPost("/management/room-transfer-requests/price-preview",Map.of("id",transfer.getId()));assertEquals(250000,legacy.path("priceDifferenceAmount").asInt());assertTrue(legacy.path("desiredRoomPrice").isNull());
    }
    @Test void importTemplatesAreExcelAndInvalidRowsAreRejectedBeforeWriting()throws Exception {
        mvc.perform(post("/management/assets/import-template").header(HttpHeaders.AUTHORIZATION,token(admin))).andExpect(status().isOk()).andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        mvc.perform(json("/management/assets/import",Map.of("mode","INVALID","dryRun",true,"rows",List.of(Map.of("code","X"))))
            .header(HttpHeaders.AUTHORIZATION,token(admin))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
    @Test void importsAcceptOneThousandAssetsAndCreateTypedRoomsAndEmployees()throws Exception {
        String marker=UUID.randomUUID().toString().substring(0,8);var rows=new ArrayList<Map<String,Object>>();
        for(int i=0;i<1000;i++)rows.add(Map.of("code","IMP-"+marker+"-"+i,"name","Quạt "+i,"type","Điện","condition","Tốt"));
        var dry=adminPost("/management/assets/import",Map.of("mode","CREATE_ONLY","dryRun",true,"rows",rows));assertEquals(1000,dry.path("created").asInt());assertEquals(0,dry.path("skipped").asInt());
        var imported=adminPost("/management/assets/import",Map.of("mode","CREATE_ONLY","dryRun",false,"rows",rows));assertEquals(1000,imported.path("created").asInt());assertEquals(0,imported.path("errors").size());
        var type=type();String roomCode="IMP-R-"+marker;
        var roomResult=adminPost("/management/rooms/import",Map.of("mode","CREATE_ONLY","dryRun",false,"rows",List.of(Map.of("code",roomCode,"building",room.getFloor().getBuilding().getId(),"floor",room.getFloor().getId(),"roomType",type.path("code").asText()))));assertEquals(1,roomResult.path("created").asInt());
        new TransactionTemplate(transactionManager).executeWithoutResult(s->{var stored=entityManager.createQuery("select r from Room r where r.code=:code",Room.class).setParameter("code",roomCode).getSingleResult();assertEquals(3,stored.getBeds().size());assertEquals(450000,stored.getPrice().intValueExact());});
        new TransactionTemplate(transactionManager).executeWithoutResult(s->entityManager.createNativeQuery("create sequence if not exists employee_code_seq start with 1 increment by 1").executeUpdate());
        var staff=adminPost("/management/employees/import",Map.of("mode","CREATE_ONLY","dryRun",false,"rows",List.of(Map.of("username","imp-nv-"+marker,"fullName","Nhân viên import","position","Bảo vệ","gender","Nam"))));assertEquals(1,staff.path("created").asInt());assertEquals(1,staff.path("credentials").size());
    }
    @Test void structuredToolRunsAgainstRealDataThroughTheAgentAndReturnsExactCount()throws Exception {
        String marker="API-Quạt-"+UUID.randomUUID();new TransactionTemplate(transactionManager).executeWithoutResult(s->{for(int i=0;i<3;i++){var asset=new Asset();asset.setCode("AS-"+UUID.randomUUID().toString().substring(0,8));asset.setName(marker);asset.setType("Điện");asset.setCondition(i<2?AssetCondition.DAMAGED:AssetCondition.GOOD);entityManager.persist(asset);}});
        var call=new ChatAiToolExecutor.Call("c1","tra_cuu_du_lieu",Map.of("query",Map.of("entity","assets","aggregation","count","filters",List.of(Map.of("field","name","op","eq","value",marker),Map.of("field","condition","op","eq","value","DAMAGED")))));
        when(chatClient.startAgent(anyString(),nullable(String.class),anyString(),eq("ADMIN"),anyList(),anyString(),anyString(),anyString(),anyBoolean(),anyBoolean()))
            .thenReturn(new ChatAiAgentStep("tool_calls","conversation","DATA","turn",List.of(call),null,null,List.of(),false,false,false));
        when(chatClient.continueAgent(eq("turn"),anyString(),anyList())).thenReturn(new ChatAiAgentStep("answered","conversation","DATA",null,List.of(),"Có 2 tài sản hư hỏng.","interaction",List.of(),false,false,true));
        var response=adminPost("/chat-ai/messages",Map.of("question","Có bao nhiêu tài sản hư hỏng?"));assertTrue(response.path("dataAnswer").asBoolean());assertEquals(2,response.path("dataBlocks").get(0).path("stats").get(0).path("value").asInt());
    }
    @Test void employeeCannotCallTheAdminOnlyEmployeeToolThroughTheAgent()throws Exception {
        var call=new ChatAiToolExecutor.Call("c1","tra_cuu_nhan_vien",Map.of());
        when(chatClient.startAgent(anyString(),nullable(String.class),anyString(),eq("EMPLOYEE"),anyList(),anyString(),anyString(),anyString(),anyBoolean(),anyBoolean()))
            .thenReturn(new ChatAiAgentStep("tool_calls","conversation","DATA","turn",List.of(call),null,null,List.of(),false,false,false));
        when(chatClient.continueAgent(eq("turn"),anyString(),anyList())).thenReturn(new ChatAiAgentStep("answered","conversation","DATA",null,List.of(),"Thông tin nhân viên bị đoán.","interaction",List.of(),false,false,true));
        mvc.perform(json("/chat-ai/messages",Map.of("question","Có bao nhiêu nhân viên?")).header(HttpHeaders.AUTHORIZATION,token(employee))).andExpect(status().isOk()).andExpect(jsonPath("$.dataAnswer").value(false)).andExpect(jsonPath("$.dataBlocks").isEmpty());
    }
}
