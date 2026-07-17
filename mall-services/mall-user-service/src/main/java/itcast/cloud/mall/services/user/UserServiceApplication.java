package itcast.cloud.mall.services.user;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;

/**
 * 用户服务启动类
 * @author Yjson
 * @date 2026/6/8 9:19
 */
@MapperScan(basePackages = "itcast.cloud.mall.services.user.mapper")
@ComponentScan(basePackages = {"itcast.cloud.mall.common", "itcast.cloud.mall.services.user"})
@SpringBootApplication
public class UserServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(UserServiceApplication.class, args);
    }
}
