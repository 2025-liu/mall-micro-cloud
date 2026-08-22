package itcast.cloud.mall.services.aisearch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;

@SpringBootApplication(scanBasePackages = "itcast.cloud.mall",exclude = {DataSourceAutoConfiguration.class})
public class AiSearchServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(AiSearchServiceApplication.class, args);
    }
} 
