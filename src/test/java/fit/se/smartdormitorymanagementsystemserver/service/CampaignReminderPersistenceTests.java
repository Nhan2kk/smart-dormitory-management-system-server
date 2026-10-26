package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import fit.se.smartdormitorymanagementsystemserver.models.CampaignReminderConfiguration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class CampaignReminderPersistenceTests {
    @Test void milestonesSurviveReloadAndCanBeAddedEditedAndRemoved() throws Exception {
        try (var factory = fit.se.smartdormitorymanagementsystemserver.models.EntityRelationshipSchemaTests
                .configuration("campaign_reminder_test").buildSessionFactory()) {
            factory.inTransaction(session -> {
                var configuration = new CampaignReminderConfiguration();
                configuration.setId("DEFAULT");
                configuration.setDaysBefore(new ArrayList<>(List.of(14, 30, 45)));
                session.persist(configuration);
            });
            factory.inTransaction(session -> {
                var configuration = session.find(CampaignReminderConfiguration.class, "DEFAULT");
                assertEquals(List.of(14, 30, 45), configuration.getDaysBefore());
                configuration.setDaysBefore(new ArrayList<>(List.of(7, 30, 45, 65)));
            });
            factory.inTransaction(session -> {
                var configuration = session.find(CampaignReminderConfiguration.class, "DEFAULT");
                assertEquals(List.of(7, 30, 45, 65), configuration.getDaysBefore());
                configuration.setDaysBefore(new ArrayList<>(List.of(65)));
            });
            factory.inTransaction(session -> assertEquals(List.of(65),
                    session.find(CampaignReminderConfiguration.class, "DEFAULT").getDaysBefore()));
        }
    }
}
