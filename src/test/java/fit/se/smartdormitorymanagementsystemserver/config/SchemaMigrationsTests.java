package fit.se.smartdormitorymanagementsystemserver.config;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

/** Migration cấu trúc phải chạy được trên schema cũ (chưa có bảng nhân viên mới) và chạy lại không lỗi. */
class SchemaMigrationsTests {
    @Test
    void employeeMigrationUpgradesAnOldSchemaAndCanRunTwice() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:schema_migrations;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("create table users (id varchar(36) primary key, username varchar(100))");
        jdbc.execute("create table buildings (id varchar(36) primary key)");
        jdbc.execute("create table employees (user_id varchar(36) primary key references users(id), "
                + "employee_code varchar(30), status varchar(30))");
        jdbc.update("insert into users(id, username) values ('u1', 'nv1')");
        jdbc.update("insert into employees(user_id, employee_code, status) values ('u1', 'NV7', 'ACTIVE')");

        var migrations = new SchemaMigrations(dataSource,
                List.of(new ClassPathResource("database/migrations/2026_10_31_employee_management.sql")));
        migrations.afterPropertiesSet();
        migrations.afterPropertiesSet();

        assertEquals(0, jdbc.queryForObject("select count(*) from employee_buildings", Integer.class));
        assertNull(jdbc.queryForObject("select hired_date from employees where user_id='u1'", Object.class));
        assertNull(jdbc.queryForObject("select last_login_at from users where id='u1'", Object.class));
        assertEquals(1L, jdbc.queryForObject("select nextval('employee_code_seq')", Long.class));
    }
}
