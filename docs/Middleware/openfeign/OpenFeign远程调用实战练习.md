# OpenFeign 远程调用实战练习

> **编写说明**: 本实战练习围绕 Spring Cloud Alibaba mall-micro-cloud 项目，通过 5 个递进式练习，覆盖 OpenFeign 从基础契约设计到生产级高可用的完整链路。每个练习提供原理剖析、思维链图解、代码实现、测试验收标准和架构师点评。
> **适用场景**: Spring Cloud Alibaba mall-micro-cloud 项目
> **前置知识**: Spring Boot 3.x, Spring Cloud, Nacos 注册中心
> **技术栈**: Spring Cloud OpenFeign 4.x + Sentinel + Spring Cloud LoadBalancer

---

## 练习1: Feign 契约优先设计——接口定义与自动扫描

### 1. 场景需求与问题驱动

在 mall-micro-cloud 项目中，订单服务（mall-order-service）创建订单时需要调用商品服务（mall-product-service）查询 SKU 的库存、价格、规格等详情。传统做法使用 `RestTemplate` 硬编码 URL：

```java
// 传统 RestTemplate 方式——存在大量模板代码和硬编码问题
String url = "http://mall-product-service/product/product/detail/" + spuId;
Result<ProductDetailDTO> result = restTemplate.getForObject(url, Result.class);
```

**痛点**：
1. URL 硬编码，服务名、路径散落在代码各处，维护困难。
2. 返回值类型不安全，需要手动进行 JSON 反序列化。
3. 跨服务调用缺乏统一的契约约束，调用方和被调用方容易不同步。
4. 负载均衡、熔断降级等能力需要额外配置。

### 2. 抽象概念提取

#### 【原理剖析】Feign 契约优先设计：接口即契约

OpenFeign 借鉴了 Retrofit 的声明式思想，将 HTTP API 抽象为 Java 接口。其核心机制：

1. **动态代理**：`@FeignClient` 注解的接口在 Spring 容器启动时由 `FeignClientFactoryBean` 创建 JDK 动态代理。
2. **契约解析**：`SpringMvcContract` 解析 Spring MVC 注解（`@RequestMapping`、`@GetMapping`、`@PathVariable` 等），将其映射为 Feign 内部的 `RequestTemplate`。
3. **编码解码**：`Encoder`/`Decoder` 负责请求体的序列化和响应体的反序列化，默认集成 Spring 的 `HttpMessageConverters`。
4. **负载均衡**：通过 `FeignBlockingLoadBalancerClient` 拦截请求，利用 Spring Cloud LoadBalancer 从 Nacos 发现的服务列表中选取实例。
5. **自动扫描**：`@EnableFeignClients(basePackages = "itcast.cloud.mall.api")` 指定扫描路径，Spring 自动注册所有标注了 `@FeignClient` 的接口 Bean。

**架构对比**：

| 方案 | RestTemplate | OpenFeign |
|------|-------------|-----------|
| 调用方式 | 命令式，手动构造 URL | 声明式，接口方法调用 |
| 类型安全 | 泛型擦除，需手动转换 | 编译期类型检查 |
| 契约管理 | 无强制约束 | 接口即契约，共享 API 模块 |
| 负载均衡 | 需手动注入 `@LoadBalanced` | 内置集成 |
| 熔断降级 | 需手动集成 Sentinel | 一键开启 sentinel.enabled |
| 可读性 | 模板代码冗余 | 清晰直观 |

### 3. 思维链

```
mall-api 模块定义 Feign 接口（契约层）
        │
        ▼
@FeignClient(name = "mall-product-service", contextId = "product-feign")
        │
        ▼
Spring 容器启动 → FeignClientFactoryBean 扫描 → 创建 JDK 动态代理
        │
        ▼
FeignBlockingLoadBalancerClient 拦截请求 → 从 Nacos 获取服务实例列表
        │
        ▼
SpringCloudLoadBalancer 选择实例 → HTTP 调用 → Decoder 反序列化响应
```

### 4. 详细设计与步骤分解

1. **创建 mall-api 公共模块**：将 Feign 接口集中管理，被调用方和调用方共同依赖。
2. **定义 ProductFeignClient 接口**：使用 `@FeignClient` 声明远程服务。
3. **配置自动扫描**：在调用方启动类添加 `@EnableFeignClients`。
4. **通用 Result 包装类**：统一响应格式，支持泛型反序列化。
5. **DTO 定义**：确保调用方和被调用方的 DTO 字段一致。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

**Step 1: mall-api 模块 pom.xml**

```xml
<!-- mall-api/pom.xml -->
<artifactId>mall-api</artifactId>
<dependencies>
    <!-- 【关键步骤1】引入 OpenFeign 核心依赖 -->
    <dependency>
        <groupId>org.springframework.cloud</groupId>
        <artifactId>spring-cloud-starter-openfeign</artifactId>
    </dependency>
    <!-- 【关键步骤2】通用响应类依赖，避免各自定义 -->
    <dependency>
        <groupId>itcast.cloud</groupId>
        <artifactId>mall-common</artifactId>
    </dependency>
</dependencies>
```

**Step 2: ProductFeignClient 接口**

```java
package itcast.cloud.mall.api.product;

import itcast.cloud.mall.common.result.Result;
import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * 商品服务 Feign 客户端
 * 【关键步骤3】name 指向 Nacos 注册的服务名，contextId 区分同一服务的多个 FeignClient
 */
@FeignClient(
    name = "mall-product-service",
    contextId = "product-feign",
    path = "/product"
)
public interface ProductFeignClient {

    /**
     * 根据 SPU ID 查询商品详情
     * 【关键步骤4】@PathVariable 必须用 value 属性显式指定参数名，
     * 否则 Java 编译时可能丢失参数名，导致 Feign 无法正确构造 URL
     */
    @GetMapping("/product/detail/{spuId}")
    Result<ProductDetailDTO> getBySpuId(@PathVariable("spuId") Long spuId);
}
```

**Step 3: ProductDetailDTO**

```java
package itcast.cloud.mall.api.product.dto;

import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Data
public class ProductDetailDTO {
    private Long spuId;
    private String spuName;
    private Long brandId;
    private Long categoryId;
    private BigDecimal price;
    private Integer stock;
    private String description;
    private List<String> imageUrls;
    private List<SkuDTO> skuList;
}
```

**Step 4: 通用 Result 包装类**

```java
package itcast.cloud.mall.common.result;

import lombok.Data;

@Data
public class Result<T> {
    private Integer code;
    private String message;
    private T data;

    public static <T> Result<T> success(T data) {
        Result<T> result = new Result<>();
        result.setCode(200);
        result.setMessage("success");
        result.setData(data);
        return result;
    }

    public static <T> Result<T> error(Integer code, String message) {
        Result<T> result = new Result<>();
        result.setCode(code);
        result.setMessage(message);
        return result;
    }
}
```

**Step 5: 调用方配置（mall-order-service）**

```java
package itcast.cloud.mall.order;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
// 【关键步骤5】指定扫描路径，确保 mall-api 模块中的 Feign 接口被注册
@EnableFeignClients(basePackages = "itcast.cloud.mall.api")
public class MallOrderApplication {
    public static void main(String[] args) {
        SpringApplication.run(MallOrderApplication.class, args);
    }
}
```

```yaml
# 【关键步骤6】OpenFeign 基础配置
spring:
  cloud:
    openfeign:
      client:
        config:
          default:
            connect-timeout: 3000
            read-timeout: 5000
      # 【关键步骤7】开启压缩，减少带宽消耗
      compression:
        request:
          enabled: true
          mime-types: application/json
          min-request-size: 2048
        response:
          enabled: true
```

**Step 6: 订单服务中使用 FeignClient**

```java
package itcast.cloud.mall.order.service.impl;

import itcast.cloud.mall.api.product.ProductFeignClient;
import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.common.result.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private final ProductFeignClient productFeignClient;

    @Override
    public void createOrder(Long spuId, Integer quantity) {
        // 【关键步骤8】像调用本地方法一样调用远程服务
        Result<ProductDetailDTO> result = productFeignClient.getBySpuId(spuId);
        if (result.getCode() == 200) {
            ProductDetailDTO product = result.getData();
            // 校验库存、计算价格...
        }
    }
}
```

</details>

### 6. 测试验收标准

| 验收项 | 预期结果 |
|--------|---------|
| 启动 mall-order-service 时 FeignClient Bean 注册成功 | 日志输出 `Creating Feign client for ProductFeignClient` |
| 调用 `getBySpuId(1L)` 返回正确的商品详情 | Result.code=200, 包含 ProductDetailDTO 完整数据 |
| mall-product-service 未启动时调用 | 抛出 `RetryableException`，连接超时 |
| `@PathVariable` 不带 value 属性 | 编译通过但运行时参数名丢失，URL 构造为 `/product/product/detail/` |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.api.product;

import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.common.result.Result;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.contract.wiremock.AutoConfigureWireMock;
import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 【关键步骤9】使用 WireMock 模拟被调用方，隔离外部依赖进行单元测试
 */
@SpringBootTest(
    properties = "mall-product-service.ribbon.listOfServers=localhost:${wiremock.server.port}"
)
@AutoConfigureWireMock(port = 0)
class ProductFeignClientTest {

    @Autowired
    private ProductFeignClient productFeignClient;

    @Test
    void testGetBySpuId_ShouldReturnProductDetail() {
        // Arrange: 模拟商品服务响应
        stubFor(get(urlEqualTo("/product/product/detail/1"))
            .willReturn(aResponse()
                .withHeader("Content-Type", "application/json")
                .withBody("{\"code\":200,\"message\":\"success\"," +
                    "\"data\":{\"spuId\":1,\"spuName\":\"iPhone 15\",\"price\":5999.00,\"stock\":100}}")));

        // Act
        Result<ProductDetailDTO> result = productFeignClient.getBySpuId(1L);

        // Assert
        assertNotNull(result);
        assertEquals(200, result.getCode());
        assertNotNull(result.getData());
        assertEquals(1L, result.getData().getSpuId());
        assertEquals("iPhone 15", result.getData().getSpuName());
    }

    @Test
    void testGetBySpuId_WhenProductServiceReturns404() {
        // Arrange
        stubFor(get(urlEqualTo("/product/product/detail/999"))
            .willReturn(aResponse()
                .withStatus(404)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"code\":404,\"message\":\"商品不存在\"}")));

        // Act
        Result<ProductDetailDTO> result = productFeignClient.getBySpuId(999L);

        // Assert
        assertEquals(404, result.getCode());
    }

    @Test
    void testGetBySpuId_WhenProductServiceTimeout() {
        // Arrange: 模拟超时
        stubFor(get(urlEqualTo("/product/product/detail/1"))
            .willReturn(aResponse()
                .withFixedDelay(6000)  // 超过 read-timeout=5000
                .withBody("{}")));

        // Act & Assert
        assertThrows(Exception.class, () -> productFeignClient.getBySpuId(1L));
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.order;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 回归测试：验证 FeignClient Bean 注入和基础功能
 */
@SpringBootTest
class MallOrderFeignRegressionTest {

    @Autowired
    private ApplicationContext context;

    /**
     * 【关键步骤10】回归验证 ProductFeignClient 是否成功注册为 Spring Bean
     */
    @Test
    void testProductFeignClientBeanExists() {
        assertTrue(context.containsBean("itcast.cloud.mall.api.product.ProductFeignClient"),
            "ProductFeignClient 应被自动注册为 Spring Bean");
    }

    /**
     * 回归验证所有 mall-api 下的 FeignClient 均被正确扫描
     */
    @Test
    void testAllFeignClientsLoaded() {
        String[] beanNames = context.getBeanNamesForAnnotation(
            org.springframework.cloud.openfeign.FeignClient.class);
        assertTrue(beanNames.length > 0,
            "至少应扫描到一个 @FeignClient 注解的 Bean");
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# 冒烟测试：通过 API Gateway 调用订单服务，验证 Feign 全链路连通性

echo "========== OpenFeign 契约设计冒烟测试 =========="

# 前置检查：确保 Nacos 和两个微服务均已启动
echo "[1] 检查 Nacos 注册中心..."
curl -s http://localhost:8848/nacos/v1/console/health/readiness | grep -q "success"
if [ $? -eq 0 ]; then echo "Nacos OK"; else echo "Nacos FAIL"; exit 1; fi

echo "[2] 检查服务注册..."
curl -s "http://localhost:8848/nacos/v1/ns/instance/list?serviceName=mall-product-service" | grep -q "healthy"
if [ $? -eq 0 ]; then echo "mall-product-service registered OK"; else echo "mall-product-service NOT registered"; exit 1; fi

echo "[3] 通过 Feign 调用商品详情接口..."
# 直接调用订单服务暴露的/test 端点（内部调用 Feign）
RESPONSE=$(curl -s -w "\n%{http_code}" http://localhost:9000/order/test/feign/product/1)
HTTP_CODE=$(echo "$RESPONSE" | tail -1)
BODY=$(echo "$RESPONSE" | sed '$d')

if [ "$HTTP_CODE" -eq 200 ]; then
    echo "SUCCESS: HTTP $HTTP_CODE"
    echo "Response: $BODY"
else
    echo "FAILED: HTTP $HTTP_CODE"
    echo "Response: $BODY"
    exit 1
fi

echo "========== 冒烟测试通过 =========="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.order;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.client.loadbalancer.LoadBalancerClient;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 验证 OpenFeign 与 Nacos + LoadBalancer 的集成
 */
@SpringBootTest
class OpenFeignLoadBalancerTest {

    @Autowired
    private LoadBalancerClient loadBalancerClient;

    /**
     * 【关键步骤11】验证 Nacos 服务发现是否正常工作
     */
    @Test
    void testNacosServiceDiscovery() {
        // 通过 LoadBalancerClient 选择一个实例
        org.springframework.cloud.client.ServiceInstance instance =
            loadBalancerClient.choose("mall-product-service");
        assertNotNull(instance, "应从 Nacos 获取到 mall-product-service 的实例");
        assertNotNull(instance.getHost(), "实例 IP 不应为空");
        assertTrue(instance.getPort() > 0, "实例端口应大于 0");
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**: OpenFeign 基于 JDK 动态代理，每次调用经过多层拦截器链（`FeignBlockingLoadBalancerClient` → `LoadBalancerCommand` → HTTP Client），相比直接 HTTP 调用有约 1-3ms 的代理开销。在高并发场景下，建议配合连接池（如 Apache HttpClient 5 连接池）减少连接建立开销。
>
> **生产环境优化建议**:
> 1. 模块设计时严格分离 `mall-api`（Feign 接口 + DTO）、`mall-common`（公共工具 + Result），避免循环依赖。
> 2. `@PathVariable` 务必显式指定 value 属性；可通过编译参数 `-parameters` 保留参数名，但不推荐依赖此方式。
> 3. 长耗时接口适当调大 `read-timeout`，同时在接口层做异步化处理避免线程阻塞。
>
> **举一反三**:
> - 如果项目存在多个 `@FeignClient` 指向同一服务，必须通过 `contextId` 区分（见练习5）。
> - 如果你的微服务使用 Spring 6.x / Spring Boot 3.x，注意 `@FeignClient` 下的 `path` 属性可以提取公共前缀，减少方法上的路径重复。
> - 在 Kubernetes 环境下，可将 `name` 配置为 K8s Service 名称，利用 K8s DNS 解析替代 Nacos（但需要切换 LoadBalancer 实现为 `KubernetesServiceLoadBalancer`）。

---

## 练习2: Feign 拦截器——请求头透传与安全白名单

### 1. 场景需求与问题驱动

在微服务调用链路中，用户请求经过 Gateway 后携带 `Authorization`（JWT Token）和 `X-User-Id` 等请求头。订单服务调用商品服务时，这些关键请求头需要自动透传，否则商品服务无法完成身份认证和权限校验。

**同时存在安全风险**：并非所有请求头都应当透传。例如 `Host`、`Content-Length`、`X-Forwarded-For` 等头部如果盲目透传会造成安全隐患或协议冲突。

**解决方案**：通过 Feign 的 `RequestInterceptor` 机制，在发起远程调用前从当前请求上下文中提取指定的请求头并注入到 Feign 请求中，同时通过白名单机制控制透传范围。

### 2. 抽象概念提取

#### 【原理剖析】Feign 拦截器链

Feign 的请求处理分为多个阶段，`RequestInterceptor` 在请求模板构建完成后、实际发送前执行：

```
RequestTemplate 构建 → RequestInterceptor 链（顺序执行）→ Encoder 编码 → 发送 HTTP 请求
```

核心要点：
1. **`@Component` 自动注册**：实现 `RequestInterceptor` 接口并标注 `@Component`，全局生效。
2. **`@FeignClient(configuration = ...)` 局部配置**：可针对特定 FeignClient 指定专用拦截器，避免全局污染。
3. **线程安全**：`RequestInterceptor` 在多线程环境下并发调用，必须保证无状态或使用 `RequestContextHolder` 等线程绑定的上下文。
4. **白名单模式**：通过配置 `header.alloweds` 列表，仅透传明确声明的请求头，符合安全最小权限原则。

### 3. 思维链

```
用户请求 → Gateway 验证 JWT 签发 X-User-Id
                │
                ▼
      订单服务 RequestContextHolder 存储请求上下文
                │
                ▼
      OrderService → ProductFeignClient.getBySpuId(spuId)
                │
                ▼
      FeignHeaderInterceptor.apply(RequestTemplate)
                │
        ┌───────┴───────┐
        ▼               ▼
   从 RequestContext  读取 header.alloweds
   获取当前请求头     白名单配置
        │               │
        └───────┬───────┘
                ▼
      仅透传白名单内的请求头到 Feign 请求
                │
                ▼
      商品服务接收请求 → 解析 Authorization → 认证 → 返回数据
```

### 4. 详细设计与步骤分解

1. 定义 `header.alloweds` 白名单配置属性。
2. 实现 `RequestInterceptor`，从 `RequestContextHolder` 获取当前请求头。
3. 按白名单过滤后注入到 `RequestTemplate`。
4. 在 Gateway 中确保关键请求头已正确下发。
5. 提供配置开关，支持按需启用/禁用拦截器。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

**Step 1: 白名单配置属性**

```java
package itcast.cloud.mall.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import java.util.List;

/**
 * Feign 请求头透传白名单配置
 * 【关键步骤1】通过外部化配置管理，避免硬编码
 */
@Data
@Component
@ConfigurationProperties(prefix = "feign.header")
public class FeignHeaderProperties {
    /**
     * 允许透传的请求头白名单
     * 默认仅透传认证和追踪相关头部
     */
    private List<String> alloweds = List.of(
        "Authorization",
        "X-User-Id",
        "X-Trace-Id",
        "X-Request-Id"
    );
}
```

```yaml
# application.yml
feign:
  header:
    alloweds:
      - Authorization
      - X-User-Id
      - X-Trace-Id
      - X-Request-Id
      - X-Tenant-Id   # 多租户场景需透传租户 ID
```

**Step 2: Feign 拦截器实现**

```java
package itcast.cloud.mall.api.interceptor;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import itcast.cloud.mall.api.config.FeignHeaderProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpServletRequest;
import java.util.Enumeration;

/**
 * Feign 请求头透传拦截器
 * 【关键步骤2】从当前 HTTP 请求中提取白名单内的头部并注入到 Feign 请求
 *
 * 设计要点：
 * 1. 线程安全：RequestContextHolder 基于 ThreadLocal，天然线程隔离
 * 2. 防御式编程：RequestContextHolder 为空时（非 HTTP 上下文，如定时任务）静默跳过
 * 3. 白名单机制：仅透传明确声明的头部，防止安全隐患
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FeignHeaderInterceptor implements RequestInterceptor {

    private final FeignHeaderProperties feignHeaderProperties;

    @Override
    public void apply(RequestTemplate template) {
        // 【关键步骤3】获取当前请求上下文
        ServletRequestAttributes attributes =
            (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            log.debug("非 HTTP 请求上下文，跳过 Feign 请求头透传");
            return;
        }

        HttpServletRequest request = attributes.getRequest();
        Enumeration<String> headerNames = request.getHeaderNames();

        // 【关键步骤4】按白名单过滤并透传请求头
        while (headerNames.hasMoreElements()) {
            String headerName = headerNames.nextElement();
            if (feignHeaderProperties.getAlloweds().contains(headerName)) {
                String headerValue = request.getHeader(headerName);
                // 注意：Feign 的 header 方法会追加而非覆盖，使用 removeHeader 后再添加确保唯一
                template.header(headerName, headerValue);
                log.debug("Feign 透传请求头: {} = {}", headerName,
                    headerName.contains("Authorization") ? "***" : headerValue);
            }
        }
    }
}
```

**Step 3: 非 HTTP 上下文场景处理（可选）**

```java
package itcast.cloud.mall.api.context;

import lombok.Data;

/**
 * 【关键步骤5】自定义上下文持有者，支持非 HTTP 场景（如 MQ 消息触发的调用）
 */
public class UserContextHolder {
    private static final ThreadLocal<UserContext> CONTEXT = new ThreadLocal<>();

    public static void set(UserContext context) {
        CONTEXT.set(context);
    }

    public static UserContext get() {
        return CONTEXT.get();
    }

    public static void clear() {
        CONTEXT.remove();
    }

    @Data
    public static class UserContext {
        private String userId;
        private String authorization;
        private String traceId;
    }
}
```

**Step 4: 针对特定 FeignClient 的专用拦截器配置**

```java
package itcast.cloud.mall.api.config;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;

/**
 * 【关键步骤6】局部配置类——仅对指定 FeignClient 生效
 * 注意：此类不要加 @Configuration 注解，否则会被全局扫描
 */
public class ProductFeignConfig {

    @Bean
    public RequestInterceptor productSpecificInterceptor() {
        return template -> {
            // 商品服务专用：额外透传 X-Product-Source 头部
            template.header("X-Product-Source", "mall-order-service");
        };
    }
}
```

```java
// 在 FeignClient 上使用局部配置
@FeignClient(
    name = "mall-product-service",
    contextId = "product-feign",
    configuration = ProductFeignConfig.class  // 【关键步骤7】局部配置隔离
)
public interface ProductFeignClient { ... }
```

**Step 5: Gateway 中确保请求头下发**

```yaml
# Gateway 配置
spring:
  cloud:
    gateway:
      routes:
        - id: mall-order-route
          uri: lb://mall-order-service
          predicates:
            - Path=/order/**
          filters:
            # 【关键步骤8】Gateway 层面将 Token 解析后添加 X-User-Id
            - name: RequestHeader
              args:
                header: X-User-Id
                value: "#{@authService.parseUserId(exchange)}"
```

</details>

### 6. 测试验收标准

| 验收项 | 预期结果 |
|--------|---------|
| 用户请求携带 `Authorization` 和 `X-User-Id` | 订单服务调用商品服务时，Feign 请求自动包含这两个头部 |
| 用户请求携带 `Host` 头部（非白名单） | Feign 请求中不包含 `Host` 头部 |
| 非 HTTP 上下文调用（如定时任务触发） | 拦截器静默跳过，日志输出 DEBUG 级别提示 |
| `Authorization` 值为空或 null | 透传空值，不抛出 NPE |
| 多个 FeignClient 并发调用 | 各线程的请求头互不干扰 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.api.interceptor;

import feign.RequestTemplate;
import itcast.cloud.mall.api.config.FeignHeaderProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * FeignHeaderInterceptor 单元测试
 */
class FeignHeaderInterceptorTest {

    private FeignHeaderInterceptor interceptor;
    private FeignHeaderProperties properties;

    @BeforeEach
    void setUp() {
        properties = new FeignHeaderProperties();
        properties.setAlloweds(List.of("Authorization", "X-User-Id", "X-Trace-Id"));
        interceptor = new FeignHeaderInterceptor(properties);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    /**
     * 【关键步骤9】测试白名单内的请求头被正确透传
     */
    @Test
    void testApply_ShouldForwardAllowlistedHeaders() {
        // Arrange: 模拟 HTTP 请求
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer eyJhbGciOiJIUzI1NiJ9...");
        request.addHeader("X-User-Id", "10086");
        request.addHeader("Host", "mall.example.com");    // 非白名单
        request.addHeader("Content-Type", "application/json"); // 非白名单
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        RequestTemplate template = new RequestTemplate();

        // Act
        interceptor.apply(template);

        // Assert
        assertTrue(template.headers().containsKey("Authorization"),
            "白名单内的 Authorization 应被透传");
        assertEquals("Bearer eyJhbGciOiJIUzI1NiJ9...",
            template.headers().get("Authorization").iterator().next());
        assertTrue(template.headers().containsKey("X-User-Id"),
            "白名单内的 X-User-Id 应被透传");
        assertFalse(template.headers().containsKey("Host"),
            "非白名单的 Host 不应被透传");
        assertFalse(template.headers().containsKey("Content-Type"),
            "非白名单的 Content-Type 不应被透传");
    }

    /**
     * 【关键步骤10】测试非 HTTP 上下文时拦截器静默跳过
     */
    @Test
    void testApply_WhenNoHttpContext_ShouldSkipGracefully() {
        // Arrange: 清空 RequestContextHolder
        RequestContextHolder.resetRequestAttributes();

        RequestTemplate template = new RequestTemplate();

        // Act & Assert: 不应该抛出异常
        assertDoesNotThrow(() -> interceptor.apply(template));
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.order;

import itcast.cloud.mall.api.interceptor.FeignHeaderInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 回归测试：验证 FeignHeaderInterceptor 在 Spring 容器中正确注入
 */
@SpringBootTest
class FeignHeaderInterceptorRegressionTest {

    @Autowired
    private FeignHeaderInterceptor feignHeaderInterceptor;

    @Test
    void testFeignHeaderInterceptorBeanExists() {
        assertNotNull(feignHeaderInterceptor,
            "FeignHeaderInterceptor 应被自动注册为 Spring Bean");
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
echo "========== Feign 请求头透传冒烟测试 =========="

# 携带认证头部调用订单服务
echo "[1] 带认证头部调用订单接口..."
RESPONSE=$(curl -s -w "\n%{http_code}" \
    -H "Authorization: Bearer test-token-12345" \
    -H "X-User-Id: 10086" \
    -H "Host: should.not.pass" \
    http://localhost:9000/order/test/feign/headers)

HTTP_CODE=$(echo "$RESPONSE" | tail -1)
BODY=$(echo "$RESPONSE" | sed '$d')

echo "HTTP Status: $HTTP_CODE"
echo "Response: $BODY"

# 验证商品服务端日志中收到了透传的请求头
# 在商品服务中加入了调试端点 /product/test/echo-headers
echo "[2] 验证商品服务接收到的请求头..."
HEADERS_RESPONSE=$(curl -s http://localhost:8000/product/product/test/echo-headers)
echo "$HEADERS_RESPONSE" | grep -q "Authorization" && echo "Authorization 透传成功" || echo "Authorization 透传失败"
echo "$HEADERS_RESPONSE" | grep -q "X-User-Id" && echo "X-User-Id 透传成功" || echo "X-User-Id 透传失败"
echo "$HEADERS_RESPONSE" | grep -q "Host" && echo "Host 不应透传（问题！）" || echo "Host 未透传（符合预期）"

echo "========== 冒烟测试完成 =========="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.order;

import itcast.cloud.mall.api.config.FeignHeaderProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 验证 FeignHeaderProperties 配置绑定
 */
@SpringBootTest
class FeignHeaderPropertiesTest {

    @Autowired
    private FeignHeaderProperties feignHeaderProperties;

    @Test
    void testAllowedsConfiguration() {
        assertNotNull(feignHeaderProperties.getAlloweds());
        assertTrue(feignHeaderProperties.getAlloweds().contains("Authorization"),
            "默认白名单应包含 Authorization");
        assertTrue(feignHeaderProperties.getAlloweds().contains("X-User-Id"),
            "默认白名单应包含 X-User-Id");
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**: `RequestInterceptor` 在每次 Feign 调用时执行，开销极小（纳秒级）。真正需要关注的是 `RequestContextHolder` 的 ThreadLocal 是否及时清理——在非 Web 线程（如 `@Async` 异步线程）中，需要手动设置和清理上下文。
>
> **生产环境优化建议**:
> 1. 白名单中仅添加最少必需的请求头，避免泄露敏感信息或造成请求膨胀。
> 2. 对于高安全场景，建议在 Gateway 层重新签发内部 JWT 而非直接透传外部 Token。
> 3. `RequestContextHolder` 在异步线程中不可用，需自定义 `InheritableThreadLocal` 或 MQ 消息体携带上下文。
>
> **举一反三**:
> - 除了请求头透传，`RequestInterceptor` 还适用于：统一添加签名、追加 `X-Request-Id` 实现全链路追踪、动态路由（灰度发布）。
> - 在 Sleuth/Zipkin 场景下，`TraceId` 和 `SpanId` 的透传由 Sleuth 自动完成，无需手动添加到白名单。
> - 如果使用 gRPC 替代 REST，则需使用 gRPC 的 `ClientInterceptor` 配合 Metadata 透传上下文字段。

---

## 练习3: Feign 超时与重试机制——生产级容错配置

### 1. 场景需求与问题驱动

电商大促期间，商品服务可能因流量洪峰导致部分接口响应变慢。如果 Feign 客户端使用默认超时配置（连接超时 10s，读取超时 60s），线程会长时间阻塞，导致订单服务的线程池被耗尽，引发雪崩效应。

**需求**：
1. 合理配置连接超时和读取超时，快速失败而非长时间等待。
2. 对于**幂等的 GET 请求**，在超时后自动重试。
3. 对于**非幂等的 POST 请求**，禁止自动重试，避免重复创建订单。
4. 可根据不同的被调用服务设置差异化超时策略。

### 2. 抽象概念提取

#### 【原理剖析】Feign 超时与重试的四层机制

```
调用方代码
    │
    ▼
Feign 代理层（MethodHandler.invoke）
    │
    ▼
Feign 重试层（Retryer）─── 决定是否重试
    │
    ▼
Feign 客户端层（Client.execute）─── connectTimeout + readTimeout
    │
    ▼
底层 HTTP 客户端（Apache HttpClient 5 / OkHttp / Java HttpURLConnection）
```

关键参数：

| 参数 | 默认值 | 说明 |
|------|--------|------|
| `connectTimeout` | 10s | 建立 TCP 连接的超时时间 |
| `readTimeout` | 60s | 从连接读取数据的超时时间 |
| `Retryer` | `Retryer.NEVER_RETRY` | 默认不重试 |
| `maxPeriod` | 自定义 | 重试最大间隔 |
| `period` | 100ms | 初始重试间隔 |

### 3. 思维链

```
Feign 调用 → Client.execute(Request, Options)
                    │
                    ├─ TCP 连接超时？→ 是 → RetryableException
                    │                      │
                    │                      ▼
                    │                Retryer.continueOrPropagate()
                    │                      │
                    │               ┌──────┴──────┐
                    │               ▼              ▼
                    │          需要重试？      不重试？
                    │          等待 period      抛出异常
                    │          重新调用         │
                    │               │           │
                    └─ 读取超时？──→ 同上        │
                                                ▼
                                        Sentinel 熔断降级（练习4）
```

### 4. 详细设计与步骤分解

1. 配置全局默认超时参数。
2. 针对关键服务的特殊接口配置差异化超时。
3. 实现自定义 `Retryer`，仅对 GET 请求重试。
4. 配置重试次数、间隔和退避策略。
5. 验证 POST 请求不重试的行为。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

**Step 1: 全局超时配置**

```yaml
# 【关键步骤1】全局默认超时配置
spring:
  cloud:
    openfeign:
      client:
        config:
          default:
            connect-timeout: 2000   # 连接超时 2s，快速失败
            read-timeout: 5000      # 读取超时 5s，避免长时间阻塞
            logger-level: BASIC
```

**Step 2: 服务级差异化超时配置**

```yaml
spring:
  cloud:
    openfeign:
      client:
        config:
          # 【关键步骤2】默认配置
          default:
            connect-timeout: 2000
            read-timeout: 5000
          # 【关键步骤3】商品服务配置——允许更长读取时间（图片等大响应体）
          mall-product-service:
            connect-timeout: 3000
            read-timeout: 8000
          # 【关键步骤4】支付服务配置——严格超时，避免重复扣款
          mall-payment-service:
            connect-timeout: 3000
            read-timeout: 3000
```

**Step 3: Retryer 配置类——仅 GET 请求重试**

```java
package itcast.cloud.mall.api.config;

import feign.Request;
import feign.RetryableException;
import feign.Retryer;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.TimeUnit;

/**
 * 【关键步骤5】自定义 Feign 重试器
 * 规则：
 * 1. 仅对 GET 请求重试（幂等安全）
 * 2. 最多重试 2 次，总共 3 次调用
 * 3. 退避策略：100ms → 500ms → 1s
 * 4. POST/PUT/DELETE 请求不重试
 */
@Slf4j
public class SafeMethodRetryer implements Retryer {

    private final int maxAttempts;
    private final long period;
    private final long maxPeriod;
    private int attempt = 1;

    public SafeMethodRetryer() {
        this(3, 100, 1000);  // 默认：最多3次尝试，初始间隔100ms，最大间隔1s
    }

    public SafeMethodRetryer(int maxAttempts, long period, long maxPeriod) {
        this.maxAttempts = maxAttempts;
        this.period = period;
        this.maxPeriod = maxPeriod;
    }

    /**
     * 【关键步骤6】核心重试判断逻辑
     */
    @Override
    public void continueOrPropagate(RetryableException e) {
        // 获取当前请求的 HTTP 方法
        Request.HttpMethod httpMethod = e.request().httpMethod();

        // POST/PUT/PATCH/DELETE 等非幂等方法直接抛出异常，不重试
        if (httpMethod != Request.HttpMethod.GET
            && httpMethod != Request.HttpMethod.HEAD
            && httpMethod != Request.HttpMethod.OPTIONS) {
            log.warn("非幂等方法 {} 不进行重试，请求路径: {}",
                httpMethod, e.request().url());
            throw e;
        }

        if (attempt++ >= maxAttempts) {
            log.error("GET 请求重试已达最大次数 {}，请求路径: {}",
                maxAttempts, e.request().url());
            throw e;
        }

        // 【关键步骤7】指数退避计算
        long sleepTimeMs = (long) (period * Math.pow(2, attempt - 1));
        sleepTimeMs = Math.min(sleepTimeMs, maxPeriod);

        log.info("Feign 重试第 {} 次，等待 {}ms 后重试，请求路径: {}",
            attempt - 1, sleepTimeMs, e.request().url());

        try {
            Thread.sleep(sleepTimeMs);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw e;
        }
    }

    @Override
    public Retryer clone() {
        return new SafeMethodRetryer(maxAttempts, period, maxPeriod);
    }
}
```

**Step 4: 将 Retryer 注册为全局 Bean**

```java
package itcast.cloud.mall.api.config;

import feign.Retryer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FeignRetryConfig {

    /**
     * 【关键步骤8】注册全局自定义重试器
     * 注意：全局 Retryer 会覆盖 FeignClient 级别的配置
     */
    @Bean
    public Retryer feignRetryer() {
        // 最多3次尝试（含首次），初始间隔100ms，最大间隔1s
        return new SafeMethodRetryer(3, 100, 1000);
    }
}
```

**Step 5: 验证 POST 不重试**

```java
package itcast.cloud.mall.api.product;

import itcast.cloud.mall.api.config.FeignRetryConfig;
import itcast.cloud.mall.api.product.dto.OrderCreateDTO;
import itcast.cloud.mall.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 【关键步骤9】订单服务调用商品服务扣减库存——POST 方法不重试
 */
@FeignClient(
    name = "mall-product-service",
    contextId = "product-stock-feign",
    configuration = FeignRetryConfig.class
)
public interface ProductStockFeignClient {

    @PostMapping("/product/stock/deduct")
    Result<Void> deductStock(@RequestBody OrderCreateDTO orderCreateDTO);
}
```

</details>

### 6. 测试验收标准

| 验收项 | 预期结果 |
|--------|---------|
| GET 请求读取超时（>5s） | 触发重试，最多重试 2 次，日志输出重试信息 |
| POST 请求读取超时（>5s） | 直接抛出 `RetryableException`，不重试 |
| 连接超时（>2s，服务未启动） | GET 请求触发重试，POST 直接失败 |
| 首次调用成功 | 不触发重试，日志无重试信息 |
| 重试 3 次全部失败 | 抛出 `RetryableException`，日志输出"已达最大次数" |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.api.config;

import feign.Request;
import feign.RequestTemplate;
import feign.RetryableException;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SafeMethodRetryer 单元测试
 */
class SafeMethodRetryerTest {

    /**
     * 【关键步骤10】测试 GET 请求应该重试
     */
    @Test
    void testGetRequest_ShouldRetry() {
        SafeMethodRetryer retryer = new SafeMethodRetryer(3, 10, 100);
        Request request = buildRequest(Request.HttpMethod.GET, "/product/product/detail/1");

        RetryableException exception = new RetryableException(
            503, "Service Unavailable", Request.HttpMethod.GET, null, request);

        // 第一次重试不应抛异常
        assertDoesNotThrow(() -> retryer.continueOrPropagate(exception));
        // 第二次（最后机会）不应抛异常
        assertDoesNotThrow(() -> retryer.continueOrPropagate(exception));
        // 第三次——超过最大次数，应抛出异常
        assertThrows(RetryableException.class,
            () -> retryer.continueOrPropagate(exception));
    }

    /**
     * 【关键步骤11】测试 POST 请求不应重试
     */
    @Test
    void testPostRequest_ShouldNotRetry() {
        SafeMethodRetryer retryer = new SafeMethodRetryer();
        Request request = buildRequest(Request.HttpMethod.POST, "/product/stock/deduct");

        RetryableException exception = new RetryableException(
            500, "Internal Server Error", Request.HttpMethod.POST, null, request);

        assertThrows(RetryableException.class,
            () -> retryer.continueOrPropagate(exception));
    }

    /**
     * 【关键步骤12】测试 PUT 请求不应重试
     */
    @Test
    void testPutRequest_ShouldNotRetry() {
        SafeMethodRetryer retryer = new SafeMethodRetryer();
        Request request = buildRequest(Request.HttpMethod.PUT, "/product/product/update");

        RetryableException exception = new RetryableException(
            500, "Internal Server Error", Request.HttpMethod.PUT, null, request);

        assertThrows(RetryableException.class,
            () -> retryer.continueOrPropagate(exception));
    }

    /**
     * 【关键步骤13】测试 HEAD 请求应重试（幂等）
     */
    @Test
    void testHeadRequest_ShouldRetry() {
        SafeMethodRetryer retryer = new SafeMethodRetryer(3, 10, 100);
        Request request = buildRequest(Request.HttpMethod.HEAD, "/product/product/1");

        RetryableException exception = new RetryableException(
            503, "Service Unavailable", Request.HttpMethod.HEAD, null, request);

        assertDoesNotThrow(() -> retryer.continueOrPropagate(exception));
    }

    private Request buildRequest(Request.HttpMethod method, String url) {
        return Request.create(method, url, Collections.emptyMap(), null, null, null);
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.order;

import feign.Retryer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class FeignRetryerRegressionTest {

    @Autowired
    private Retryer retryer;

    @Test
    void testRetryerIsSafeMethodRetryer() {
        assertNotNull(retryer, "Retryer Bean 应被注入");
        assertInstanceOf(itcast.cloud.mall.api.config.SafeMethodRetryer.class, retryer,
            "应注入自定义的 SafeMethodRetryer");
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
echo "========== Feign 超时与重试冒烟测试 =========="

echo "[1] GET 请求超时重试测试（模拟商品服务慢响应）..."
START_TIME=$(date +%s%N)
RESPONSE=$(curl -s -w "\n%{http_code}" http://localhost:9000/order/test/feign/slow-product/1)
HTTP_CODE=$(echo "$RESPONSE" | tail -1)
END_TIME=$(date +%s%N)
ELAPSED_MS=$(( (END_TIME - START_TIME) / 1000000 ))
echo "HTTP Status: $HTTP_CODE"
echo "耗时: ${ELAPSED_MS}ms"
# 应看到重试日志：Feign 重试第 1 次...

echo ""
echo "[2] POST 请求不重试测试（模拟库存扣减超时）..."
RESPONSE=$(curl -s -w "\n%{http_code}" \
    -X POST \
    -H "Content-Type: application/json" \
    -d '{"spuId":1,"quantity":10}' \
    http://localhost:9000/order/test/feign/slow-deduct)
HTTP_CODE=$(echo "$RESPONSE" | tail -1)
echo "HTTP Status: $HTTP_CODE"
# 应看到日志：非幂等方法 POST 不进行重试

echo ""
echo "[3] 连接超时测试（服务未启动场景）..."
# 需要先停止 mall-product-service
# 预期：GET 请求重试后抛出异常；POST 请求直接失败
echo "请手动停止商品服务后执行此测试"

echo "========== 冒烟测试完成 =========="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.order;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.openfeign.FeignClientProperties;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class FeignTimeoutPropertiesTest {

    @Autowired
    private FeignClientProperties feignClientProperties;

    @Test
    void testDefaultTimeoutConfiguration() {
        FeignClientProperties.FeignClientConfiguration config =
            feignClientProperties.getConfig().get("default");
        assertNotNull(config, "默认配置应存在");
        assertEquals(2000, config.getConnectTimeout(), "默认连接超时应为 2000ms");
        assertEquals(5000, config.getReadTimeout(), "默认读取超时应为 5000ms");
    }

    @Test
    void testProductServiceTimeoutConfiguration() {
        FeignClientProperties.FeignClientConfiguration config =
            feignClientProperties.getConfig().get("mall-product-service");
        assertNotNull(config, "商品服务配置应存在");
        assertEquals(8000, config.getReadTimeout(), "商品服务读取超时应为 8000ms");
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**: 重试机制是把双刃剑。合理的重试可以提升可用性，但不合理的重试会放大故障。`connectTimeout` 建议设置在 1-3s，`readTimeout` 建议 3-10s（根据接口实际耗时）。重试间隔应当逐渐增大（指数退避），避免对被调用方造成持续冲击。
>
> **生产环境优化建议**:
> 1. 生产环境强烈建议使用 Apache HttpClient 5 替换默认的 HttpURLConnection，获得连接池管理和更丰富的超时控制。
> 2. 重试次数不要超过 3 次，且必须配合 Sentinel 限流熔断，防止重试流量放大（Retry Storm）问题。
> 3. 对于超高并发场景，建议关闭 Feign 层重试，统一由上层（如 MQ 异步重试 / 业务层补偿）处理。
>
> **举一反三**:
> - Spring Cloud Circuit Breaker 与 Retry 的组合：Retry 在 Circuit Breaker 之前执行；如果 Circuit Breaker 已 OPEN，Retry 应跳过（Sentinel 集成自动处理此逻辑）。
> - 如果你的架构中使用了 Service Mesh（如 Istio），可将重试策略下沉至 Sidecar 层，与业务代码解耦。
> - Jitter（随机抖动）策略可避免 Thundering Herd（惊群效应），在高并发重试场景下建议引入。

---

## 练习4: Feign + Sentinel 熔断降级——FallbackFactory 生产实战

### 1. 场景需求与问题驱动

订单服务在创建订单时需要调用商品服务查询商品详情、库存信息。当商品服务出现故障（如响应超时、返回 500 异常），需要：

1. **快速失败**，不要长时间阻塞调用线程。
2. **优雅降级**，返回缓存数据或默认值，而非直接抛出异常导致用户体验差。
3. **熔断保护**，当错误率达到阈值后，短时间内不再发起调用，给故障服务恢复时间。
4. **降级时记录异常**，便于运维排查问题。

Sentinel 作为 Alibaba 开源的流控降级组件，与 OpenFeign 深度集成，只需添加依赖和配置即可实现上述需求。

### 2. 抽象概念提取

#### 【原理剖析】Sentinel 集成 Feign 的工作机制

```
Feign 调用
    │
    ▼
SentinelFeignClient —— 替代默认的 Feign Client
    │
    ▼
SphU.entry("resourceName") —— 检查是否被限流/熔断
    │
    ├── 通过 → 实际 HTTP 调用 → 成功？→ 返回结果
    │                              │
    │                              └── 异常？→ Tracer.trace(exception)
    │                                         → 统计异常次数
    │                                         → 触发 FallbackFactory
    │
    └── 限流/熔断 → BlockException
                    → 直接触发 FallbackFactory
```

核心组件：

| 组件 | 作用 |
|------|------|
| `SentinelContractHolder` | 支持的契约类型枚举 |
| `SentinelFeignClient` | Sentinel 包装的 Feign Client |
| `SentinelInvocationHandler` | 动态代理处理器 |
| `FallbackFactory` | 降级工厂，可获取异常信息 |
| `sentinel.enabled: true` | 开关配置 |

**FallbackFactory vs Fallback**：
- `Fallback`：简单的降级处理，但无法获取异常信息。
- `FallbackFactory`：可以获取 `Throwable` 异常，支持根据异常类型（`FlowException`、`DegradeException`）做差异化处理。

### 3. 思维链

```
Feign 调用 ProductFeignClient.getBySpuId(1L)
                │
                ▼
    @SentinelResource 资源名: GET:http://mall-product-service/product/product/detail/{spuId}
                │
                ▼
    SphU.entry() 检查规则
                │
        ┌───────┴────────┐
        ▼                ▼
    通过（正常）      被阻断（限流/熔断）
        │                │
        ▼                ▼
    HTTP 调用      FlowException / DegradeException
        │                │
   ┌────┴────┐          ▼
   ▼         ▼    ProductFallbackFactory.create(cause)
  成功      异常          │
   │         │       ┌────┴────┐
   ▼         ▼       ▼         ▼
 返回结果   Tracer   FlowException  DegradeException
           .trace()  → 返回空列表  → 返回缓存数据
            │
            ▼
  ProductFallbackFactory.create(cause)
  → 记录异常日志
  → 返回降级结果
```

### 4. 详细设计与步骤分解

1. 引入 `sentinel-starter` 和 `sentinel-feign` 依赖。
2. 在配置文件中启用 `feign.sentinel.enabled: true`。
3. 实现 `FallbackFactory`，处理不同异常类型的降级逻辑。
4. 为每个 `@FeignClient` 指定 `fallbackFactory`。
5. 在 Sentinel 控制台配置限流和熔断规则。
6. 验证降级逻辑在生产环境的表现。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

**Step 1: 添加依赖**

```xml
<!-- mall-api/pom.xml -->
<!-- 【关键步骤1】Sentinel 与 OpenFeign 集成依赖 -->
<dependency>
    <groupId>com.alibaba.cloud</groupId>
    <artifactId>spring-cloud-starter-alibaba-sentinel</artifactId>
</dependency>
```

OpenFeign 的 Sentinel 集成从 Spring Cloud Alibaba 2021.0.1.0 开始自动包含在 starter 中，无需额外引入 `sentinel-feign` 适配包。

**Step 2: 启用 Sentinel Feign 集成**

```yaml
# 【关键步骤2】开启 Feign 的 Sentinel 支持
feign:
  sentinel:
    enabled: true

# 【关键步骤3】Sentinel 控制台配置
spring:
  cloud:
    sentinel:
      transport:
        dashboard: localhost:8080   # Sentinel 控制台地址
        port: 8719                  # 本地与 Dashboard 通信端口
      eager: true                   # 启动时立即初始化 Sentinel
```

**Step 3: ProductFallbackFactory 实现**

```java
package itcast.cloud.mall.api.product.fallback;

import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowException;
import feign.RetryableException;
import itcast.cloud.mall.api.product.ProductFeignClient;
import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.common.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.concurrent.TimeoutException;

/**
 * 商品服务 Feign 降级工厂
 *
 * 【关键步骤4】FallbackFactory 能获取异常，区分不同异常类型的降级策略
 *
 * 降级策略：
 * - FlowException（限流）  → 返回空数据，提示"系统繁忙"
 * - DegradeException（熔断） → 返回空数据，提示"服务暂不可用"
 * - RetryableException（超时）→ 返回缓存数据（如果有）
 * - 其他未知异常           → 返回空数据，记录错误日志
 */
@Slf4j
@Component
public class ProductFallbackFactory implements FallbackFactory<ProductFeignClient> {

    @Override
    public ProductFeignClient create(Throwable cause) {
        return new ProductFeignClient() {
            @Override
            public Result<ProductDetailDTO> getBySpuId(Long spuId) {
                // 【关键步骤5】根据异常类型进行差异化降级处理
                if (cause instanceof FlowException) {
                    // 限流降级——请求过多
                    log.warn("商品服务被限流，spuId={}", spuId, cause);
                    return Result.error(429, "系统繁忙，请稍后重试");

                } else if (cause instanceof DegradeException) {
                    // 熔断降级——服务不可用
                    log.error("商品服务已熔断，spuId={}", spuId, cause);
                    return Result.error(503, "商品服务暂不可用，请稍后重试");

                } else if (cause instanceof RetryableException) {
                    // 超时降级——尝试返回缓存
                    log.error("商品服务调用超时，spuId={}", spuId, cause);
                    ProductDetailDTO cached = getFromCache(spuId);
                    if (cached != null) {
                        log.info("命中缓存，返回缓存数据，spuId={}", spuId);
                        return Result.success(cached);
                    }
                    return Result.error(504, "商品服务响应超时，请稍后重试");

                } else {
                    // 未知异常——兜底
                    log.error("商品服务调用异常，spuId={}", spuId, cause);
                    return Result.error(500, "系统内部错误");
                }
            }
        };
    }

    /**
     * 【关键步骤6】从本地缓存获取降级数据（可选优化）
     */
    private ProductDetailDTO getFromCache(Long spuId) {
        // 实际项目中可对接 Caffeine / Redis 缓存
        return null;
    }
}
```

**Step 4: 为 FeignClient 指定 FallbackFactory**

```java
package itcast.cloud.mall.api.product;

import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.api.product.fallback.ProductFallbackFactory;
import itcast.cloud.mall.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * 【关键步骤7】通过 fallbackFactory 指定降级处理类
 */
@FeignClient(
    name = "mall-product-service",
    contextId = "product-feign",
    path = "/product",
    fallbackFactory = ProductFallbackFactory.class
)
public interface ProductFeignClient {

    @GetMapping("/product/detail/{spuId}")
    Result<ProductDetailDTO> getBySpuId(@PathVariable("spuId") Long spuId);
}
```

**Step 5: Sentinel 规则配置（可通过 Dashboard 或代码配置）**

```java
package itcast.cloud.mall.api.product.config;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import com.alibaba.csp.sentinel.slots.block.degrade.circuitbreaker.CircuitBreakerStrategy;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.Collections;

/**
 * 【关键步骤8】通过代码配置 Sentinel 规则（生产环境推荐在 Dashboard 中动态配置）
 */
@Component
public class SentinelRuleConfig implements CommandLineRunner {

    private static final String RESOURCE_NAME =
        "GET:http://mall-product-service/product/product/detail/{spuId}";

    @Override
    public void run(String... args) {
        initFlowRules();
        initDegradeRules();
    }

    /**
     * 限流规则：QPS 超过 50 时触发限流
     */
    private void initFlowRules() {
        FlowRule rule = new FlowRule();
        rule.setResource(RESOURCE_NAME);
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(50);  // 每秒最多 50 个请求
        FlowRuleManager.loadRules(Collections.singletonList(rule));
    }

    /**
     * 【关键步骤9】熔断降级规则：慢调用比例熔断
     * 当 1 秒内至少有 5 个请求且慢调用（>1s）比例 > 50% 时触发熔断
     * 熔断时长 10s，之后进入半开状态
     */
    private void initDegradeRules() {
        DegradeRule rule = new DegradeRule();
        rule.setResource(RESOURCE_NAME);
        rule.setGrade(CircuitBreakerStrategy.SLOW_REQUEST_RATIO.getType());
        rule.setCount(1000);      // 慢调用阈值：1s
        rule.setTimeWindow(10);   // 熔断时长：10s
        rule.setMinRequestAmount(5);  // 触发熔断的最小请求数
        rule.setSlowRatioThreshold(0.5);  // 慢调用比例阈值 50%
        DegradeRuleManager.loadRules(Collections.singletonList(rule));
    }
}
```

**Step 6: 完整的降级 DTO 和缓存方案（可选增强）**

```java
package itcast.cloud.mall.api.product.fallback;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import itcast.cloud.mall.api.product.dto.ProductDetailDTO;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * 【关键步骤10】多级降级缓存方案
 * 本地缓存（Caffeine）→ Redis 缓存 → 兜底默认值
 */
public class ProductDegradeCache {

    private static final Cache<Long, ProductDetailDTO> LOCAL_CACHE = Caffeine.newBuilder()
        .maximumSize(1000)
        .expireAfterWrite(Duration.ofMinutes(10))
        .build();

    public static void put(Long spuId, ProductDetailDTO product) {
        LOCAL_CACHE.put(spuId, product);
    }

    public static ProductDetailDTO get(Long spuId) {
        return LOCAL_CACHE.getIfPresent(spuId);
    }

    /**
     * 构建兜底默认值
     */
    public static ProductDetailDTO getDefault(Long spuId) {
        ProductDetailDTO dto = new ProductDetailDTO();
        dto.setSpuId(spuId);
        dto.setSpuName("商品信息加载中...");
        dto.setPrice(BigDecimal.ZERO);
        dto.setStock(0);
        return dto;
    }
}
```

</details>

### 6. 测试验收标准

| 验收项 | 预期结果 |
|--------|---------|
| 商品服务正常响应 | 返回完整的 `ProductDetailDTO` 数据 |
| 流量超过 QPS 50 阈值 | 触发 `FlowException`，降级返回 "系统繁忙，请稍后重试" |
| 慢调用比例超过 50% | 触发熔断，后续请求直接降级，10s 后进入半开状态 |
| 商品服务宕机 | `RetryableException` → 尝试缓存 → 返回降级结果 |
| Sentinel Dashboard 可见调用链路 | 控制台显示实时 QPS、RT、异常数等指标 |
| 服务恢复后半开状态 | 允许探测请求通过，成功则关闭熔断器 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.api.product.fallback;

import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowException;
import feign.RetryableException;
import feign.Request;
import feign.RequestTemplate;
import itcast.cloud.mall.api.product.ProductFeignClient;
import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.common.result.Result;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 【关键步骤11】ProductFallbackFactory 单元测试
 */
class ProductFallbackFactoryTest {

    private final ProductFallbackFactory fallbackFactory = new ProductFallbackFactory();

    /**
     * 测试限流异常降级
     */
    @Test
    void testFlowException_ShouldReturn429() {
        ProductFeignClient client = fallbackFactory.create(
            new FlowException("FlowException: 限流触发"));

        Result<ProductDetailDTO> result = client.getBySpuId(1L);

        assertNotNull(result);
        assertEquals(429, result.getCode());
        assertEquals("系统繁忙，请稍后重试", result.getMessage());
        assertNull(result.getData());
    }

    /**
     * 【关键步骤12】测试熔断异常降级
     */
    @Test
    void testDegradeException_ShouldReturn503() {
        ProductFeignClient client = fallbackFactory.create(
            new DegradeException("DegradeException: 熔断触发"));

        Result<ProductDetailDTO> result = client.getBySpuId(1L);

        assertNotNull(result);
        assertEquals(503, result.getCode());
        assertEquals("商品服务暂不可用，请稍后重试", result.getMessage());
        assertNull(result.getData());
    }

    /**
     * 【关键步骤13】测试超时异常降级（无缓存情况）
     */
    @Test
    void testRetryableException_WithoutCache_ShouldReturn504() {
        Request request = Request.create(
            Request.HttpMethod.GET, "/product/product/detail/1",
            Collections.emptyMap(), null, null, null);

        ProductFeignClient client = fallbackFactory.create(
            new RetryableException(504, "Read timed out",
                Request.HttpMethod.GET, null, request));

        Result<ProductDetailDTO> result = client.getBySpuId(1L);

        assertNotNull(result);
        assertEquals(504, result.getCode());
        assertEquals("商品服务响应超时，请稍后重试", result.getMessage());
    }

    /**
     * 【关键步骤14】测试未知异常降级
     */
    @Test
    void testUnknownException_ShouldReturn500() {
        ProductFeignClient client = fallbackFactory.create(
            new RuntimeException("Unexpected error"));

        Result<ProductDetailDTO> result = client.getBySpuId(1L);

        assertNotNull(result);
        assertEquals(500, result.getCode());
        assertEquals("系统内部错误", result.getMessage());
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.order;

import itcast.cloud.mall.api.product.ProductFeignClient;
import itcast.cloud.mall.api.product.fallback.ProductFallbackFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class FeignSentinelRegressionTest {

    @Autowired
    private ProductFeignClient productFeignClient;

    @Autowired
    private ProductFallbackFactory productFallbackFactory;

    @Test
    void testFeignClientIsSentinelProxy() {
        // Sentinel 集成后，FeignClient 应为 JDK 动态代理
        assertNotNull(productFeignClient);
        // 验证 proxy 类名来自 Sentinel
        String className = productFeignClient.getClass().getName();
        assertTrue(className.contains("Proxy") || className.contains("$"),
            "FeignClient 应为代理对象，实际类名: " + className);
    }

    @Test
    void testFallbackFactoryBeanExists() {
        assertNotNull(productFallbackFactory,
            "ProductFallbackFactory 应被注入为 Spring Bean");
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
echo "========== Feign + Sentinel 熔断降级冒烟测试 =========="

echo "[1] 正常调用测试..."
curl -s http://localhost:9000/order/test/feign/product/1 | python3 -m json.tool

echo ""
echo "[2] 高并发限流测试（模拟 100 并发请求）..."
for i in $(seq 1 100); do
    curl -s http://localhost:9000/order/test/feign/product/1 > /dev/null &
done
wait
# 观察日志：部分请求应触发"系统繁忙，请稍后重试"

echo ""
echo "[3] 熔断状态检查..."
# 手动触发慢调用（通过模拟接口）
for i in $(seq 1 10); do
    curl -s http://localhost:9000/order/test/feign/slow-product/1 > /dev/null &
done
wait
# 之后调用应触发熔断降级
echo "检查降级响应..."
curl -s http://localhost:9000/order/test/feign/product/1
# 预期：{"code":503,"message":"商品服务暂不可用，请稍后重试"}

echo ""
echo "[4] Sentinel Dashboard 验证..."
echo "访问 http://localhost:8080 查看实时监控数据"
echo "预期：看到 mall-product-service 的 QPS、RT、线程数等面板"

echo "========== 冒烟测试完成 =========="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.order;

import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class SentinelRuleLoadingTest {

    @Test
    void testFlowRulesLoaded() {
        assertFalse(FlowRuleManager.getRules().isEmpty(),
            "限流规则应被初始化");
    }

    @Test
    void testDegradeRulesLoaded() {
        assertFalse(DegradeRuleManager.getRules().isEmpty(),
            "熔断规则应被初始化");
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**: Sentinel 集成 Feign 后，每次调用都会经过 `SphU.entry()` 进行规则检查，开销约 0.01-0.05ms（基于内存滑动窗口），对性能影响极小。真正影响性能的是降级时是否涉及额外 I/O 操作（如查 Redis 缓存）。
>
> **生产环境优化建议**:
> 1. Sentinel 规则管理推荐使用 Dashboard 动态配置 + Nacos 持久化，避免重启丢失规则。
> 2. `FallbackFactory.create()` 返回的降级对象是**单例**，务必保证其线程安全。
> 3. 降级时建议记录详细异常信息（`cause.getClass().getName()` 和 `cause.getMessage()`）到 ELK，便于故障分析。
> 4. 对于核心链路（如支付），建议降级时也至少返回一个可识别的错误码，避免用户体验到"操作成功但实际未扣款"的不一致状态。
>
> **举一反三**:
> - 除了 Feign 集成，Sentinel 还支持 `@SentinelResource` 注解直接在 Controller/Service 层做限流降级。
> - 在网关层（Spring Cloud Gateway）也可以集成 Sentinel，实现入口流量整形。
> - 与 Resilience4j 对比：Sentinel 更适合 Alibaba 生态，Resilience4j 更适合标准 Spring Cloud 生态。Sentinel 的 Dashboard 可视化优于 Resilience4j 需依赖 Micrometer + Prometheus + Grafana 的链路。

---

## 练习5: 多 FeignClient 同服务——contextId 隔离与模块化设计

### 1. 场景需求与问题驱动

在电商项目中，订单服务对商品服务的调用场景非常丰富：
- 查询商品基础信息（`ProductFeignClient`）
- 查询品牌信息（`BrandFeignClient`）
- 查询 SKU 库存和价格（`SkuInfoFeignClient`）

这些接口都归属同一个微服务 `mall-product-service`，但业务职责不同，需要：
1. **独立配置**：品牌信息的超时时间可以更短（数据量小），SKU 查询需要更高的超时容忍度。
2. **独立降级**：品牌信息降级时返回空，SKU 降级时返回缓存的库存状态。
3. **独立日志级别**：SKU 查询调用频繁，日志级别设为 NONE 减少日志量。
4. **独立拦截器**：SKU 查询可能需要额外携带 `X-Inventory-Source` 头部。

如果多个 `@FeignClient` 的 `name` 相同且不指定 `contextId`，Spring 容器会因为 Bean 名称冲突而启动失败。

### 2. 抽象概念提取

#### 【原理剖析】contextId 的工作原理

```
@FeignClient(name = "mall-product-service", contextId = "product-feign")
                                                          │
                                                          ▼
                          Bean 名称: mall-product-service-feign-product-feign
                          （格式: {name}-feign-{contextId}）

@FeignClient(name = "mall-product-service", contextId = "brand-feign")
                                                          │
                                                          ▼
                          Bean 名称: mall-product-service-feign-brand-feign
```

当不指定 `contextId` 时，Bean 名称默认为 `{name}.FeignClient`（例如 `mall-product-service.FeignClient`）。两个同 name 的 FeignClient 会产生 Bean 名称冲突。

**contextId 不仅解决冲突，还是 FeignClient 配置隔离的 key**：

```yaml
spring.cloud.openfeign.client.config.{contextId}.connect-timeout=5000
```

Feign 的配置查找优先级：
1. `{contextId}` 专属配置（最高优先级）
2. `{name}`（服务名）专属配置
3. `default` 默认配置

### 3. 思维链

```
订单服务需要调用商品服务的 3 类接口
                │
    ┌───────────┼───────────┐
    ▼           ▼           ▼
ProductFeignClient  BrandFeignClient  SkuInfoFeignClient
contextId:          contextId:        contextId:
product-feign       brand-feign       skuInfo-feign
name: mall-product-service（三个相同）
                │
    ┌───────────┼───────────┐
    ▼           ▼           ▼
独立配置      独立降级      独立拦截器
超时: 8s      超时: 3s      超时: 5s
降级: 空数据  降级: 空      降级: 缓存库存
日志: BASIC    日志: FULL    日志: NONE
```

### 4. 详细设计与步骤分解

1. 在 mall-api 中按业务模块分包组织 FeignClient 接口。
2. 为每个 FeignClient 指定唯一的 `contextId`。
3. 在配置文件中为每个 contextId 设置差异化参数。
4. 为每个 FeignClient 实现独立的 FallbackFactory。
5. 验证 Bean 名称无冲突、配置隔离生效。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

**Step 1: mall-api 模块分包结构**

```
mall-api/src/main/java/itcast/cloud/mall/api/
├── product/
│   ├── ProductFeignClient.java
│   ├── dto/
│   │   └── ProductDetailDTO.java
│   └── fallback/
│       └── ProductFallbackFactory.java
├── brand/
│   ├── BrandFeignClient.java
│   ├── dto/
│   │   └── BrandDTO.java
│   └── fallback/
│       └── BrandFallbackFactory.java
└── sku/
    ├── SkuInfoFeignClient.java
    ├── dto/
    │   ├── SkuDTO.java
    │   └── SkuStockDTO.java
    └── fallback/
        └── SkuInfoFallbackFactory.java
```

**Step 2: ProductFeignClient（contextId = "product-feign"）**

```java
package itcast.cloud.mall.api.product;

import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.api.product.fallback.ProductFallbackFactory;
import itcast.cloud.mall.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * 【关键步骤1】商品基础信息 Feign 客户端
 * contextId = "product-feign" → Bean: mall-product-service-feign-product-feign
 */
@FeignClient(
    name = "mall-product-service",
    contextId = "product-feign",
    path = "/product",
    fallbackFactory = ProductFallbackFactory.class
)
public interface ProductFeignClient {

    @GetMapping("/product/detail/{spuId}")
    Result<ProductDetailDTO> getBySpuId(@PathVariable("spuId") Long spuId);

    @GetMapping("/product/list/category/{categoryId}")
    Result<java.util.List<ProductDetailDTO>> listByCategory(
        @PathVariable("categoryId") Long categoryId);
}
```

**Step 3: BrandFeignClient（contextId = "brand-feign"）**

```java
package itcast.cloud.mall.api.brand;

import itcast.cloud.mall.api.brand.dto.BrandDTO;
import itcast.cloud.mall.api.brand.fallback.BrandFallbackFactory;
import itcast.cloud.mall.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * 【关键步骤2】品牌信息 Feign 客户端
 * contextId = "brand-feign" → Bean: mall-product-service-feign-brand-feign
 */
@FeignClient(
    name = "mall-product-service",
    contextId = "brand-feign",
    path = "/product",
    fallbackFactory = BrandFallbackFactory.class
)
public interface BrandFeignClient {

    @GetMapping("/brand/detail/{brandId}")
    Result<BrandDTO> getByBrandId(@PathVariable("brandId") Long brandId);
}
```

**Step 4: SkuInfoFeignClient（contextId = "skuInfo-feign"）**

```java
package itcast.cloud.mall.api.sku;

import itcast.cloud.mall.api.sku.dto.SkuDTO;
import itcast.cloud.mall.api.sku.dto.SkuStockDTO;
import itcast.cloud.mall.api.sku.fallback.SkuInfoFallbackFactory;
import itcast.cloud.mall.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * 【关键步骤3】SKU 库存和价格 Feign 客户端
 * contextId = "skuInfo-feign" → Bean: mall-product-service-feign-skuInfo-feign
 *
 * 由于 SKU 查询频率最高，配置较低的日志级别以减少 I/O 开销
 */
@FeignClient(
    name = "mall-product-service",
    contextId = "skuInfo-feign",
    path = "/product",
    fallbackFactory = SkuInfoFallbackFactory.class
)
public interface SkuInfoFeignClient {

    @GetMapping("/sku/info/{skuId}")
    Result<SkuDTO> getBySkuId(@PathVariable("skuId") Long skuId);

    @GetMapping("/sku/stock/batch")
    Result<List<SkuStockDTO>> batchQueryStock(
        @RequestParam("skuIds") List<Long> skuIds);
}
```

**Step 5: 差异化配置**

```yaml
spring:
  cloud:
    openfeign:
      client:
        config:
          # 【关键步骤4】全局默认配置
          default:
            connect-timeout: 2000
            read-timeout: 5000
            logger-level: BASIC

          # 【关键步骤5】商品信息配置（contextId 精确匹配）
          product-feign:
            connect-timeout: 3000
            read-timeout: 8000          # 商品详情数据量较大，允许更长读取时间
            logger-level: BASIC

          # 【关键步骤6】品牌信息配置（调用频率低，数据量小）
          brand-feign:
            connect-timeout: 2000
            read-timeout: 3000          # 品牌数据量小，超时时间可更短
            logger-level: FULL          # 低频调用，可以记录完整日志

          # 【关键步骤7】SKU 信息配置（调用频率最高）
          skuInfo-feign:
            connect-timeout: 2000
            read-timeout: 5000
            logger-level: NONE          # 高频调用，关闭日志减少 I/O
            request-interceptors:
              - itcast.cloud.mall.api.sku.interceptor.SkuSourceInterceptor
```

**Step 6: BrandFallbackFactory**

```java
package itcast.cloud.mall.api.brand.fallback;

import itcast.cloud.mall.api.brand.BrandFeignClient;
import itcast.cloud.mall.api.brand.dto.BrandDTO;
import itcast.cloud.mall.common.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * 【关键步骤8】品牌信息降级工厂——降级时返回空数据
 * 品牌信息非核心链路，降级直接返回空不影响主要业务
 */
@Slf4j
@Component
public class BrandFallbackFactory implements FallbackFactory<BrandFeignClient> {

    @Override
    public BrandFeignClient create(Throwable cause) {
        return brandId -> {
            log.warn("品牌服务降级，brandId={}, cause={}", brandId, cause.getMessage());
            return Result.error(503, "品牌信息暂不可用");
        };
    }
}
```

**Step 7: SkuInfoFallbackFactory（带缓存兜底）**

```java
package itcast.cloud.mall.api.sku.fallback;

import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowException;
import itcast.cloud.mall.api.sku.SkuInfoFeignClient;
import itcast.cloud.mall.api.sku.dto.SkuDTO;
import itcast.cloud.mall.api.sku.dto.SkuStockDTO;
import itcast.cloud.mall.common.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 【关键步骤9】SKU 信息降级工厂——核心链路，降级时尽可能返回缓存
 */
@Slf4j
@Component
public class SkuInfoFallbackFactory implements FallbackFactory<SkuInfoFeignClient> {

    @Override
    public SkuInfoFeignClient create(Throwable cause) {
        return new SkuInfoFeignClient() {

            @Override
            public Result<SkuDTO> getBySkuId(Long skuId) {
                if (cause instanceof FlowException) {
                    log.warn("SKU 查询被限流，skuId={}", skuId);
                    return Result.error(429, "查询过于频繁，请稍后重试");
                }
                if (cause instanceof DegradeException) {
                    log.error("SKU 查询已熔断，skuId={}", skuId);
                    // 尝试从本地缓存获取
                    SkuDTO cached = getCachedSku(skuId);
                    if (cached != null) {
                        return Result.success(cached);
                    }
                    return Result.error(503, "SKU 信息暂不可用");
                }
                log.error("SKU 查询异常，skuId={}", skuId, cause);
                return Result.error(500, "查询失败");
            }

            @Override
            public Result<List<SkuStockDTO>> batchQueryStock(List<Long> skuIds) {
                log.warn("SKU 库存批量查询降级，skuIds={}", skuIds);
                return Result.error(503, "库存查询暂不可用");
            }
        };
    }

    private SkuDTO getCachedSku(Long skuId) {
        // 对接 Caffeine 或 Redis 缓存层
        return null;
    }
}
```

**Step 8: 特定拦截器——SKU 调用添加来源标识**

```java
package itcast.cloud.mall.api.sku.interceptor;

import feign.RequestInterceptor;
import feign.RequestTemplate;

/**
 * 【关键步骤10】SKU 查询专用拦截器——标记调用来源
 * 用于商品服务端识别调用方，实施差异化处理
 */
public class SkuSourceInterceptor implements RequestInterceptor {

    @Override
    public void apply(RequestTemplate template) {
        template.header("X-Inventory-Source", "mall-order-service");
        template.header("X-Caller-Module", "order");
    }
}
```

</details>

### 6. 测试验收标准

| 验收项 | 预期结果 |
|--------|---------|
| 三个 FeignClient 同时注册不冲突 | Spring 启动成功，无 Bean 名称冲突错误 |
| `product-feign` 超时 8s 生效 | 模拟慢响应，8s 内不超时 |
| `brand-feign` 超时 3s 生效 | 模拟 4s 响应，brand-feign 超时，product-feign 正常 |
| `skuInfo-feign` 日志级别为 NONE | 日志中无 `[SkuInfoFeignClient#getBySkuId]` 输出 |
| Brand 服务降级 | 返回 `code=503, message="品牌信息暂不可用"` |
| SKU 服务被限流 | 返回 `code=429, message="查询过于频繁"` |
| SKU 调用携带 `X-Inventory-Source` | 商品服务端接收到的请求头包含该字段 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.api;

import itcast.cloud.mall.api.brand.BrandFeignClient;
import itcast.cloud.mall.api.product.ProductFeignClient;
import itcast.cloud.mall.api.sku.SkuInfoFeignClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 【关键步骤11】验证多 FeignClient 同服务注册无冲突
 */
@SpringBootTest
class MultipleFeignClientRegistrationTest {

    @Autowired
    private ApplicationContext context;

    /**
     * 验证三个 FeignClient 均成功注册为不同的 Bean
     */
    @Test
    void testAllThreeFeignClientsRegistered() {
        ProductFeignClient productClient = context.getBean(ProductFeignClient.class);
        BrandFeignClient brandClient = context.getBean(BrandFeignClient.class);
        SkuInfoFeignClient skuClient = context.getBean(SkuInfoFeignClient.class);

        assertNotNull(productClient, "ProductFeignClient 应成功注册");
        assertNotNull(brandClient, "BrandFeignClient 应成功注册");
        assertNotNull(skuClient, "SkuInfoFeignClient 应成功注册");

        // 验证它们是不同的实例
        assertNotSame(productClient, brandClient);
        assertNotSame(brandClient, skuClient);
        assertNotSame(skuClient, productClient);
    }

    /**
     * 验证各降级工厂也已注册
     */
    @Test
    void testAllFallbackFactoriesRegistered() {
        assertTrue(context.containsBean("productFallbackFactory"),
            "ProductFallbackFactory 应注册");
        assertTrue(context.containsBean("brandFallbackFactory"),
            "BrandFallbackFactory 应注册");
        assertTrue(context.containsBean("skuInfoFallbackFactory"),
            "SkuInfoFallbackFactory 应注册");
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.order;

import itcast.cloud.mall.api.brand.BrandFeignClient;
import itcast.cloud.mall.api.product.ProductFeignClient;
import itcast.cloud.mall.api.sku.SkuInfoFeignClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.openfeign.FeignClientProperties;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class FeignClientConfigIsolationTest {

    @Autowired
    private ProductFeignClient productFeignClient;
    @Autowired
    private BrandFeignClient brandFeignClient;
    @Autowired
    private SkuInfoFeignClient skuInfoFeignClient;
    @Autowired
    private FeignClientProperties feignClientProperties;

    @Test
    void testProductFeignConfig() {
        FeignClientProperties.FeignClientConfiguration config =
            feignClientProperties.getConfig().get("product-feign");
        assertNotNull(config);
        assertEquals(8000, config.getReadTimeout(), "商品配置读取超时 8s");
    }

    @Test
    void testBrandFeignConfig() {
        FeignClientProperties.FeignClientConfiguration config =
            feignClientProperties.getConfig().get("brand-feign");
        assertNotNull(config);
        assertEquals(3000, config.getReadTimeout(), "品牌配置读取超时 3s");
    }

    @Test
    void testSkuFeignConfig() {
        FeignClientProperties.FeignClientConfiguration config =
            feignClientProperties.getConfig().get("skuInfo-feign");
        assertNotNull(config);
        assertEquals(FeignClientProperties.Level.NONE, config.getLoggerLevel(),
            "SKU 日志级别 NONE");
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
echo "========== 多 FeignClient 同服务冒烟测试 =========="

echo "[1] 测试商品信息查询（product-feign）..."
curl -s http://localhost:9000/order/test/feign/product/1 | python3 -m json.tool

echo ""
echo "[2] 测试品牌信息查询（brand-feign）..."
curl -s http://localhost:9000/order/test/feign/brand/10 | python3 -m json.tool

echo ""
echo "[3] 测试 SKU 信息查询（skuInfo-feign）..."
curl -s "http://localhost:9000/order/test/feign/sku/batch?skuIds=1,2,3" | python3 -m json.tool

echo ""
echo "[4] 验证 Bean 注册（检查启动日志）..."
# 查看启动日志，应包含三次 "Creating Feign client" 日志，分别对应三个 contextId
echo "检查应用日志中是否包含 3 个 FeignClient 注册信息..."
grep -c "Creating Feign client" /var/log/mall-order.log

echo "========== 冒烟测试完成 =========="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.order;

import itcast.cloud.mall.api.brand.BrandFeignClient;
import itcast.cloud.mall.api.product.ProductFeignClient;
import itcast.cloud.mall.api.sku.SkuInfoFeignClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class FeignClientBeanNamingTest {

    @Autowired
    private ProductFeignClient productFeignClient;
    @Autowired
    private BrandFeignClient brandFeignClient;
    @Autowired
    private SkuInfoFeignClient skuInfoFeignClient;

    @Test
    void testBeanNaming() {
        // 验证三个同 name 的 FeignClient 因 contextId 不同而生成不同的 Bean
        String productName = productFeignClient.getClass().getName();
        String brandName = brandFeignClient.getClass().getName();
        String skuName = skuInfoFeignClient.getClass().getName();

        // SDK 注册的 Bean 名称：mall-product-service-feign-{contextId}
        // 对应类：com.sun.proxy.$ProxyXX
        // 三个代理对象应为不同实例
        assertNotEquals(productFeignClient.hashCode(), brandFeignClient.hashCode());
        assertNotEquals(brandFeignClient.hashCode(), skuInfoFeignClient.hashCode());
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**: 多 FeignClient 共享同一 HTTP 连接池（如果使用 Apache HttpClient 5 作为底层客户端），不会因为 FeignClient 数量增加而消耗额外连接资源。但每个 FeignClient 在初始化时会创建独立的动态代理对象，内存开销极小（KB 级别）。
>
> **生产环境优化建议**:
> 1. `contextId` 命名规范：建议使用 `{业务域}-feign` 格式（如 `product-feign`、`order-feign`），便于配置管理和日志检索。
> 2. 对于配置高度相似的多个 FeignClient，可以将公共配置提取到 `default`，仅在各 contextId 中覆盖差异化部分。
> 3. 如果某个 FeignClient 仅用于特定场景（如管理后台），可以通过 `@ConditionalOnProperty` 控制其是否注册。
>
> **举一反三**:
> - 当同一个微服务需要对接数十个外部服务的 FeignClient 时（如开放平台场景），建议统一管理在 `mall-api` 模块并按外部系统分包：`api/alipay/`、`api/wechat/`、`api/logistics/`。
> - 在 `contextId` 的设计中还可以引入版本信息，如 `product-feign-v1`、`product-feign-v2`，配合 API 版本管理实现灰度升级。
> - 如果项目未来迁移到 Service Mesh（如 Istio），Feign Client 的作用会从"远程调用抽象"转变为"Sidecar 代理的声明式配置"，此时 `contextId` 仍可用于区分不同的流量策略。

---

## 总结

### 五大练习知识体系一览表

| 练习 | 主题 | 核心配置 | 关键技能点 | 生产环境价值 |
|------|------|---------|-----------|-------------|
| 1 | Feign 契约优先设计 | `@EnableFeignClients` + `@FeignClient` | 动态代理、契约解析、模块化分包 | 规范化微服务间接口契约 |
| 2 | 请求头透传拦截器 | `RequestInterceptor` + `header.alloweds` | 白名单安全模式、ThreadLocal上下文 | 全链路认证与追踪透传 |
| 3 | 超时与重试机制 | `connectTimeout`/`readTimeout` + `Retryer` | 安全重试（GET）、指数退避、POST防重 | 避免雪崩，保障可用性 |
| 4 | Feign + Sentinel 熔断 | `feign.sentinel.enabled` + `FallbackFactory` | 异常分类降级、规则动态配置、缓存兜底 | 流量防护，优雅降级 |
| 5 | 多FeignClient同服务 | `contextId` 隔离 + 差异化配置 | Bean命名冲突解决、配置优先级、独立降级 | 模块化设计，灵活运维 |

### 核心知识点

1. **OpenFeign 声明式调用本质**：基于 JDK 动态代理，将 Java 接口方法映射为 HTTP 请求，通过 `SpringMvcContract` 解析 Spring MVC 注解。
2. **拦截器链机制**：`RequestInterceptor` 在 `RequestTemplate` 构建后、发送前执行，适用于请求头透传、签名添加、链路追踪。
3. **重试安全原则**：仅幂等方法（GET/HEAD/OPTIONS）可安全重试，非幂等方法（POST/PUT/DELETE）必须禁止自动重试。
4. **Sentinel 三层防护**：限流（`FlowException`）防止流量过载，熔断（`DegradeException`）隔离故障实例，降级（`FallbackFactory`）保证业务兜底。
5. **contextId 设计模式**：解决同服务多 FeignClient 的 Bean 冲突，同时作为配置隔离、日志级别、拦截器的差异化维度。

### 进阶学习路径

```
OpenFeign 基础实战（本练习）
        │
        ▼
Spring Cloud Circuit Breaker 集成
（Resilience4j vs Sentinel 对比选型）
        │
        ▼
Spring Cloud Gateway + Feign
（网关层路由、聚合调用、响应式编程）
        │
        ▼
分布式事务集成
（Seata AT/TCC 模式 + Feign 调用链事务传播）
        │
        ▼
可观测性体系
（Micrometer + Sleuth/Zipkin + ELK 全链路监控）
```
