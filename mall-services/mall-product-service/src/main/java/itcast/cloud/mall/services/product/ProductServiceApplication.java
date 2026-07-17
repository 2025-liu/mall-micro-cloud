package itcast.cloud.mall.services.product;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 商品服务启动类
 * @author Yjson
 * @date 2026/6/8 9:19
 */
@SpringBootApplication(scanBasePackages = "itcast.cloud.mall")
@MapperScan(value = "itcast.cloud.mall.services.product.mapper")
public class ProductServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(ProductServiceApplication.class, args);
    }
}
