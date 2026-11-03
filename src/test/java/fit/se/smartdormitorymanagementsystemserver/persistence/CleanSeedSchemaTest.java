package fit.se.smartdormitorymanagementsystemserver.persistence;

import static org.junit.jupiter.api.Assertions.*;

import fit.se.smartdormitorymanagementsystemserver.models.Student;
import fit.se.smartdormitorymanagementsystemserver.repository.StudentRepository;
import fit.se.smartdormitorymanagementsystemserver.service.StudentResidencyResolver;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** Read-only assertions on the explicitly reset local seed database. */
@EnabledIfSystemProperty(named = "entity.clone.jdbc.url", matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/entity_phase_two_clone_[0-9]+")
class CleanSeedSchemaTest {
    @Test
    void defaultSeedsProduceACleanUsableSchemaAndAccounts() {
        var properties = new Properties(); properties.setProperty("user", "entity_test");
        properties.setProperty("options", "-c default_transaction_read_only=on -c statement_timeout=15000");
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(System.getProperty("entity.clone.jdbc.url"), properties));
        assertEquals(210L, jdbc.queryForObject("select count(*) from students", Long.class));
        assertEquals(420L, jdbc.queryForObject("select count(*) from student_emergency_contacts", Long.class));
        assertEquals(30L, jdbc.queryForObject("select count(*) from rooms", Long.class));
        assertEquals(30L, jdbc.queryForObject("select count(*) from iot_devices", Long.class));
        assertEquals(30L, jdbc.queryForObject("select count(*) from iot_devices d join rooms r on r.id=d.room_id and r.code=d.room_code", Long.class));
        assertEquals(1L, jdbc.queryForObject("select count(*) from iot_devices where physical_installed", Long.class));
        assertEquals(2L, jdbc.queryForObject("select count(*) from employees", Long.class));
        assertEquals(0L, jdbc.queryForObject("select count(*) from registrations", Long.class));
        assertEquals(0L, jdbc.queryForObject("""
                select count(*) from students where status <> 'ACTIVE'
                or building is not null or floor is not null or room_number is not null or bed_number is not null
                or start_date is not null or end_date is not null
                """, Long.class));
        assertEquals(118L, jdbc.queryForObject("select count(*) from beds", Long.class));
        assertEquals(0L, jdbc.queryForObject("select count(*) from beds where student_id is not null or status in ('OCCUPIED','RESERVED')", Long.class));
        assertEquals(0L, jdbc.queryForObject("select count(*) from rooms where status='ACTIVE'", Long.class));
        assertEquals(8L, jdbc.queryForObject("select count(*) from beds b join rooms r on r.id=b.room_id where b.status='MAINTENANCE' and r.status='MAINTENANCE'", Long.class));
        assertEquals(0L, jdbc.queryForObject("""
                select count(*) from information_schema.columns c join (values
                ('rooms','building_id'),('registrations','room_id'),('check_in_records','room_id'),('check_in_records','student_id'),
                ('room_checkout_requests','room_id'),('room_transfer_requests','current_room_id'),('room_transfer_requests','desired_room_id'),
                ('residency_records','room_id'),('residency_records','old_room_id'),('room_utility_report','room_id'),
                ('room_utility_violation','room_id'),('room_utility_discipline_proposal','room_id')) retired(t,n)
                on c.table_name=retired.t and c.column_name=retired.n where c.table_schema='public'
                """, Long.class));
        assertEquals(12L, jdbc.queryForObject("select count(*) from pg_constraint where conname like '%_snapshot' and contype='f' and convalidated", Long.class));
        var encoder = new BCryptPasswordEncoder();
        for (String username : java.util.List.of("admin", "employee01")) {
            assertTrue(encoder.matches("123456789", jdbc.queryForObject("select password_hash from users where username=?", String.class, username)));
        }
        assertTrue(encoder.matches("123456789", jdbc.queryForObject("select u.password_hash from users u join students s on s.user_id=u.id limit 1", String.class)));
    }

    @Test
    void defaultStudentsResolveAndFilterAsNotRegistered() {
        var properties = new Properties(); properties.setProperty("user", "entity_test");
        properties.setProperty("options", "-c default_transaction_read_only=on -c statement_timeout=15000");
        var factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(new DriverManagerDataSource(System.getProperty("entity.clone.jdbc.url"), properties));
        factory.setPackagesToScan("fit.se.smartdormitorymanagementsystemserver.models");
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "validate",
                "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy"));
        try {
            factory.afterPropertiesSet();
            var em = factory.getObject().createEntityManager();
            try {
                em.getTransaction().begin();
                var students = em.createQuery("from Student", Student.class).getResultList();
                var resolver = new StudentResidencyResolver(em);
                var statuses = resolver.resolve(students);
                assertEquals(210, statuses.size());
                assertTrue(statuses.values().stream().allMatch(StudentResidencyResolver.NOT_REGISTERED::equals));
                var repository = new JpaRepositoryFactory(em).getRepository(StudentRepository.class);
                for (String status : StudentResidencyResolver.ALL) {
                    assertEquals(StudentResidencyResolver.NOT_REGISTERED.equals(status) ? 210L : 0L,
                            repository.count(resolver.filter(status)), status);
                }
                assertEquals(210L, repository.count(resolver.filter("pending")));
            } finally {
                if (em.getTransaction().isActive()) em.getTransaction().rollback();
                em.close();
            }
        } finally {
            factory.destroy();
        }
    }
}
