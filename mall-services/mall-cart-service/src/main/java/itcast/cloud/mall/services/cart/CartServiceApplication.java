package itcast.cloud.mall.services.cart;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;

/**
 * 购物车服务启动类
 * @author Yjson
 * @date 2026/6/8 9:19
 */
@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class})
public class CartServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(CartServiceApplication.class, args);
    }
}
