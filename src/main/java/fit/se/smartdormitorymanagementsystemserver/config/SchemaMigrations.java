package fit.se.smartdormitorymanagementsystemserver.config;

import java.util.List;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/**
 * Chạy các script cấu trúc idempotent trước khi Hibernate kiểm tra schema (prod dùng ddl-auto=validate). Lỗi
 * script làm ứng dụng dừng khởi động để không chạy trên schema thiếu.
 */
public class SchemaMigrations implements InitializingBean {
    private static final Logger log = LoggerFactory.getLogger(SchemaMigrations.class);

    private final DataSource dataSource;
    private final List<Resource> scripts;

    /** Tạo bộ chạy migration với datasource và danh sách script. */
    public SchemaMigrations(DataSource dataSource, List<Resource> scripts) {
        this.dataSource = dataSource;
        this.scripts = List.copyOf(scripts);
    }

    /** Chạy lần lượt từng script migration (idempotent) khi bean được khởi tạo. */
    @Override
    public void afterPropertiesSet() {
        for (Resource script : scripts) {
            ResourceDatabasePopulator populator = new ResourceDatabasePopulator(script);
            populator.setSqlScriptEncoding("UTF-8");
            DatabasePopulatorUtils.execute(populator, dataSource);
            log.info("Đã áp dụng migration {}", script.getFilename());
        }
    }
}
