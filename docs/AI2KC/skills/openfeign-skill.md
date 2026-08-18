# OpenFeign Skill — 声明式远程调用中间件

> **一句话定位**：OpenFeign 是声明式 REST 客户端，在 mall-micro-cloud 中作为微服务间远程调用的核心组件，通过接口注解即可完成 HTTP 调用，整合负载均衡和熔断降级。
> **项目模块**：mall-api（Feign 接口定义层）、所有微服务模块
> **版本**：Spring Cloud OpenFeign 4.x / Spring Cloud LoadBalancer

---

## 1. 核心概念

### 1.1 声明式编程
| 方式 | 代码量 | 可读性 | 维护性 |
|------|--------|--------|--------|
| RestTemplate | 多 | 低 | 差 |
| OpenFeign | 少 | 高 | 好 |

### 1.2 核心注解
| 注解 | 说明 |
|------|------|
| @FeignClient | 声明 Feign 客户端，指定服务名 |
| @GetMapping | GET 请求映射 |
| @PostMapping | POST 请求映射 |
| @PathVariable | 路径参数绑定 |
| @RequestParam | 查询参数绑定 |
| @RequestBody | 请求体绑定 |
| @RequestHeader | 请求头绑定 |

### 1.3 核心机制
- **动态代理**：运行时生成接口实现类
- **负载均衡**：集成 Spring Cloud LoadBalancer，支持 lb:// 协议
- **熔断降级**：集成 Sentinel/Hystrix，通过 FallbackFactory 处理
- **请求重试**：支持重试策略配置

---

## 2. 配置模板

### 2.1 Maven 依赖
```xml
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-openfeign</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.cloud</groupId>
    <artifactId>spring-cloud-starter-loadbalancer</artifactId>
</dependency>
<dependency>
    <groupId>com.alibaba.cloud</groupId>
    <artifactId>spring-cloud-starter-alibaba-sentinel</artifactId>
</dependency>
```

### 2.2 启用 Feign
```java
@SpringBootApplication
@EnableFeignClients(basePackages = "itcast.cloud.mall.api")
public class OrderServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(OrderServiceApplication.class, args);
    }
}
```

### 2.3 配置项
```yaml
spring:
  cloud:
    openfeign:
      client:
        config:
          default:
            connect-timeout: 5000
            read-timeout: 10000
            logger-level: BASIC
          product-service:
            connect-timeout: 3000
            read-timeout: 5000
      compression:
        request:
          enabled: true
        response:
          enabled: true

feign:
  sentinel:
    enabled: true
```

---

## 3. 代码示例

### 3.1 Feign 接口定义
```java
package itcast.cloud.mall.api.product;

import itcast.cloud.mall.api.product.dto.DeductStockDTO;
import itcast.cloud.mall.api.product.fallback.SkuInfoFallbackFactory;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

@FeignClient(
    name = "mall-product-service",
    path = "/api/product",
    fallbackFactory = SkuInfoFallbackFactory.class
)
public interface SkuInfoFeignClient {

    @GetMapping("/sku/{skuId}")
    Result<SkuInfoDTO> getSkuInfo(@PathVariable("skuId") Long skuId);

    @PostMapping("/sku/deduct")
    Result<Void> deductStock(@RequestBody DeductStockDTO dto);

    @GetMapping("/sku/list")
    Result<List<SkuInfoDTO>> listByIds(@RequestParam("ids") List<Long> ids);
}
```

### 3.2 FallbackFactory 实现
```java
package itcast.cloud.mall.api.product.fallback;

import itcast.cloud.mall.api.product.SkuInfoFeignClient;
import itcast.cloud.mall.api.product.dto.DeductStockDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class SkuInfoFallbackFactory implements FallbackFactory<SkuInfoFeignClient> {

    @Override
    public SkuInfoFeignClient create(Throwable cause) {
        return new SkuInfoFeignClient() {
            @Override
            public Result<SkuInfoDTO> getSkuInfo(Long skuId) {
                log.error("获取商品信息失败 skuId={}, cause={}", skuId, cause.getMessage());
                return Result.error(500, "商品服务不可用");
            }

            @Override
            public Result<Void> deductStock(DeductStockDTO dto) {
                log.error("扣减库存失败 dto={}, cause={}", dto, cause.getMessage());
                return Result.error(500, "库存服务不可用");
            }

            @Override
            public Result<List<SkuInfoDTO>> listByIds(List<Long> ids) {
                log.error("批量查询商品失败 ids={}, cause={}", ids, cause.getMessage());
                return Result.error(500, "商品服务不可用");
            }
        };
    }
}
```

### 3.3 服务调用
```java
@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements IOrderService {

    private final SkuInfoFeignClient skuInfoFeignClient;
    private final CartFeignClient cartFeignClient;

    @Override
    public OrderDTO createOrder(OrderCreateDTO dto) {
        // 1. 查询商品信息
        Result<SkuInfoDTO> productResult = skuInfoFeignClient.getSkuInfo(dto.getSkuId());
        if (productResult.isError()) {
            throw new BusinessException("获取商品信息失败");
        }
        // 2. 扣减库存
        DeductStockDTO deductDTO = new DeductStockDTO(dto.getSkuId(), dto.getQuantity());
        Result<Void> deductResult = skuInfoFeignClient.deductStock(deductDTO);
        if (deductResult.isError()) {
            throw new BusinessException("库存不足");
        }
        // 3. 清空购物车已选商品
        cartFeignClient.removeCheckedItems(dto.getUserId());
        // 4. 创建订单
        return orderInfoService.createOrder(dto);
    }
}
```

### 3.4 请求日志配置
```java
@Configuration
public class FeignConfig {
    @Bean
    Logger.Level feignLoggerLevel() {
        return Logger.Level.FULL; // NONE / BASIC / HEADERS / FULL
    }
}
```

---

## 4. 场景实战

### 4.1 服务间调用链路
```
订单服务 (mall-order-service)
  → 用户服务 (Feign) 获取用户地址
  → 商品服务 (Feign) 获取商品信息
  → 库存服务 (Feign) 扣减库存
  → 支付服务 (Feign) 创建支付记录
```

### 4.2 请求压缩
在大数据量传输时启用压缩：
```yaml
spring.cloud.openfeign.compression.request.enabled: true
spring.cloud.openfeign.compression.response.enabled: true
```

---

## 5. 面试必备

| 问题 | 要点 |
|------|------|
| Feign 原理？ | 动态代理生成接口实现，通过 RestTemplate 发送 HTTP 请求 |
| Feign 和 RestTemplate 选择？ | Feign 声明式简洁，RestTemplate 灵活 |
| Feign 负载均衡？ | 集成 Spring Cloud LoadBalancer，替换了 Ribbon |
| 熔断降级配置？ | fallback 或 fallbackFactory + Sentinel |
| 超时配置？ | connect-timeout + read-timeout，可针对服务单独配置 |
| 请求压缩？ | 开启 compression 减少传输数据量 |
| 日志级别？ | NONE/BASIC/HEADERS/FULL，生产用 BASIC |
| 如何传递用户信息？ | 拦截器 RequestInterceptor 传递 Token |

---

## 6. 故障排查

### 6.1 调用失败
```bash
# 开启日志
logging.level.itcast.cloud.mall.api: DEBUG

# 查看服务是否注册
curl http://192.168.150.101:8848/nacos/v1/ns/instance/list?serviceName=mall-product-service
```

### 6.2 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 服务名找不到 | 检查 Nacos 注册 | 确认服务名一致 |
| 超时 | 检查后端服务 | 增加超时时间 |
| 熔断触发 | 查看 Fallback 日志 | 检查后端服务健康 |
| 路径 404 | 检查 @FeignClient/Path | 确认路径一致 |

---

## 7. 参考链接

- [Spring Cloud OpenFeign 文档](https://docs.spring.io/spring-cloud-openfeign/docs/current/reference/html/)
- [Spring Cloud LoadBalancer](https://docs.spring.io/spring-cloud-commons/docs/current/reference/html/#spring-cloud-loadbalancer)