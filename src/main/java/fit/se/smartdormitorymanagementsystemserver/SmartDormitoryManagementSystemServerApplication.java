package fit.se.smartdormitorymanagementsystemserver;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Điểm khởi chạy Backend Server của hệ thống quản lý KTX (bật lịch chạy định kỳ). */
@SpringBootApplication
@EnableScheduling
public class SmartDormitoryManagementSystemServerApplication {

    /** Khởi động ứng dụng Spring Boot. */
    public static void main(String[] args) {
        SpringApplication.run(SmartDormitoryManagementSystemServerApplication.class, args);
    }

}
