package itcast.cloud.mall.services.order;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 订单服务启动类
 * @author Yjson
 * @date 2026/6/8 9:19
 */
@SpringBootApplication(scanBasePackages = "itcast.cloud.mall")
@MapperScan("itcast.cloud.mall.services.order.mapper")
public class OrderServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(OrderServiceApplication.class, args);
    }
}
