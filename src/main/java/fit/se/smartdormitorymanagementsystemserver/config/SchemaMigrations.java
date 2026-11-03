package fit.se.smartdormitorymanagementsystemserver.config;

import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * Chạy các script cấu trúc idempotent trước khi Hibernate kiểm tra schema (prod dùng ddl-auto=validate). Lỗi
 * script làm ứng dụng dừng khởi động để không chạy trên schema thiếu.
 */
public class SchemaMigrations implements InitializingBean {
    private static final Logger log = LoggerFactory.getLogger(SchemaMigrations.class);
    private static final String SINGLE_STATEMENT_DIRECTIVE = "-- @statement-separator: EOF";

    private final DataSource dataSource;
    private final List<Resource> scripts;

    /** Tạo bộ chạy migration với datasource và danh sách script. */
    public SchemaMigrations(DataSource dataSource, List<Resource> scripts) {
        this.dataSource = dataSource;
        this.scripts = List.copyOf(scripts);
    }

    /** Chạy lần lượt từng script migration (idempotent) khi bean được khởi tạo. */
    @Override
    public void afterPropertiesSet() throws java.io.IOException {
        for (Resource script : scripts) {
            ResourceDatabasePopulator populator = new ResourceDatabasePopulator(script);
            populator.setSqlScriptEncoding("UTF-8");
            // PostgreSQL dollar-quoted bodies contain semicolons that ScriptUtils must not split.
            // Opt in per script so existing plain SQL migrations retain their statement handling.
            if (script.getContentAsString(StandardCharsets.UTF_8).lines()
                    .anyMatch(SINGLE_STATEMENT_DIRECTIVE::equals)) {
                populator.setSeparator(ScriptUtils.EOF_STATEMENT_SEPARATOR);
            }
            DatabasePopulatorUtils.execute(populator, dataSource);
            log.info("Đã áp dụng migration {}", script.getFilename());
        }
    }
}
