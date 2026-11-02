package fit.se.smartdormitorymanagementsystemserver.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Cấu hình xử lý bất đồng bộ cho request nặng (xuất Excel, tải nhiều tệp). */
@Configuration
public class ReportAsyncConfig implements WebMvcConfigurer {
    /** Pool 2–4 luồng, hàng đợi 8, chờ tác vụ xong khi tắt ứng dụng (tối đa 30 giây). */
    @Bean
    public ThreadPoolTaskExecutor reportExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(8);
        executor.setThreadNamePrefix("file-task-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        return executor;
    }
    /** Request trả {@code Callable} chạy trên pool trên và không bị giới hạn thời gian. */
    @Override
    public void configureAsyncSupport(AsyncSupportConfigurer configurer) {
        configurer.setTaskExecutor(reportExecutor());
        configurer.setDefaultTimeout(0);
    }
}
