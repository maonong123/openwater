package org.openwater.web.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI openwaterOpenApi() {
        return new OpenAPI().info(new Info()
            .title("OpenWater API")
            .description("开源水务收费管理系统 · 模块化单体")
            .version("0.1.0"));
    }
}
