package fit.se.smartdormitorymanagementsystemserver.config;

import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.jpa.autoconfigure.EntityManagerFactoryDependsOnPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/** Bật bằng app.schema-migrations.enabled=true; script chạy theo thứ tự tên file, trước EntityManagerFactory. */
@Configuration
@ConditionalOnProperty(name = "app.schema-migrations.enabled", havingValue = "true")
public class SchemaMigrationConfig {
    static final String BEAN_NAME = "schemaMigrations";

    /** Danh sách script SQL migration (sắp theo tên file) chạy trước khi Hibernate kiểm tra schema. */
    @Bean(name = BEAN_NAME)
    SchemaMigrations schemaMigrations(
            DataSource dataSource,
            @Value("${app.schema-migrations.location:classpath:database/migrations/*.sql}") String location)
            throws IOException {
        List<Resource> scripts = Arrays.stream(new PathMatchingResourcePatternResolver().getResources(location))
                .sorted(Comparator.comparing(Resource::getFilename))
                .toList();
        return new SchemaMigrations(dataSource, scripts);
    }

    /** Hibernate validate chỉ chạy sau khi migration đã xong. */
    @Bean
    static EntityManagerFactoryDependsOnPostProcessor entityManagerFactoryAfterSchemaMigrations() {
        return new EntityManagerFactoryDependsOnPostProcessor(BEAN_NAME);
    }
}
