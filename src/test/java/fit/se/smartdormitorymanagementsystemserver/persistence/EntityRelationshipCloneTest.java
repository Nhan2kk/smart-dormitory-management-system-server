package fit.se.smartdormitorymanagementsystemserver.persistence;

import static org.junit.jupiter.api.Assertions.*;

import fit.se.smartdormitorymanagementsystemserver.common.persistence.SnapshotLocationResolver;
import fit.se.smartdormitorymanagementsystemserver.models.*;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

/** Opt-in, read-only validation against a restored localhost clone. Never creates/updates schema. */
@EnabledIfSystemProperty(named = "entity.clone.jdbc.url", matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/entity_phase_two_clone_[0-9]+")
class EntityRelationshipCloneTest {
    @Test
    void migratedSchemaAndExistingRowsRemainCompatible() {
        var factory = new LocalContainerEntityManagerFactoryBean();
        String url = System.getProperty("entity.clone.jdbc.url");
        var properties = new java.util.Properties();
        properties.setProperty("user", "entity_test");
        properties.setProperty("options", "-c default_transaction_read_only=on -c statement_timeout=15000");
        factory.setDataSource(new DriverManagerDataSource(url, properties));
        factory.setPackagesToScan("fit.se.smartdormitorymanagementsystemserver.models");
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of(
                "hibernate.hbm2ddl.auto", "validate",
                "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy"));
        try {
            factory.afterPropertiesSet();
            var em = factory.getObject().createEntityManager();
            try {
                em.getTransaction().begin();
                // Every mapped table/column must be selectable on the restored schema.
                for (var entity : em.getMetamodel().getEntities()) {
                    em.createQuery("from " + entity.getName(), entity.getJavaType()).setMaxResults(1).getResultList();
                }
                var locations = new SnapshotLocationResolver(em);
                for (var registration : em.createQuery("from Registration", Registration.class).getResultList()) {
                    assertEquals(column(em, "registrations", "building_id", registration.getId()), registration.getLocationSnapshot().getBuildingId());
                    assertEquals(column(em, "registrations", "floor_id", registration.getId()), registration.getLocationSnapshot().getFloorId());
                    assertEquals(column(em, "registrations", "room_id", registration.getId()), registration.getRoom().getId());
                    assertNotNull(locations.building(registration.getLocationSnapshot()).getName());
                }
                for (var record : em.createQuery("from CheckInRecord", CheckInRecord.class).getResultList()) {
                    assertEquals(column(em, "check_in_records", "student_id", record.getId()), record.studentId());
                    assertEquals(column(em, "check_in_records", "room_id", record.getId()), record.getRoom().getId());
                }
                for (String entity : java.util.List.of("Registration", "RoomTransferRequest", "RoomCheckoutRequest", "SupportMaintenanceRequest")) {
                    em.createQuery("select r.id, r.processedBy, processor.id from " + entity
                            + " r left join r.processedByUser processor", Object[].class).getResultList();
                }
                em.getTransaction().rollback();
            } finally {
                if (em.getTransaction().isActive()) em.getTransaction().rollback();
                em.close();
            }
        } finally {
            factory.destroy();
        }
    }

    private Object column(jakarta.persistence.EntityManager em, String table, String column, String id) {
        return em.createNativeQuery("select " + column + " from " + table + " where id=:id", Object.class)
                .setParameter("id", id).getSingleResult();
    }
}
