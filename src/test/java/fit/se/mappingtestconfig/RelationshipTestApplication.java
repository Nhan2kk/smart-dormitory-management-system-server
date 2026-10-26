package fit.se.mappingtestconfig;

import fit.se.smartdormitorymanagementsystemserver.SmartDormitoryManagementSystemServerApplication;
import fit.se.smartdormitorymanagementsystemserver.config.PermissionDataInitializer;
import fit.se.smartdormitorymanagementsystemserver.config.RoomUtilitySchedulingConfig;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/** The production web/security/service graph, with no scheduling or external Mongo connections. */
@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration(excludeName = {
        "org.springframework.boot.mongodb.autoconfigure.MongoAutoConfiguration",
        "org.springframework.boot.data.mongodb.autoconfigure.DataMongoAutoConfiguration",
        "org.springframework.boot.data.mongodb.autoconfigure.DataMongoRepositoriesAutoConfiguration"
})
@EntityScan("fit.se.smartdormitorymanagementsystemserver.models")
@EnableJpaRepositories("fit.se.smartdormitorymanagementsystemserver.repository")
@ComponentScan(basePackages = "fit.se.smartdormitorymanagementsystemserver", excludeFilters =
        @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = {
                SmartDormitoryManagementSystemServerApplication.class,
                PermissionDataInitializer.class,
                RoomUtilitySchedulingConfig.class
        }))
public class RelationshipTestApplication {}
