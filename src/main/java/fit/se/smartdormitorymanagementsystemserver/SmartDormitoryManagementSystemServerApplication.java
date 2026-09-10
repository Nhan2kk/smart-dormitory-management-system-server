package fit.se.smartdormitorymanagementsystemserver;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SmartDormitoryManagementSystemServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartDormitoryManagementSystemServerApplication.class, args);
    }

}
