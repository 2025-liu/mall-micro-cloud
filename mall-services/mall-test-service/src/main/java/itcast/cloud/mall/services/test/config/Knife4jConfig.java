package itcast.cloud.mall.services.test.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class Knife4jConfig {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .servers(List.of(
                        new Server().url("http://localhost:10010").description("直连"),
                        new Server().url("http://localhost:9000/api").description("网关")
                ))
                .info(new Info()
                        .title("测试服务接口文档")
                        .version("V1.0.0")
                        .description("测试模块：Feign 调用验证、健康检查"));
    }

    @Bean
    public GroupedOpenApi testGroup() {
        return GroupedOpenApi.builder()
                .group("api")
                .displayName("测试模块")
                .packagesToScan("itcast.cloud.mall.services.test.controller")
                .build();
    }
}
