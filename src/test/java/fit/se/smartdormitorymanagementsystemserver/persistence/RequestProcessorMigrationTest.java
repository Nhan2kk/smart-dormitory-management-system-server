package fit.se.smartdormitorymanagementsystemserver.persistence;

import static org.junit.jupiter.api.Assertions.*;

import fit.se.smartdormitorymanagementsystemserver.config.SchemaMigrations;
import fit.se.smartdormitorymanagementsystemserver.config.SchemaMigrationConfig;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

/** Opt-in startup migration checks. Writes only to the explicitly named localhost clone. */
@EnabledIfSystemProperty(named = "entity.clone.jdbc.url", matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/entity_phase_two_clone_[0-9]+")
class RequestProcessorMigrationTest {
    @Test
    void productionMigrationRunnerAppliesAndRepeatsTheProcessorScript() throws Exception {
        var dataSource = new DriverManagerDataSource(System.getProperty("entity.clone.jdbc.url"), "entity_test", "");
        var jdbc = new JdbcTemplate(dataSource);
        long before = jdbc.queryForObject("select count(*) from registrations", Long.class);
        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("migrationTest",
                    Map.of("app.schema-migrations.enabled", "true")));
            context.registerBean(javax.sql.DataSource.class, () -> dataSource);
            context.register(SchemaMigrationConfig.class);
            context.registerBean("entityManagerFactory", LocalContainerEntityManagerFactoryBean.class, () -> {
                var factory = new LocalContainerEntityManagerFactoryBean();
                factory.setDataSource(dataSource);
                factory.setPackagesToScan("fit.se.smartdormitorymanagementsystemserver.models");
                factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
                factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "validate",
                        "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy"));
                return factory;
            });
            // Uses the production conditional configuration, script discovery and EMF dependency ordering.
            context.refresh();
            assertNotNull(context.getBean(jakarta.persistence.EntityManagerFactory.class));
            context.getBean(SchemaMigrations.class).afterPropertiesSet();
        }
        assertEquals(before, jdbc.queryForObject("select count(*) from registrations", Long.class));
        assertEquals(4, jdbc.queryForObject("""
                select count(*) from pg_constraint where conname in
                ('fk_registration_processor_user','fk_transfer_processor_user','fk_checkout_processor_user','fk_maintenance_processor_user')
                and convalidated
                """, Integer.class));
    }
}
