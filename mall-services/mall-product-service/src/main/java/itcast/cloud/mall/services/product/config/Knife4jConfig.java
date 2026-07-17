package itcast.cloud.mall.services.product.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;

import java.util.List;

@Configuration
public class Knife4jConfig {
    private static final String SECURITY_SCHEME_NAME = HttpHeaders.AUTHORIZATION;

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .servers(List.of(
                        new Server().url("http://localhost:9001").description("直连"),
                        new Server().url("http://localhost:9000/api").description("网关")
                ))
                .info(new Info()
                        .title("商品服务接口文档")
                        .version("V1.0.0")
                        .description("商品模块：类别、品牌、商品CRUD接口")
                        .contact(new Contact().name("后端开发组").email("yjs_0831@qq.com"))
                )
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME))
                .components(new Components()
                        .addSecuritySchemes(SECURITY_SCHEME_NAME,
                                new SecurityScheme()
                                        .name(SECURITY_SCHEME_NAME)
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.HEADER)
                                        .description("请输入登录接口返回的 Token 字符串")));
    }

    // 分组、指定扫描包（如果没有分组，此配置可以不要）
    @Bean
    public GroupedOpenApi productGroup() {
        return GroupedOpenApi.builder()
                .group("api")
                .displayName("商品模块")
                .packagesToScan("itcast.cloud.mall.services.product.controller")
                .build();
    }
}