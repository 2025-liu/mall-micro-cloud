package itcast.cloud.mall.services.seckill.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;

/**
 * Knife4j配置类 - 秒杀服务
 */
@Configuration
public class Knife4jConfig {
    private static final String SECURITY_SCHEME_NAME = HttpHeaders.AUTHORIZATION;

    /**
     * 文档基础信息+全局鉴权
     */
    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("秒杀服务接口文档")
                        .version("V1.0.0")
                        .description("秒杀模块：秒杀活动展示、秒杀商品管理、库存预热与递减、分布式锁等接口")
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

    /**
     * 分组配置 - 秒杀模块
     */
    @Bean
    public GroupedOpenApi seckillGroup() {
        return GroupedOpenApi.builder()
                .group("api")
                .displayName("秒杀模块")
                .packagesToScan("itcast.cloud.mall.services.seckill.controller")
                .build();
    }
}