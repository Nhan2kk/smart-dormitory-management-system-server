package fit.se.smartdormitorymanagementsystemserver.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Cấu hình tài liệu Swagger/OpenAPI của server. */
@Configuration
public class OpenApiConfig {
    private static final String BEARER_AUTH = "bearerAuth";

    /** Thông tin API và cơ chế xác thực Bearer JWT hiển thị trên Swagger UI. */
    @Bean
    OpenAPI serverOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Smart Dormitory Management System API")
                        .version("v1"))
                .components(new Components().addSecuritySchemes(
                        BEARER_AUTH,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }
}
