package fit.se.smartdormitorymanagementsystemserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import fit.se.smartdormitorymanagementsystemserver.models.CampaignReminderConfiguration;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;

class CampaignReminderPersistenceTests {
    @Test void milestonesSurviveReloadAndCanBeAddedEditedAndRemoved() {
        try (var factory = new Configuration().addAnnotatedClass(CampaignReminderConfiguration.class)
                .setProperty("hibernate.connection.driver_class", "org.h2.Driver")
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:campaign_reminder_test;DB_CLOSE_DELAY=-1")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .buildSessionFactory()) {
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
