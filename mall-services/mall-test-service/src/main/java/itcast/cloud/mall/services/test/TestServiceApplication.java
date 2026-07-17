package itcast.cloud.mall.services.test;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication(
        scanBasePackages = "itcast.cloud.mall",
        // 禁用数据源自动配置
        exclude = {DataSourceAutoConfiguration.class}
)
public class TestServiceApplication {
    public static void main(String[] args) {
       SpringApplication.run(TestServiceApplication.class, args);
    }
}