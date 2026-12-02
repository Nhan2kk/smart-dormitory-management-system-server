package fit.se.smartdormitorymanagementsystemserver.service.chatai.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import fit.se.smartdormitorymanagementsystemserver.dto.chatai.ChatAiDataBlock;
import fit.se.smartdormitorymanagementsystemserver.enums.RegistrationStatus;
import fit.se.smartdormitorymanagementsystemserver.models.RegistrationCampaign;
import fit.se.smartdormitorymanagementsystemserver.service.RegistrationCampaignService;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiDataShaper;
import fit.se.smartdormitorymanagementsystemserver.service.chatai.ChatAiToolArguments;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Số "đã đăng ký" mà chatbot đọc phải khớp số trên trang chi tiết đợt đăng ký. */
class RegistrationCampaignsToolTest {

    @Test
    @SuppressWarnings("unchecked")
    void registeredCountsOnlyRegistrationsHoldingQuota() {
        RegistrationCampaign campaign = new RegistrationCampaign();
        campaign.setId("campaign-1");
        campaign.setCode("DK262549E762");
        campaign.setName("Đăng ký KTX đợt 2 năm 2026");
        campaign.setTotalQuota(30);
        campaign.setRegistrationStart(OffsetDateTime.of(2026, 11, 4, 16, 0, 0, 0, ZoneOffset.UTC));
        campaign.setRegistrationEnd(OffsetDateTime.of(2026, 12, 3, 17, 0, 0, 0, ZoneOffset.UTC));

        EntityManager entityManager = mock(EntityManager.class);
        TypedQuery<RegistrationCampaign> campaigns = mock(TypedQuery.class);
        when(entityManager.createQuery(anyString(), eq(RegistrationCampaign.class))).thenReturn(campaigns);
        when(campaigns.setHint(anyString(), any())).thenReturn(campaigns);
        when(campaigns.getResultList()).thenReturn(List.of(campaign));

        TypedQuery<Long> counts = mock(TypedQuery.class);
        when(entityManager.createQuery(anyString(), eq(Long.class))).thenReturn(counts);
        when(counts.setParameter(eq("id"), eq("campaign-1"))).thenReturn(counts);
        TypedQuery<Long> occupying = mock(TypedQuery.class);
        TypedQuery<Long> paid = mock(TypedQuery.class);
        when(counts.setParameter("statuses", RegistrationCampaignService.OCCUPYING_STATUSES)).thenReturn(occupying);
        when(counts.setParameter(
                        "statuses",
                        List.of(RegistrationStatus.PAID, RegistrationStatus.APPROVED, RegistrationStatus.COMPLETED)))
                .thenReturn(paid);
        when(occupying.getSingleResult()).thenReturn(16L);
        when(paid.getSingleResult()).thenReturn(16L);

        TypedQuery<Object[]> quotas = mock(TypedQuery.class);
        when(entityManager.createQuery(anyString(), eq(Object[].class))).thenReturn(quotas);
        when(quotas.setParameter(anyString(), any())).thenReturn(quotas);
        when(quotas.getResultList()).thenReturn(List.of());

        DatabaseQueryReader reader = mock(DatabaseQueryReader.class);
        when(reader.table(anyString(), any(), anyLong()))
                .thenReturn(ChatAiDataBlock.table("campaigns", "all", List.of(), List.of(), 1));
        RegistrationCampaignsTool tool =
                new RegistrationCampaignsTool(new ChatAiDataShaper(JsonMapper.builder().build()), reader, entityManager);

        JsonNode row = tool.execute(ChatAiToolArguments.empty()).data().get("items").get(0);

        assertThat(row.get("registered").asLong()).isEqualTo(16L);
        assertThat(row.get("paid").asLong()).isEqualTo(16L);
    }
}
