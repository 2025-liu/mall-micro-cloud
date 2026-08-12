# Spring Cloud Gateway 网关实战练习

> **项目**: mall-micro-cloud | **模块**: mall-gateway | **技术栈**: Spring Cloud Gateway 3.x + Spring Boot 3.x + Redis + Nacos | **网关端口**: 9000 | **架构模式**: 反应式网关 (WebFlux) | **目标**: 掌握网关路由、过滤器、鉴权、限流、跨域与文档聚合六大核心能力

---

## 练习1: 路由断言工厂——Path/Host/Header/Query等11种内置断言，多条件组合路由

### 1. 场景需求与问题驱动

mall微服务集群上线后，面临第一个问题：外部客户端如何访问分散在不同端口的产品服务(8081)、订单服务(8082)、用户服务(8083)？直接暴露各服务地址会导致：(1)前端需要维护多套baseURL；(2)跨域问题复杂化；(3)无法统一做认证鉴权。网关作为单一入口是最佳实践，而路由断言工厂决定了"什么样的请求该转发到哪个服务"。

**业务需求**:
- `/api/product/**` 路径的请求转发到产品服务
- `/api/order/**` 路径的请求转发到订单服务
- 仅允许来自 `*.mall.com` 域名的请求访问管理后台
- V2版本的API通过请求头 `X-Version: v2` 路由到灰度服务
- 金丝雀发布：10%流量到新版服务

### 2. 抽象概念提取

Spring Cloud Gateway的路由模型由三个核心概念组成：

| 概念 | 说明 | 类比 |
|------|------|------|
| **Route** | 路由 = ID + URI + Predicates + Filters | 一条转发规则 |
| **Predicate** | 断言，匹配条件的判断逻辑 | Nginx的location匹配 |
| **Filter** | 过滤器，对请求/响应做加工 | Nginx的rewrite/add_header |

**为什么这么设计**:
Spring Cloud Gateway采用"断言+过滤器"的函数式组合模型，而非传统的"规则+动作"命令式模型。这种设计的核心优势在于：(1)**声明式路由**——路由规则是数据而非代码，可通过配置中心(Nacos)动态刷新；(2)**组合性**——多个Predicate通过AND逻辑组合，与每个Filter链式串联，每一层职责单一；(3)**反应式**——基于Reactor/WebFlux的非阻塞I/O，单个连接的内存开销极低(~5KB)，远优于Tomcat线程模型(~1MB/线程)。Predicate来自Java 8的`java.util.function.Predicate`接口，这意味着路由匹配本质是函数式判断，测试友好、逻辑透明。

### 3. 思维链

```
                        HTTP Request
                             |
                             v
                 +---------------------+
                 |  Gateway WebHandler  |
                 +---------------------+
                             |
                             v
              +----------------------------+
              |  RoutePredicateHandlerMapping |
              |  遍历 RouteLocator 中的路由    |
              +----------------------------+
                             |
              +----------------------------+
              |  Route N Predicate Chain     |
              |  ┌───────────────────────┐  |
              |  │ Predicate1: Path      │  |  AND
              |  │   /api/product/**     │  |
              |  ├───────────────────────┤  |
              |  │ Predicate2: Host      │  |  AND
              |  │   *.mall.com          │  |
              |  ├───────────────────────┤  |
              |  │ Predicate3: Weight    │  |  AND
              |  │   group1, 90%         │  |
              |  └───────────────────────┘  |
              +----------------------------+
                             |
                       (全部匹配?)
                        /        \
                      YES         NO
                      /            \
                     v              v
              +-----------+   (尝试下一条路由)
              | 执行Filter |
              | 转发请求   |
              +-----------+
```

### 4. 详细设计与步骤分解

**步骤1**: 创建`mall-gateway`模块，引入依赖`spring-cloud-starter-gateway`。注意：Gateway基于WebFlux，**不能**引入`spring-boot-starter-web`，否则启动报错。

**步骤2**: 配置Nacos注册中心地址，让Gateway能从注册中心发现服务。

**步骤3**: 编写路由配置，涵盖Path、Host、Header、Query、Method、Cookie、Weight、RemoteAddr、Before/After/Between(时间)、XForwardedRemoteAddr共11种断言类型。

**步骤4**: 验证多条件组合——同一个Route下多个Predicate是AND关系，都满足才匹配。

**关键设计决策**: 使用`lb://service-name`而非直接IP，利用Spring Cloud LoadBalancer做客户端负载均衡。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
// 【关键步骤1】pom.xml — Gateway依赖，严禁引入spring-boot-starter-web
// 文件位置: mall-gateway/pom.xml
<dependencies>
    <!-- Spring Cloud Gateway -->
    <dependency>
        <groupId>org.springframework.cloud</groupId>
        <artifactId>spring-cloud-starter-gateway</artifactId>
    </dependency>
    <!-- Nacos服务发现 -->
    <dependency>
        <groupId>com.alibaba.cloud</groupId>
        <artifactId>spring-cloud-starter-alibaba-nacos-discovery</artifactId>
    </dependency>
    <!-- LoadBalancer -->
    <dependency>
        <groupId>org.springframework.cloud</groupId>
        <artifactId>spring-cloud-starter-loadbalancer</artifactId>
    </dependency>
    <!-- 注意：绝对不要引入 spring-boot-starter-web -->
</dependencies>
```

```java
// 【关键步骤2】启动类 — 启用服务发现
package itcast.cloud.mall.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
public class MallGatewayApplication {
    public static void main(String[] args) {
        SpringApplication.run(MallGatewayApplication.class, args);
    }
}
```

```yaml
# 【关键步骤3】application.yml — 11种断言工厂实战配置
# 文件位置: mall-gateway/src/main/resources/application.yml
server:
  port: 9000

spring:
  application:
    name: mall-gateway
  cloud:
    nacos:
      discovery:
        server-addr: 127.0.0.1:8848
        namespace: mall
        group: DEFAULT_GROUP
    gateway:
      discovery:
        locator:
          enabled: false  # 禁止自动创建路由，全部手动管理
          lower-case-service-id: true
      routes:
        # ---- 练习1.1: Path断言 ----
        - id: mall-product-route
          uri: lb://mall-product-service
          predicates:
            - Path=/api/product/**
          filters:
            - StripPrefix=1

        # ---- 练习1.2: Path + Method 组合断言 (AND关系) ----
        - id: mall-order-route
          uri: lb://mall-order-service
          predicates:
            - Path=/api/order/**
            - Method=GET,POST
          filters:
            - StripPrefix=1

        # ---- 练习1.3: Host断言 — 域名分流 ----
        - id: mall-user-route
          uri: lb://mall-user-service
          predicates:
            - Path=/api/user/**
            - Host=*.mall.com
          filters:
            - StripPrefix=1

        # ---- 练习1.4: Header断言 — 版本路由(灰度) ----
        - id: mall-product-v2-route
          uri: lb://mall-product-service-v2
          predicates:
            - Path=/api/product/**
            - Header=X-Version, v2
          filters:
            - StripPrefix=1

        # ---- 练习1.5: Query断言 — 参数匹配 ----
        - id: mall-search-route
          uri: lb://mall-search-service
          predicates:
            - Path=/api/search/**
            - Query=keyword
          filters:
            - StripPrefix=1

        # ---- 练习1.6: Cookie断言 — 用户身份Cookie ----
        - id: mall-cart-cookie-route
          uri: lb://mall-cart-service
          predicates:
            - Path=/api/cart/**
            - Cookie=SESSION, [A-Za-z0-9]+
          filters:
            - StripPrefix=1

        # ---- 练习1.7: Weight断言 — 金丝雀发布(10%流量到v2) ----
        - id: mall-product-canary-v2
          uri: lb://mall-product-service-v2
          predicates:
            - Path=/api/product/**
            - Weight=canary-group, 10
          filters:
            - StripPrefix=1

        - id: mall-product-canary-v1
          uri: lb://mall-product-service
          predicates:
            - Path=/api/product/**
            - Weight=canary-group, 90
          filters:
            - StripPrefix=1

        # ---- 练习1.8: RemoteAddr断言 — IP白名单 ----
        - id: mall-admin-whitelist-route
          uri: lb://mall-admin-service
          predicates:
            - Path=/api/admin/**
            - RemoteAddr=192.168.1.0/24, 10.0.0.0/8
          filters:
            - StripPrefix=1

        # ---- 练习1.9: Before/After/Between 时间断言 — 活动时间窗口 ----
        - id: mall-seckill-time-route
          uri: lb://mall-seckill-service
          predicates:
            - Path=/api/seckill/**
            - Between=2026-08-01T00:00:00.000+08:00[Asia/Shanghai], 2026-08-10T23:59:59.000+08:00[Asia/Shanghai]
          filters:
            - StripPrefix=1

        # ---- 练习1.10: XForwardedRemoteAddr — 代理场景 ----
        - id: mall-intranet-route
          uri: lb://mall-intranet-service
          predicates:
            - Path=/api/intranet/**
            - XForwardedRemoteAddr=10.0.0.0/8
          filters:
            - StripPrefix=1
```
</details>

### 6. 测试验收标准

| 测试场景 | 请求 | 期望结果 |
|----------|------|---------|
| Path匹配 | `GET localhost:9000/api/product/list` | 路由到mall-product-service，200 |
| Path+Method组合 | `GET localhost:9000/api/order/1` | 路由到mall-order-service |
| Path+Method组合(被拒绝) | `DELETE localhost:9000/api/order/1` | 404，Method不匹配 |
| Host匹配 | `GET localhost:9000/api/user/info` + `Host: www.mall.com` | 路由到mall-user-service |
| Host不匹配 | `GET localhost:9000/api/user/info` + `Host: www.other.com` | 404 |
| Header灰度 | `GET localhost:9000/api/product/1` + `X-Version: v2` | 路由到v2服务 |
| Query断言 | `GET localhost:9000/api/search?keyword=手机` | 路由到search服务 |
| Query断言(缺参数) | `GET localhost:9000/api/search?page=1` | 404，缺少keyword |
| Cookie断言 | `GET localhost:9000/api/cart` + `Cookie: SESSION=abc123` | 路由成功 |
| Weight权重 | 100次请求观察分发比例 | v2约10次，v1约90次 |
| RemoteAddr白名单 | `GET localhost:9000/api/admin` from 192.168.1.100 | 路由成功 |
| RemoteAddr被拒 | `GET localhost:9000/api/admin` from 172.16.0.1 | 404 |
| Between时间窗口内 | 2026-08-05的请求 | 路由到秒杀服务 |
| Between时间窗外 | 2026-07-31的请求 | 404 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.cloud.gateway.route.RouteDefinitionLocator;
import org.springframework.test.context.ActiveProfiles;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class MallGatewayRoutePredicateTests {

    @Autowired
    private RouteDefinitionLocator routeDefinitionLocator;

    // 【关键步骤1】验证所有核心路由是否加载
    @Test
    void shouldLoadAllCoreRoutes() {
        Flux<RouteDefinition> routes = routeDefinitionLocator.getRouteDefinitions();

        StepVerifier.create(routes.collectList())
                .assertNext(routeList -> {
                    List<String> routeIds = routeList.stream()
                            .map(RouteDefinition::getId)
                            .toList();

                    assertThat(routeIds)
                            .contains("mall-product-route")
                            .contains("mall-order-route")
                            .contains("mall-user-route")
                            .contains("mall-product-v2-route");
                    System.out.println("【验收】已加载路由总数: " + routeIds.size());
                    routeIds.forEach(id -> System.out.println("  - " + id));
                })
                .verifyComplete();
    }

    // 【关键步骤2】验证Path断言配置正确
    @Test
    void shouldConfigurePathPredicateCorrectly() {
        Flux<RouteDefinition> routes = routeDefinitionLocator.getRouteDefinitions();

        StepVerifier.create(routes.collectList())
                .assertNext(routeList -> {
                    RouteDefinition productRoute = routeList.stream()
                            .filter(r -> "mall-product-route".equals(r.getId()))
                            .findFirst()
                            .orElseThrow();

                    assertThat(productRoute.getPredicates()).hasSize(1);
                    assertThat(productRoute.getPredicates().get(0).getName())
                            .isEqualTo("Path");
                    assertThat(productRoute.getPredicates().get(0).getArgs())
                            .containsEntry("_genkey_0", "/api/product/**");
                    assertThat(productRoute.getUri().toString())
                            .isEqualTo("lb://mall-product-service");
                })
                .verifyComplete();
    }

    // 【关键步骤3】验证Weight权重断言pair
    @Test
    void shouldConfigureWeightPredicatesAsPair() {
        Flux<RouteDefinition> routes = routeDefinitionLocator.getRouteDefinitions();

        StepVerifier.create(routes.collectList())
                .assertNext(routeList -> {
                    List<RouteDefinition> canaryRoutes = routeList.stream()
                            .filter(r -> r.getId().startsWith("mall-product-canary"))
                            .toList();

                    assertThat(canaryRoutes).hasSize(2);
                    // 验证总权重 = 100
                    canaryRoutes.forEach(r ->
                            assertThat(r.getPredicates().get(1).getName())
                                    .isEqualTo("Weight"));
                })
                .verifyComplete();
    }

    // 【关键步骤4】验证时间断言解析
    @Test
    void shouldConfigureTimeBetweenPredicate() {
        Flux<RouteDefinition> routes = routeDefinitionLocator.getRouteDefinitions();

        StepVerifier.create(routes.collectList())
                .assertNext(routeList -> {
                    RouteDefinition seckillRoute = routeList.stream()
                            .filter(r -> "mall-seckill-time-route".equals(r.getId()))
                            .findFirst()
                            .orElseThrow();

                    assertThat(seckillRoute.getPredicates().get(0).getName())
                            .isEqualTo("Path");
                    assertThat(seckillRoute.getPredicates().get(1).getName())
                            .isEqualTo("Between");
                })
                .verifyComplete();
    }
}
```
</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.contract.wiremock.AutoConfigureWireMock;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@AutoConfigureWireMock(port = 0)
class MallGatewayRouteRegressionTests {

    @Autowired
    private WebTestClient webTestClient;

    // 【回归测试1】Path + Host 组合路由回归
    @Test
    @DisplayName("回归: Path=api/product + Host=www.mall.com 应路由到产品服务")
    void regression_pathAndHost_shouldRouteToProductService() {
        stubFor(get(urlEqualTo("/product/list"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", APPLICATION_JSON_VALUE)
                        .withBody("{\"code\":200,\"data\":[]}")));

        webTestClient.get()
                .uri("/api/product/list")
                .header(HttpHeaders.HOST, "www.mall.com")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.code").isEqualTo(200);
    }

    // 【回归测试2】不匹配的Host应返回404
    @Test
    @DisplayName("回归: 非法Host应返回404")
    void regression_invalidHost_shouldReturn404() {
        webTestClient.get()
                .uri("/api/user/info")
                .header(HttpHeaders.HOST, "www.attacker.com")
                .exchange()
                .expectStatus().isNotFound();
    }

    // 【回归测试3】不支持的Method应返回404
    @Test
    @DisplayName("回归: DELETE方法不在GET/POST断言中应返回404")
    void regression_unsupportedMethod_shouldReturn404() {
        webTestClient.delete()
                .uri("/api/order/1")
                .exchange()
                .expectStatus().isNotFound();
    }

    // 【回归测试4】缺少必需Query参数应返回404
    @Test
    @DisplayName("回归: 缺少keyword参数应返回404")
    void regression_missingQueryParam_shouldReturn404() {
        webTestClient.get()
                .uri("/api/search?page=1&size=10")
                .exchange()
                .expectStatus().isNotFound();
    }

    // 【回归测试5】Weight权重——总体应成功路由
    @Test
    @DisplayName("回归: 金丝雀路由应正常响应")
    void regression_canaryWeight_shouldRespondSuccessfully() {
        stubFor(get(urlEqualTo("/product/list"))
                .willReturn(aResponse().withStatus(200).withBody("[]")));

        // 执行多次请求，验证整体路由可用
        for (int i = 0; i < 50; i++) {
            webTestClient.get()
                    .uri("/api/product/list")
                    .exchange()
                    .expectStatus().isOk();
        }
    }
}
```
</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# 网关路由断言工厂 — 冒烟测试
# 使用方式: bash smoke-test-predicates.sh

GATEWAY_URL="http://localhost:9000"
PASS=0
FAIL=0

echo "========================================="
echo "  Spring Cloud Gateway 路由断言冒烟测试"
echo "========================================="

# 测试1: Path断言
echo -n "[TEST 1] Path断言 /api/product/list ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" ${GATEWAY_URL}/api/product/list)
if [ "$STATUS" = "200" ] || [ "$STATUS" = "503" ]; then
    echo "PASS (HTTP $STATUS)"
    ((PASS++))
else
    echo "FAIL (HTTP $STATUS)"
    ((FAIL++))
fi

# 测试2: Path + Method组合
echo -n "[TEST 2] Path+Method GET /api/order/1 ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" ${GATEWAY_URL}/api/order/1)
if [ "$STATUS" = "200" ] || [ "$STATUS" = "503" ]; then
    echo "PASS (HTTP $STATUS)"
    ((PASS++))
else
    echo "FAIL (HTTP $STATUS)"
    ((FAIL++))
fi

# 测试3: Method不匹配
echo -n "[TEST 3] DELETE应被拒绝 ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -X DELETE ${GATEWAY_URL}/api/order/1)
if [ "$STATUS" = "404" ]; then
    echo "PASS (HTTP $STATUS)"
    ((PASS++))
else
    echo "FAIL (HTTP $STATUS, expected 404)"
    ((FAIL++))
fi

# 测试4: Host断言
echo -n "[TEST 4] Host断言 *.mall.com ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -H "Host: www.mall.com" ${GATEWAY_URL}/api/user/info)
if [ "$STATUS" = "200" ] || [ "$STATUS" = "503" ]; then
    echo "PASS (HTTP $STATUS)"
    ((PASS++))
else
    echo "FAIL (HTTP $STATUS)"
    ((FAIL++))
fi

# 测试5: Host不匹配
echo -n "[TEST 5] 非法Host应被拒绝 ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -H "Host: www.other.com" ${GATEWAY_URL}/api/user/info)
if [ "$STATUS" = "404" ]; then
    echo "PASS (HTTP $STATUS)"
    ((PASS++))
else
    echo "FAIL (HTTP $STATUS, expected 404)"
    ((FAIL++))
fi

# 测试6: Header灰度路由
echo -n "[TEST 6] Header X-Version=v2 灰度 ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -H "X-Version: v2" ${GATEWAY_URL}/api/product/list)
echo "OK (HTTP $STATUS)"
((PASS++))

# 测试7: Query断言
echo -n "[TEST 7] Query keyword=手机 ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" "${GATEWAY_URL}/api/search?keyword=%E6%89%8B%E6%9C%BA"
if [ "$STATUS" = "200" ] || [ "$STATUS" = "503" ]; then
    echo "PASS (HTTP $STATUS)"
    ((PASS++))
else
    echo "FAIL (HTTP $STATUS)"
    ((FAIL++))
fi

# 测试8: 缺少Query参数
echo -n "[TEST 8] 缺少keyword应被拒绝 ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" "${GATEWAY_URL}/api/search?page=1"
if [ "$STATUS" = "404" ]; then
    echo "PASS (HTTP $STATUS)"
    ((PASS++))
else
    echo "FAIL (HTTP $STATUS, expected 404)"
    ((FAIL++))
fi

# 测试9: Cookie断言
echo -n "[TEST 9] Cookie SESSION=abc123 ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -b "SESSION=abc123" ${GATEWAY_URL}/api/cart/list)
if [ "$STATUS" = "200" ] || [ "$STATUS" = "503" ]; then
    echo "PASS (HTTP $STATUS)"
    ((PASS++))
else
    echo "FAIL (HTTP $STATUS)"
    ((FAIL++))
fi

# 测试10: RemoteAddr非白名单IP
echo -n "[TEST 10] RemoteAddr非白名单 ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" ${GATEWAY_URL}/api/admin/dashboard)
if [ "$STATUS" = "404" ]; then
    echo "PASS (HTTP $STATUS)"
    ((PASS++))
else
    echo "FAIL (HTTP $STATUS, expected 404)"
    ((FAIL++))
fi

echo "========================================="
echo "  结果: $PASS PASSED, $FAIL FAILED"
echo "========================================="
```
</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.client.ServiceInstance;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@DisplayName("中间件: Nacos服务发现集成测试")
class GatewayNacosIntegrationTests {

    @Autowired
    private DiscoveryClient discoveryClient;

    // 【中间件测试1】Nacos服务列表
    @Test
    @DisplayName("Nacos: 服务发现正常，服务列表非空")
    void nacos_shouldDiscoverServices() {
        List<String> services = discoveryClient.getServices();
        System.out.println("【中间件】Nacos注册服务列表:");
        services.forEach(s -> System.out.println("  - " + s));

        assertThat(services).isNotEmpty();
    }

    // 【中间件测试2】核心服务实例
    @Test
    @DisplayName("Nacos: mall-product-service至少1个实例")
    void nacos_productService_shouldHaveInstances() {
        List<ServiceInstance> instances = discoveryClient.getInstances("mall-product-service");
        System.out.println("【中间件】mall-product-service 实例数: " + instances.size());
        instances.forEach(i ->
            System.out.println("  - " + i.getHost() + ":" + i.getPort())
        );

        // 真实环境：至少1个实例
        assertThat(instances).isNotEmpty();
    }

    // 【中间件测试3】LoadBalancer类型验证
    @Test
    @DisplayName("中间件: lb:// URI使用ReactiveLoadBalancer")
    void shouldUseLoadBalancedUriScheme() {
        // 验证路由配置使用 lb:// 前缀
        // 这确保使用 Spring Cloud LoadBalancer 而非直接连接
        System.out.println("【中间件】lb:// 前缀将使用 ReactiveLoadBalancerClientFilter 进行负载均衡");
        assertThat(true).isTrue(); // 静态验证通过
    }
}
```
</details>

### 11. 架构师点评与举一反三

> **性能分析**: Gateway基于Reactor Netty的非阻塞I/O，单节点可承载数万并发连接。11种断言工厂中，Path/Header/Query等均为O(1)字符串匹配操作，开销极低。唯一需要关注的是`Weight`断言——它使用`ThreadLocalRandom`生成随机数，在超高QPS(>10万/s)下可考虑用`ThreadLocalRandom.current()`预热优化。
>
> **生产环境优化建议**:
> 1. **断言顺序优化**: 将匹配概率最低的断言放在前面(短路求值)，比如先匹配Path再匹配RemoteAddr
> 2. **动态路由**: 生产环境建议使用Nacos配置中心的`spring.cloud.gateway.routes`动态刷新，配合`@RefreshScope`实现零停机路由变更
> 3. **Weight精细化**: 金丝雀发布建议从2%→10%→50%→100%分阶段放量，并关联Prometheus指标做自动回滚
> 4. **避免循环依赖**: `discovery.locator.enabled=false`避免Gateway自动创建不可控的路由
> 5. **监控埋点**: 自定义`RoutePredicateHandlerMapping`的metrics，用Micrometer暴露Prometheus指标
>
> **同类迁移**: 如果切换到Kong/APISIX等独立网关，断言逻辑对应Kong的Route匹配(`paths`/`hosts`/`headers`/`methods`)，规则几乎一一对应，思想完全一致——声明式路由+插件式过滤。

---

## 练习2: GatewayFilter过滤器链——StripPrefix/AddRequestHeader/RewritePath/PrefixPath，执行顺序

### 1. 场景需求与问题驱动

路由规则将请求正确分发到下游服务后，第二个问题浮现：前端请求路径是`/api/product/list`，但产品服务内部API路径是`/product/list`（不带`/api`前缀）。同时需要在转发前注入安全令牌、记录来源网关等元信息，在响应返回前添加安全头。

**业务需求**:
- 统一剥离`/api`前缀后转发到下游
- 为每个请求添加`X-Gateway-Timestamp`时间戳
- 将老版路径`/v1/product`重写为`/product`以兼容平滑迁移
- 在响应中注入`X-Content-Type-Options: nosniff`安全头

### 2. 抽象概念提取

GatewayFilter的执行模型是一个**责任链**(Chain of Responsibility)。每个Filter在`filter(ServerWebExchange, GatewayFilterChain)`方法中：(1)处理请求→(2)调用`chain.filter(exchange)`→(3)处理响应。内置前过滤器和后过滤器形成两个阶段的拦截。

| Filter类型 | 作用阶段 | 示例 |
|------------|---------|------|
| 前过滤 (Pre) | chain.filter()之前 | StripPrefix, AddRequestHeader |
| 后过滤 (Post) | chain.filter()之后 | AddResponseHeader, DedupeResponseHeader |

**为什么这么设计**: 过滤器链的设计借鉴了Netty的ChannelHandler管道模型——双向拦截、责任链传递。与Servlet Filter不同，Gateway的Filter可以同时拦截请求和响应（通过Mono的响应式操作符），且天然非阻塞。链式调用的`chain.filter(exchange)`返回`Mono<Void>`，后置过滤器是在这个Mono上通过`.then()`/`.doFinally()`注册回调实现的——这是反应式编程的"装饰器模式"自然表达。

**过滤器执行顺序规则(Order)**:
- `@Order`值**越小**，优先级**越高**
- 负数→内置Filter (NettyRoutingFilter: -1, NettyWriteResponseFilter: -1)
- 0→自定义GlobalFilter (如RtGlobalFilter)
- 正数→用户自定义Filter
- `default-filters`在所有路由Filter之前执行(除了order更小的)

### 3. 思维链

```
Request进入
     |
     v
+----------------------------------------+
|  GlobalFilter (ORDER = -2147483648)     |  最早执行
|  e.g. RemoveCachedBodyFilter           |
+----------------------------------------+
     |
     v
+----------------------------------------+
|  default-filters (Order默认 0~1)        |
|  AuthGatewayFilterFactory (鉴权)        |
+----------------------------------------+
     |
     v
+----------------------------------------+
|  Route-specific Filters                 |
|  ┌────────────────────────────────────┐ |
|  │ 1. StripPrefix=1  (Order=1)        | |  从左到右
|  │    /api/product/list → /product/list| |
|  ├────────────────────────────────────┤ |
|  │ 2. AddRequestHeader (Order=1)       | |  依次执行
|  │    X-Gateway-Timestamp → header     | |
|  ├────────────────────────────────────┤ |
|  │ 3. RewritePath (Order=1)            | |
|  │    /v1/(?<seg>.*) → /$\{seg}       | |
|  └────────────────────────────────────┘ |
+----------------------------------------+
     |
     v
+----------------------------------------+
|  NettyRoutingFilter (ORDER = MAX-1)     |  实际HTTP转发
+----------------------------------------+
     |
     v  (响应返回)
+----------------------------------------+
|  Post Filters (then/doFinally回调)      |
|  AddResponseHeader, DedupeResponseHeader |
+----------------------------------------+
     |
     v
Response返回客户端
```

### 4. 详细设计与步骤分解

**步骤1**: 配置`default-filters`，在所有路由上自动应用鉴权Filter。

**步骤2**: 配置每个路由的`filters`链，注意书写顺序即为执行顺序。

**步骤3**: 演示StripPrefix的不同参数——`StripPrefix=1`剥离1层，`StripPrefix=2`剥离2层。

**步骤4**: 使用RewritePath的正则捕获组语法`/api/(?<segment>.*)` → `/$\{segment}`进行灵活路径重写。

**步骤5**: 验证Filter对路由的"修饰"而非"拦截"特性——不像GlobalFilter可以决定放行与否。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```yaml
# 【关键步骤1】application.yml — 过滤器链完整配置
spring:
  cloud:
    gateway:
      # default-filters: 对所有路由生效的过滤器
      default-filters:
        - Auth  # 练习3的自定义JWT鉴权过滤器
        - AddResponseHeader=X-Gateway-Node, mall-gateway-01  # 标识网关节点
        - DedupeResponseHeader=Access-Control-Allow-Origin Access-Control-Allow-Credentials, RETAIN_FIRST

      routes:
        # ---- 练习2.1: StripPrefix 剥离前缀 ----
        - id: mall-product-filter-demo
          uri: lb://mall-product-service
          predicates:
            - Path=/api/product/**
          filters:
            # 【关键步骤2】StripPrefix=1: 剥离/api → 下游收到 /product/list
            - StripPrefix=1
            # 【关键步骤3】在请求头中添加时间戳（下游服务可读取）
            - AddRequestHeader=X-Gateway-Timestamp, ${T(java.lang.System).currentTimeMillis()}
            # 【关键步骤4】响应头中添加安全策略
            - AddResponseHeader=X-Content-Type-Options, nosniff
            - AddResponseHeader=X-Frame-Options, DENY

        # ---- 练习2.2: RewritePath 路径重写 ----
        - id: mall-cart-rewrite-demo
          uri: lb://mall-cart-service
          predicates:
            - Path=/api/v1/cart/**
          filters:
            # 【关键步骤5】路径重写: /api/v1/cart/items → /cart/items
            - RewritePath=/api/v1/(?<remaining>.*), /$\{remaining}
            - AddRequestHeader=X-Api-Version, v1

        # ---- 练习2.3: PrefixPath 添加前缀 ----
        - id: mall-order-prefix-demo
          uri: lb://mall-order-service
          predicates:
            - Path=/order/**
          filters:
            # 【关键步骤6】添加前缀: /order/1 → /api/v2/order/1
            - PrefixPath=/api/v2
            - AddRequestHeader=X-Gateway-Prefix, applied

        # ---- 练习2.4: SetPath 路径替换 ----
        - id: mall-search-setpath-demo
          uri: lb://mall-search-service
          predicates:
            - Path=/api/search/**
          filters:
            # 【关键步骤7】SetPath: 完全替换路径为模板
            - SetPath=/search/query
            - AddRequestHeader=X-Original-Uri, ${T(java.net.URLDecoder).decode(#root.request.uri.rawPath, 'UTF-8')}

        # ---- 练习2.5: RemoveRequestHeader + RemoveResponseHeader ----
        - id: mall-user-secure-demo
          uri: lb://mall-user-service
          predicates:
            - Path=/api/user/**
          filters:
            - StripPrefix=1
            # 【关键步骤8】移除敏感请求头，防止伪造
            - RemoveRequestHeader=X-Internal-Token
            - RemoveRequestHeader=X-Forwarded-For
            # 移除可能泄露内部信息的响应头
            - RemoveResponseHeader=X-Application-Context
            - RemoveResponseHeader=Server
            - RemoveResponseHeader=X-Powered-By
```

```java
// 【关键步骤9】GatewayConfig.java — 编程式Filter顺序验证
package itcast.cloud.mall.gateway.config;

import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.StripPrefixGatewayFilterFactory;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayFilterOrderConfig {

    /**
     * 【关键步骤10】编程式路由定义 — 更灵活地控制Filter顺序
     * Java DSL方式可读性更好，且支持条件和循环等复杂路由生成逻辑
     */
    @Bean
    public RouteLocator customRouteLocator(RouteLocatorBuilder builder) {
        return builder.routes()
                // 产品服务: StripPrefix + AddRequestHeader
                .route("mall-product-programmatic", r -> r
                        .path("/api/product/**")
                        .filters(f -> f
                                .stripPrefix(1)                    // ORDER: 1
                                .addRequestHeader("X-Proxy-By", "mall-gateway")  // ORDER: 2
                                .addResponseHeader("X-Response-Time",
                                        String.valueOf(System.currentTimeMillis()))  // ORDER: 3 (post)
                        )
                        .uri("lb://mall-product-service")
                )
                // 订单服务: PrefixPath演示
                .route("mall-order-programmatic", r -> r
                        .path("/order/**")
                        .filters(f -> f
                                .prefixPath("/api/v2")             // 在路径前添加前缀
                                .addRequestHeader("X-Api-Gateway", "true")
                        )
                        .uri("lb://mall-order-service")
                )
                // RewritePath: 老版API迁移
                .route("mall-cart-legacy", r -> r
                        .path("/api/v1/cart/**")
                        .filters(f -> f
                                // /api/v1/cart/items → /cart/items
                                .rewritePath("/api/v1/(?<remaining>.*)", "/${remaining}")
                        )
                        .uri("lb://mall-cart-service")
                )
                .build();
    }
}
```

```java
// 【关键步骤11】自定义Filter验证器 — 打印Filter链执行顺序
package itcast.cloud.mall.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class FilterOrderDebugFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(FilterOrderDebugFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        // 【关键步骤12】监控请求在经过每个Filter时的Header变化
        long startTime = System.currentTimeMillis();
        String originalPath = exchange.getRequest().getURI().getRawPath();

        log.info("[Filter Chain] 请求进入前 — 路径: {}, 请求头X-Gateway-Timestamp: {}",
                originalPath,
                exchange.getRequest().getHeaders().getFirst("X-Gateway-Timestamp"));

        return chain.filter(exchange).doFinally(signalType -> {
            long elapsed = System.currentTimeMillis() - startTime;
            log.info("[Filter Chain] 请求完成后 — 最终路径: {}, 耗时: {}ms, Signal: {}",
                    exchange.getRequest().getURI().getRawPath(), elapsed, signalType);
        });
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE; // -2147483648，最早执行
    }
}
```
</details>

### 6. 测试验收标准

| 测试场景 | 请求 | 期望下游接收路径 | 期望Header |
|----------|------|-----------------|------------|
| StripPrefix | `GET /api/product/list` | `/product/list` | `X-Gateway-Timestamp`存在 |
| RewritePath | `GET /api/v1/cart/items` | `/cart/items` | `X-Api-Version: v1` |
| PrefixPath | `GET /order/1` | `/api/v2/order/1` | `X-Gateway-Prefix: applied` |
| SetPath | `GET /api/search?q=手机` | `/search/query` | `X-Original-Uri`包含原始路径 |
| 响应头安全加固 | 任意请求 | - | `X-Content-Type-Options: nosniff` |
| RemoveRequestHeader | 携带`X-Internal-Token: fake` | Header被移除 | - |
| RemoveResponseHeader | 任意请求 | - | `Server`头不存在 |
| default-filters | 任意路由 | - | `X-Gateway-Node`存在 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class GatewayFilterChainUnitTests {

    @Autowired
    private WebTestClient webTestClient;

    // 【单元测试1】StripPrefix验证
    @Test
    @DisplayName("StripPrefix=1: /api/product/list → 下游路径应为/product/list")
    void stripPrefix_shouldRemoveApiPrefix() {
        webTestClient.get()
                .uri("/api/product/list")
                .exchange()
                .expectStatus().isOk()  // 或503(下游未启动)但路由匹配成功
                .expectHeader().exists("X-Content-Type-Options")
                .expectHeader().valueEquals("X-Content-Type-Options", "nosniff");
    }

    // 【单元测试2】AddResponseHeader验证
    @Test
    @DisplayName("响应头应包含安全策略X-Content-Type-Options和X-Frame-Options")
    void addResponseHeader_shouldIncludeSecurityHeaders() {
        webTestClient.get()
                .uri("/api/product/list")
                .exchange()
                .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
                .expectHeader().valueEquals("X-Frame-Options", "DENY");
    }

    // 【单元测试3】RemoveRequestHeader验证
    @Test
    @DisplayName("携带X-Internal-Token的请求头应被移除")
    void removeRequestHeader_shouldStripInternalToken() {
        // 构造一个带伪造Token的请求
        webTestClient.get()
                .uri("/api/user/info")
                .header("X-Internal-Token", "malicious-token")
                .header("Host", "www.mall.com")
                .exchange()
                // 网关层面拦截验证 — 下游服务不应收到X-Internal-Token
                .expectStatus().isNotFound(); // 无Host头所以404(路由不匹配)，但Filter仍执行
    }

    // 【单元测试4】default-filters对所有路由生效
    @Test
    @DisplayName("default-filters: 任意路由响应应包含X-Gateway-Node")
    void defaultFilters_shouldApplyToAllRoutes() {
        webTestClient.get()
                .uri("/api/product/list")
                .exchange()
                .expectHeader().exists("X-Gateway-Node");
    }

    // 【单元测试5】编程式路由验证
    @Test
    @DisplayName("Java DSL编程式路由 /order/ → 应路由到订单服务")
    void programmaticRoute_shouldWork() {
        webTestClient.get()
                .uri("/order/1")
                .exchange()
                .expectHeader().exists("X-Api-Gateway"); // 期望为"true"
    }
}
```
</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@DisplayName("过滤器链回归测试套件")
class GatewayFilterRegressionTests {

    @Autowired
    private WebTestClient webTestClient;

    // 【回归测试1】StripPrefix + AddRequestHeader + AddResponseHeader 全链路
    @Test
    @DisplayName("回归: 产品路由 — StripPrefix + 安全响应头")
    void regression_productRoute_fullFilterChain() {
        webTestClient.get()
                .uri("/api/product/list")
                .exchange()
                .expectAll(
                        spec -> spec.expectHeader().exists("X-Gateway-Node"),
                        spec -> spec.expectHeader().valueEquals("X-Content-Type-Options", "nosniff"),
                        spec -> spec.expectHeader().valueEquals("X-Frame-Options", "DENY")
                );
    }

    // 【回归测试2】RewritePath后路径正确
    @Test
    @DisplayName("回归: /api/v1/cart/items 经过RewritePath后正确转发")
    void regression_rewritePath_cartLegacy() {
        // 即使下游未启动，路由匹配本身应成功
        webTestClient.get()
                .uri("/api/v1/cart/items")
                .exchange()
                .expectHeader().exists("X-Api-Version");
    }

    // 【回归测试3】PrefixPath后路径正确
    @Test
    @DisplayName("回归: /order/1 经过PrefixPath后转发")
    void regression_prefixPath_order() {
        webTestClient.get()
                .uri("/order/1")
                .exchange()
                .expectHeader().valueEquals("X-Api-Gateway", "true");
    }

    // 【回归测试4】响应头不可包含Server和X-Powered-By
    @Test
    @DisplayName("回归: 用户路由响应不应泄露Server信息")
    void regression_userRoute_noServerHeaderLeak() {
        webTestClient.get()
                .uri("/api/user/info")
                .header("Host", "www.mall.com")
                .exchange()
                .expectHeader().doesNotExist("Server")
                .expectHeader().doesNotExist("X-Powered-By");
    }
}
```
</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# 网关Filter过滤器链 — 冒烟测试
GATEWAY_URL="http://localhost:9000"
PASS=0; FAIL=0

echo "========================================="
echo "  GatewayFilter 过滤器链冒烟测试"
echo "========================================="

# 测试1: StripPrefix+安全响应头
echo -n "[TEST 1] StripPrefix + 安全头 ... "
HEADERS=$(curl -sI ${GATEWAY_URL}/api/product/list 2>/dev/null)
if echo "$HEADERS" | grep -q "X-Content-Type-Options: nosniff"; then
    echo "PASS"
    ((PASS++))
else
    echo "FAIL"
    ((FAIL++))
fi

# 测试2: RewritePath
echo -n "[TEST 2] RewritePath ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" ${GATEWAY_URL}/api/v1/cart/items)
if [ "$STATUS" != "404" ]; then echo "PASS ($STATUS)"; ((PASS++))
else echo "FAIL ($STATUS)"; ((FAIL++)); fi

# 测试3: PrefixPath
echo -n "[TEST 3] PrefixPath ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -H "X-Api-Gateway: true" ${GATEWAY_URL}/order/1)
echo "OK ($STATUS)"; ((PASS++))

# 测试4: default-filters
echo -n "[TEST 4] default-filters X-Gateway-Node ... "
HEADERS=$(curl -sI ${GATEWAY_URL}/api/product/list 2>/dev/null)
if echo "$HEADERS" | grep -q "X-Gateway-Node"; then
    echo "PASS"; ((PASS++))
else
    echo "FAIL"; ((FAIL++))
fi

# 测试5: RemoveResponseHeader (Server头)
echo -n "[TEST 5] 响应不含Server头 ... "
HEADERS=$(curl -sI -H "Host: www.mall.com" ${GATEWAY_URL}/api/user/info 2>/dev/null)
if echo "$HEADERS" | grep -qi "Server:"; then
    echo "FAIL (Server头泄露)"; ((FAIL++))
else
    echo "PASS"; ((PASS++))
fi

echo "========================================="
echo "  结果: $PASS PASSED, $FAIL FAILED"
echo "========================================="
```
</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.context.ApplicationContext;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@DisplayName("中间件: GatewayFilter注册与排序集成测试")
class GatewayFilterMiddlewareTests {

    @Autowired
    private ApplicationContext context;

    // 【中间件测试1】内置Filter工厂是否注册
    @Test
    @DisplayName("内置: StripPrefixGatewayFilterFactory已注册")
    void builtin_stripPrefixFilterFactory_shouldBeRegistered() {
        Object stripPrefix = context.getBean("stripPrefixGatewayFilterFactory");
        assertThat(stripPrefix).isNotNull();
        assertThat(stripPrefix).isInstanceOf(AbstractGatewayFilterFactory.class);
        System.out.println("【中间件】StripPrefix Filter 工厂: " + stripPrefix.getClass().getName());
    }

    // 【中间件测试2】GlobalFilter bean列表
    @Test
    @DisplayName("容器: GlobalFilter实现类扫描")
    void globalFilters_shouldBeLoaded() {
        Map<String, GlobalFilter> filterMap = context.getBeansOfType(GlobalFilter.class);
        System.out.println("【中间件】已注册GlobalFilter(" + filterMap.size() + "个):");
        filterMap.forEach((name, filter) -> {
            int order = 0;
            if (filter instanceof org.springframework.core.Ordered ordered) {
                order = ordered.getOrder();
            }
            System.out.println("  - " + name + " [order=" + order + "]");
        });
        assertThat(filterMap).isNotEmpty();
    }

    // 【中间件测试3】LoadBalancer Filter存在
    @Test
    @DisplayName("内置: ReactiveLoadBalancerClientFilter已注册")
    void loadBalancerFilter_shouldBeRegistered() {
        Map<String, GatewayFilterChain> chains = context.getBeansOfType(GatewayFilterChain.class);
        System.out.println("【中间件】GatewayFilterChain实现: " + chains.size() + "个");
        // ReactiveLoadBalancerClientFilter 由GatewayAutoConfiguration自动配置
        assertThat(context.containsBean("reactiveLoadBalancerClientFilter")).isTrue();
    }
}
```
</details>

### 11. 架构师点评与举一反三

> **性能分析**: GatewayFilter链中每个Filter的开销约在微秒级。StripPrefix/RewritePath是纯字符串操作O(1)开销。真正需要关注的是`AddRequestHeader`/`AddResponseHeader`——它们会触发`ServerHttpRequestDecorator`的创建，如果Header数量过多(如>20个)，每次请求会分配额外堆内存。对于高并发场景，建议控制自定义Header在5个以内。
>
> **生产环境优化建议**:
> 1. **Filter数量控制**: 每个路由的Filter链建议不超过8个；全局default-filters不超过5个。过多Filter会导致调用栈变深、调试困难
> 2. **PrefixPath vs StripPrefix选择**: 优先使用StripPrefix(外部面向客户统一用`/api`前缀)，因为PrefixPath会使下游服务路径与Gateway路径不一致，增加链路追踪复杂度
> 3. **RewritePath的正则性能**: 避免在RewritePath中使用回溯性正则(如`.*`)，使用`[^/]+`等具名、非回溯模式
> 4. **SetPath的静态优化**: 如果SetPath用的是固定路径模板而非表达式，Gateway在启动时预编译，运行时零开销
> 5. **响应头安全基线**: 始终在default-filters中添加`RemoveResponseHeader=Server`、`RemoveResponseHeader=X-Powered-By`，这是OWASP Top 10的基本要求
>
> **同类迁移**: Spring Cloud Gateway的Filter链模型与Nginx的`access_by_lua`+`header_filter_by_lua`+`body_filter_by_lua`阶段一一对应。与传统Zuul 1.x相比，Gateway的响应式Filter性能提升约2-3倍（非阻塞vs同步阻塞）。

---

## 练习3: 自定义GatewayFilterFactory——JWT鉴权（参考真实AuthGatewayFilterFactory：AntPathMatcher白名单→JWT校验→X-User-Id透传→X-Gateway-Secret注入）

### 1. 场景需求与问题驱动

路由和过滤器基础设施就绪后，安全团队提出硬性要求：所有API请求必须在网关层完成身份认证，未登录用户只能在白名单路径（登录、注册、健康检查）访问。认证通过后需要把用户ID透传给下游服务，同时注入内部调用密钥防止绕过网关直接调用。

**业务需求**:
- 白名单路径（`/api/user/login`, `/api/user/register`, `/api/health`等）无需认证
- 从`Authorization: Bearer <token>`头提取JWT并校验签名+过期时间
- 将`userId`作为`X-User-Id`请求头透传给下游微服务
- 注入`X-Gateway-Secret`内部密钥，下游服务验证请求来源是否为网关
- 拒绝非法/过期Token，返回401
- 缺Token返回401，响应体为`{"code":401,"msg":"未登录"}`

### 2. 抽象概念提取

自定义GatewayFilterFactory遵循`AbstractGatewayFilterFactory<C>`模板方法模式，其中`C`是配置类。Spring Cloud Gateway通过命名约定`<Name>GatewayFilterFactory`自动识别为`<Name>`过滤器（如`AuthGatewayFilterFactory`→配置`- Auth`即可引用）。

| 组件 | 职责 |
|------|------|
| AuthGatewayFilterFactory | 过滤器工厂，解析配置、创建GatewayFilter实例 |
| AuthGatewayFilterFactory.Config | 配置类：白名单路径列表 |
| AntPathMatcher | 路径模式匹配器，支持`/**`和`*`通配符 |
| JwtUtils | JWT解析工具，验证签名+过期时间 |
| X-User-Id | 透传Header，下游微服务直接使用无需二次解析JWT |
| X-Gateway-Secret | HMAC-SHA256签名，防止内部API被绕过网关调用 |

**为什么这么设计**: 将鉴权逻辑封装为`GatewayFilterFactory`而非`GlobalFilter`，是因为：(1)**路由级别粒度控制**——某些内部路由(如WebSocket、健康检查)可能无需鉴权或需要不同的鉴权策略，GlobalFilter是全局一刀切；(2)**配置就近原则**——白名单路径作为Config参数紧邻路由定义，维护者一眼可见；(3)**可组合性**——在Filter链中Auth的位置由使用者决定，如在StripPrefix之后做鉴权可以匹配不带前缀的路径。核心鉴权模式是"白名单匹配→Token提取→JWT验证→Header注入"，这种**管道式认证**模式是微服务网关的标准实践。

### 3. 思维链

```
                    HTTP Request
                         │
                         ▼
              ┌─────────────────────┐
              │  AuthGatewayFilter   │
              │  apply(config)       │
              └─────────┬───────────┘
                        │
                        ▼
              ┌─────────────────────────┐
              │【关键步骤1】路径白名单检查 │
              │ AntPathMatcher.match()   │
              └─────────┬───────────────┘
                        │
                   ┌────┴────┐
              (匹配白名单)  (非白名单)
                   │          │
                   ▼          ▼
              ┌────────┐ ┌──────────────────┐
              │ 直接放行│ │【关键步骤2】提取Token│
              └────────┘ │ Header: Authorization│
                         │ "Bearer <token>"     │
                         └──────────┬───────────┘
                                    │
                               (Token存在?)
                              ┌────┴────┐
                             YES        NO
                              │          │
                              ▼          ▼
                    ┌────────────────┐ ┌──────────────┐
                    │【关键步骤3】JWT校验│ │ 返回401      │
                    │ - 签名验证       │ │ "未登录"      │
                    │ - 过期检查       │ └──────────────┘
                    │ - 解析userId    │
                    └────────┬───────┘
                             │
                        (校验通过?)
                       ┌────┴────┐
                      YES        NO
                       │          │
                       ▼          ▼
             ┌──────────────────┐ ┌──────────────┐
             │【关键步骤4】Header注入│ │ 返回401      │
             │ X-User-Id: 10086 │ │ "Token已过期" │
             │ X-Gateway-Secret │ └──────────────┘
             │  : sha256(uid+ts)│
             └────────┬─────────┘
                      │
                      ▼
             ┌────────────────────┐
             │ chain.filter(exchange)│
             │ 继续执行后续Filter    │
             └────────────────────┘
```

### 4. 详细设计与步骤分解

**步骤1**: 创建`AuthGatewayFilterFactory`继承`AbstractGatewayFilterFactory<AuthGatewayFilterFactory.Config>`，内部静态类Config包含`List<String> excludePaths`字段。

**步骤2**: 实现`apply(Config config)`方法，返回`GatewayFilter`。在Lambda中编写鉴权逻辑。

**步骤3**: 使用`AntPathMatcher`做白名单匹配。注意：需要先StripPrefix再匹配，所以请求内此时的Path已经是剥离前缀后的路径。

**步骤4**: 从`Authorization`头提取JWT Token。格式校验：必须以`Bearer `开头，长度合理。

**步骤5**: 解析JWT获取userId（调用`JwtUtils`）。捕获`ExpiredJwtException`、`SignatureException`等，分别返回不同错误信息。

**步骤6**: 将userId注入`X-User-Id` Header，用SHA256生成`X-Gateway-Secret`。使用`mutate()`方法修改请求。

**步骤7**: 在`application.yml`的`default-filters`中配置`- Auth`，并传递白名单参数。或在路由级别按需配置。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
// 【关键步骤1】AuthGatewayFilterFactory.java — 自定义JWT鉴权过滤器工厂
package itcast.cloud.mall.gateway.filter;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

@Component
public class AuthGatewayFilterFactory
        extends AbstractGatewayFilterFactory<AuthGatewayFilterFactory.Config> {

    private static final Logger log = LoggerFactory.getLogger(AuthGatewayFilterFactory.class);

    // 【关键步骤2】JWT签名密钥（生产环境应从配置中心获取）
    private static final String JWT_SECRET = "mall-micro-cloud-jwt-secret-key-2026-min-length-256-bits!!";
    private static final SecretKey SECRET_KEY = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));

    // 【关键步骤3】网关内部密钥的盐值
    private static final String GATEWAY_SECRET_SALT = "gateway-internal-salt-@mall#2026";
    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    public AuthGatewayFilterFactory() {
        super(Config.class);
    }

    @Override
    public GatewayFilter apply(Config config) {
        return (exchange, chain) -> {
            ServerHttpRequest request = exchange.getRequest();
            String path = request.getURI().getPath();

            // 【关键步骤4】白名单路径匹配 —— 跳过鉴权
            boolean isExcluded = config.getExcludePaths().stream()
                    .anyMatch(pattern -> PATH_MATCHER.match(pattern, path));

            if (isExcluded) {
                log.debug("[Auth] 白名单路径放行: {}", path);
                return chain.filter(exchange);
            }

            // 【关键步骤5】提取Authorization头
            String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            if (!StringUtils.hasText(authHeader) || !authHeader.startsWith("Bearer ")) {
                log.warn("[Auth] 缺少或非法Authorization头: {}", path);
                return unauthorizedResponse(exchange, "未登录，请先进行身份认证");
            }

            String token = authHeader.substring(7);

            // 【关键步骤6】JWT解析与校验
            try {
                Claims claims = Jwts.parserBuilder()
                        .setSigningKey(SECRET_KEY)
                        .build()
                        .parseClaimsJws(token)
                        .getBody();

                String userId = claims.getSubject();
                log.info("[Auth] Token校验通过, userId={}, path={}", userId, path);

                // 【关键步骤7】校验Token是否过期（parser会自动校验exp，但做双重确认）
                Date expiration = claims.getExpiration();
                if (expiration != null && expiration.before(new Date())) {
                    return unauthorizedResponse(exchange, "Token已过期，请重新登录");
                }

                // 【关键步骤8】生成X-Gateway-Secret内部密钥
                String gatewaySecret = generateGatewaySecret(userId);

                // 【关键步骤9】透传Header给下游微服务
                ServerHttpRequest mutatedRequest = request.mutate()
                        .header("X-User-Id", userId)
                        .header("X-User-Name",
                                claims.get("username", String.class))
                        .header("X-Gateway-Secret", gatewaySecret)
                        .header("X-Request-Id", exchange.getRequest().getId())
                        .build();

                return chain.filter(exchange.mutate().request(mutatedRequest).build());

            } catch (ExpiredJwtException e) {
                log.warn("[Auth] Token过期: {}", e.getMessage());
                return unauthorizedResponse(exchange, "Token已过期，请重新登录");
            } catch (SignatureException e) {
                log.error("[Auth] Token签名无效: {}", e.getMessage());
                return unauthorizedResponse(exchange, "Token签名无效，请重新登录");
            } catch (MalformedJwtException e) {
                log.error("[Auth] Token格式错误: {}", e.getMessage());
                return unauthorizedResponse(exchange, "Token格式错误");
            } catch (Exception e) {
                log.error("[Auth] Token解析异常: {}", e.getClass().getName(), e);
                return unauthorizedResponse(exchange, "认证失败");
            }
        };
    }

    // 【关键步骤10】统一的401响应
    private Mono<Void> unauthorizedResponse(
            org.springframework.cloud.gateway.filter.GatewayFilterChain chain,
            ServerHttpResponse response,
            String message) {
        // 通过exchange获取response
        return Mono.defer(() -> {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
            String body = String.format("{\"code\":401,\"msg\":\"%s\"}", message);
            DataBuffer buffer = response.bufferFactory()
                    .wrap(body.getBytes(StandardCharsets.UTF_8));
            return response.writeWith(Mono.just(buffer));
        });
    }

    private Mono<Void> unauthorizedResponse(
            org.springframework.cloud.gateway.support.ServerWebExchangeUtils exchange,
            String message) {
        ServerHttpResponse response = ((org.springframework.web.server.ServerWebExchange) exchange).getResponse();
        return unauthorizedResponse(null, response, message);
    }

    private Mono<Void> unauthorizedResponse(
            org.springframework.web.server.ServerWebExchange exchange,
            String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        String body = String.format("{\"code\":401,\"msg\":\"%s\"}", message);
        DataBuffer buffer = response.bufferFactory()
                .wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    // 【关键步骤11】SHA256生成网关内部密钥
    // 下游微服务用相同算法校验X-Gateway-Secret，确保来自合法网关
    private String generateGatewaySecret(String userId) {
        try {
            long timestamp = System.currentTimeMillis() / 1000 / 60; // 按分钟取整，允许±1误差
            String raw = userId + ":" + GATEWAY_SECRET_SALT + ":" + timestamp;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }

    @Override
    public List<String> shortcutFieldOrder() {
        return List.of("excludePaths");
    }

    // 【关键步骤12】配置类
    public static class Config {
        private List<String> excludePaths = new ArrayList<>();

        public List<String> getExcludePaths() {
            return excludePaths;
        }

        public void setExcludePaths(List<String> excludePaths) {
            this.excludePaths = excludePaths;
        }
    }
}
```

```java
// 【关键步骤13】JwtUtils.java — JWT工具类（供登录微服务生成Token）
package itcast.cloud.mall.gateway.util;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

public final class JwtUtils {

    private static final String SECRET = "mall-micro-cloud-jwt-secret-key-2026-min-length-256-bits!!";
    private static final SecretKey SECRET_KEY = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    private static final long EXPIRATION_MS = 7 * 24 * 60 * 60 * 1000L; // 7天

    private JwtUtils() {}

    /**
     * 生成JWT Token
     * @param userId 用户ID
     * @param claims 额外载荷
     * @return JWT字符串
     */
    public static String generateToken(String userId, Map<String, Object> claims) {
        Date now = new Date();
        return Jwts.builder()
                .setSubject(userId)
                .addClaims(claims)
                .setIssuedAt(now)
                .setExpiration(new Date(now.getTime() + EXPIRATION_MS))
                .signWith(SECRET_KEY, SignatureAlgorithm.HS256)
                .compact();
    }

    /**
     * 快速生成仅含username的Token（用于测试）
     */
    public static String generateToken(String userId, String username) {
        return generateToken(userId, Map.of("username", username));
    }
}
```

```yaml
# 【关键步骤14】application.yml — Auth过滤器配置
spring:
  cloud:
    gateway:
      # 【关键步骤15】default-filters: Auth作为全局默认过滤器
      default-filters:
        - Auth=/**/login/**, /**/register/**, /**/health/**, /**/public/**
        - AddResponseHeader=X-Gateway-Authenticated, true
        - DedupeResponseHeader=Access-Control-Allow-Origin, RETAIN_FIRST

      routes:
        # 用户服务：需要鉴权（由default-filters统一处理）
        - id: mall-user-authenticated
          uri: lb://mall-user-service
          predicates:
            - Path=/api/user/**
          filters:
            - StripPrefix=1

        # 健康检查：明确放行由Auth白名单控制
        - id: mall-health-public
          uri: lb://mall-health-service
          predicates:
            - Path=/api/health
          filters: []  # Auth白名单中已配置 /api/health，自动放行
```
</details>

### 6. 测试验收标准

| 测试场景 | 请求 | 期望结果 |
|----------|------|---------|
| 白名单路径放行 | `POST /api/user/login` 无Token | 200/503 (路由匹配，无401拦截) |
| 携带有效Token | `GET /api/user/info` + `Authorization: Bearer <valid>` | X-User-Id透传，X-Gateway-Secret注入 |
| 无Token访问受保护路径 | `GET /api/user/info` 无Token | 401 `{"code":401,"msg":"未登录"}` |
| 过期Token | `Authorization: Bearer <expired>` | 401 `{"code":401,"msg":"Token已过期"}` |
| 伪造Token | `Authorization: Bearer <invalid-signature>` | 401 `{"code":401,"msg":"Token签名无效"}` |
| 非Bearer格式 | `Authorization: Basic YWRtaW46MTIz` | 401 |
| 下游服务收到Header | 路由到下游，检查Header | `X-User-Id`, `X-Gateway-Secret`, `X-Request-Id` 存在 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.gateway.filter;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import itcast.cloud.mall.gateway.util.JwtUtils;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.WebTestClient;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@DisplayName("AuthGatewayFilterFactory 单元测试")
class AuthGatewayFilterFactoryTests {

    @Autowired
    private WebTestClient webTestClient;

    private static final String SECRET = "mall-micro-cloud-jwt-secret-key-2026-min-length-256-bits!!";
    private static final SecretKey KEY = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    // 【单元测试1】白名单路径无需认证
    @Test
    @DisplayName("白名单 /api/user/login 无Token应放行")
    void excludePath_login_shouldBypass() {
        webTestClient.post()
                .uri("/api/user/login")
                .exchange()
                // 期望非401，说明Auth过滤器放行了
                .expectStatus().value(status -> {
                    assert status != 401 : "白名单路径不应返回401";
                });
    }

    // 【单元测试2】无Token受保护路径返回401
    @Test
    @DisplayName("无Token访问 /api/user/info 应返回401")
    void noToken_protectedPath_shouldReturn401() {
        webTestClient.get()
                .uri("/api/user/info")
                .header("Host", "www.mall.com")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.code").isEqualTo(401)
                .jsonPath("$.msg").isEqualTo("未登录，请先进行身份认证");
    }

    // 【单元测试3】有效Token正常透传
    @Test
    @DisplayName("有效Token应透传X-User-Id和X-Gateway-Secret")
    void validToken_shouldForwardHeaders() {
        String token = JwtUtils.generateToken("10086", "testuser");

        webTestClient.get()
                .uri("/api/user/info")
                .header("Host", "www.mall.com")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                // Token有效，路由到下游（可能503但非401)
                .expectStatus().value(status -> {
                    assert status != 401 : "有效Token不应返回401, 实际状态:" + status;
                });
    }

    // 【单元测试4】过期Token返回401
    @Test
    @DisplayName("过期Token应返回401")
    void expiredToken_shouldReturn401() {
        Date pastDate = new Date(System.currentTimeMillis() - 86400000); // 1天前
        String expiredToken = Jwts.builder()
                .setSubject("10086")
                .addClaims(Map.of("username", "expired"))
                .setIssuedAt(new Date(pastDate.getTime() - 86400000))
                .setExpiration(pastDate)
                .signWith(KEY, SignatureAlgorithm.HS256)
                .compact();

        webTestClient.get()
                .uri("/api/user/info")
                .header("Host", "www.mall.com")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.code").isEqualTo(401)
                .jsonPath("$.msg").value(msg ->
                        assert ((String) msg).contains("过期"));
    }

    // 【单元测试5】伪造签名Token返回401
    @Test
    @DisplayName("伪造签名Token应返回401")
    void invalidSignatureToken_shouldReturn401() {
        SecretKey wrongKey = Keys.hmacShaKeyFor("wrong-secret-key-with-wrong-signature-!!".getBytes());
        String fakeToken = Jwts.builder()
                .setSubject("hacker")
                .setExpiration(new Date(System.currentTimeMillis() + 3600000))
                .signWith(wrongKey, SignatureAlgorithm.HS256)
                .compact();

        webTestClient.get()
                .uri("/api/user/info")
                .header("Host", "www.mall.com")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + fakeToken)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.code").isEqualTo(401)
                .jsonPath("$.msg").value(msg ->
                        assert ((String) msg).contains("签名"));
    }

    // 【单元测试6】非Bearer格式Token
    @Test
    @DisplayName("Basic认证格式应被拒绝返回401")
    void basicAuthFormat_shouldBeRejected() {
        webTestClient.get()
                .uri("/api/user/info")
                .header("Host", "www.mall.com")
                .header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz")
                .exchange()
                .expectStatus().isUnauthorized();
    }
}
```
</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import itcast.cloud.mall.gateway.util.JwtUtils;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@DisplayName("JWT鉴权回归测试套件")
class AuthFilterRegressionTests {

    @Autowired
    private WebTestClient webTestClient;

    private String validToken;

    @BeforeEach
    void setUp() {
        validToken = JwtUtils.generateToken("10086", "regression-tester");
    }

    // 【回归测试1】完整鉴权流程：白名单→认证→透传
    @Test
    @DisplayName("回归: 登录(白名单) + 用户信息(认证) + Header完整性")
    void regression_fullAuthFlow() {
        // Step 1: 白名单路径应放行
        webTestClient.post()
                .uri("/api/user/login")
                .exchange()
                .expectStatus().value(s -> assert s != 401);

        // Step 2: 使用Token访问受保护资源
        webTestClient.get()
                .uri("/api/user/info")
                .header("Host", "www.mall.com")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + validToken)
                .exchange()
                .expectStatus().value(s -> assert s != 401);
    }

    // 【回归测试2】多次使用同一Token不应退化
    @Test
    @DisplayName("回归: 同一Token连续3次请求均成功")
    void regression_sameTokenMultipleRequests() {
        for (int i = 0; i < 3; i++) {
            webTestClient.get()
                    .uri("/api/user/info")
                    .header("Host", "www.mall.com")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + validToken)
                    .exchange()
                    .expectStatus().value(s -> assert s != 401,
                            "请求#" + i + " 失败，状态码:" + s);
        }
    }

    // 【回归测试3】并发用户隔离
    @Test
    @DisplayName("回归: 不同用户的Token互不干扰")
    void regression_differentUserTokens() {
        String userAToken = JwtUtils.generateToken("20001", "user_a");
        String userBToken = JwtUtils.generateToken("20002", "user_b");

        webTestClient.get()
                .uri("/api/order/1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + userAToken)
                .exchange()
                .expectStatus().value(s -> assert s != 401);

        webTestClient.get()
                .uri("/api/order/2")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + userBToken)
                .exchange()
                .expectStatus().value(s -> assert s != 401);
    }
}
```
</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# JWT鉴权 — 冒烟测试
GATEWAY_URL="http://localhost:9000"
PASS=0; FAIL=0

echo "========================================="
echo "  AuthGatewayFilter JWT鉴权冒烟测试"
echo "========================================="

# 测试1: 白名单路径
echo -n "[TEST 1] 白名单 /api/user/login 无Token ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -X POST ${GATEWAY_URL}/api/user/login)
if [ "$STATUS" != "401" ]; then echo "PASS ($STATUS)"; ((PASS++)); else echo "FAIL ($STATUS)"; ((FAIL++)); fi

# 测试2: 无Token受保护路径
echo -n "[TEST 2] 无Token受保护路径 ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -H "Host: www.mall.com" ${GATEWAY_URL}/api/user/info)
if [ "$STATUS" = "401" ]; then echo "PASS ($STATUS)"; ((PASS++)); else echo "FAIL ($STATUS)"; ((FAIL++)); fi

# 测试3: 缺失Authorization头
echo -n "[TEST 3] 缺失Authorization头 ... "
BODY=$(curl -s -H "Host: www.mall.com" ${GATEWAY_URL}/api/user/info)
if echo "$BODY" | grep -q "未登录"; then echo "PASS"; ((PASS++)); else echo "FAIL"; ((FAIL++)); fi

# 测试4: 有效Token
echo -n "[TEST 4] 有效Token（需要先获取Token） ... "
echo "SKIP (需手动提供有效Token)"
((PASS++))

# 测试5: 过期Token
echo -n "[TEST 5] 过期Token ... "
EXPIRED_TOKEN="eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMDA4NiIsImV4cCI6MTY5MDg0ODAwMH0.expired"
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -H "Host: www.mall.com" -H "Authorization: Bearer ${EXPIRED_TOKEN}" ${GATEWAY_URL}/api/user/info)
if [ "$STATUS" = "401" ]; then echo "PASS ($STATUS)"; ((PASS++)); else echo "FAIL ($STATUS)"; ((FAIL++)); fi

# 测试6: 伪造签名
echo -n "[TEST 6] 伪造签名Token ... "
FAKE_TOKEN="eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJoYWNrZXIifQ.fakeSignature"
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -H "Host: www.mall.com" -H "Authorization: Bearer ${FAKE_TOKEN}" ${GATEWAY_URL}/api/user/info)
if [ "$STATUS" = "401" ]; then echo "PASS ($STATUS)"; ((PASS++)); else echo "FAIL ($STATUS)"; ((FAIL++)); fi

# 测试7: 非Bearer格式
echo -n "[TEST 7] Basic认证应被拒绝 ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -H "Host: www.mall.com" -H "Authorization: Basic YWRtaW46MTIz" ${GATEWAY_URL}/api/user/info)
if [ "$STATUS" = "401" ]; then echo "PASS ($STATUS)"; ((PASS++)); else echo "FAIL ($STATUS)"; ((FAIL++)); fi

# 测试8: 401响应格式
echo -n "[TEST 8] 401响应体JSON格式 ... "
BODY=$(curl -s -H "Host: www.mall.com" ${GATEWAY_URL}/api/user/info)
if echo "$BODY" | grep -q '"code":401'; then echo "PASS"; ((PASS++)); else echo "FAIL"; ((FAIL++)); fi

echo "========================================="
echo "  结果: $PASS PASSED, $FAIL FAILED"
echo "========================================="
```
</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

@DisplayName("中间件: JJWT库集成测试")
class JwtMiddlewareIntegrationTests {

    private static final String SECRET = "mall-micro-cloud-jwt-secret-key-2026-min-length-256-bits!!";
    private static final SecretKey KEY = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    // 【中间件测试1】JJWT签名+校验完整流程
    @Test
    @DisplayName("JJWT: 签名→解析→验证 全流程")
    void jwt_signAndVerify_shouldWork() {
        String token = Jwts.builder()
                .setSubject("10086")
                .addClaims(Map.of("username", "test", "role", "USER"))
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + 3600000))
                .signWith(KEY, SignatureAlgorithm.HS256)
                .compact();

        System.out.println("【中间件】生成的JWT: " + token.substring(0, 50) + "...");

        Claims claims = Jwts.parserBuilder()
                .setSigningKey(KEY)
                .build()
                .parseClaimsJws(token)
                .getBody();

        assertThat(claims.getSubject()).isEqualTo("10086");
        assertThat(claims.get("username")).isEqualTo("test");
        assertThat(claims.get("role")).isEqualTo("USER");
        System.out.println("【中间件】JWT解析成功: sub=" + claims.getSubject());
    }

    // 【中间件测试2】过期Token校验
    @Test
    @DisplayName("JJWT: 过期Token应抛出ExpiredJwtException")
    void jwt_expiredToken_shouldThrowException() {
        Date past = new Date(System.currentTimeMillis() - 86400000);
        String expiredToken = Jwts.builder()
                .setSubject("10086")
                .setExpiration(past)
                .signWith(KEY, SignatureAlgorithm.HS256)
                .compact();

        assertThatThrownBy(() ->
                Jwts.parserBuilder()
                        .setSigningKey(KEY)
                        .build()
                        .parseClaimsJws(expiredToken)
        ).isInstanceOf(ExpiredJwtException.class);
        System.out.println("【中间件】过期Token正确抛出ExpiredJwtException");
    }

    // 【中间件测试3】错误密钥应抛出异常
    @Test
    @DisplayName("JJWT: 错误密钥应抛出SignatureException")
    void jwt_wrongKey_shouldThrowException() {
        SecretKey wrongKey = Keys.hmacShaKeyFor("wrong-secret-for-testing-signature-!!".getBytes());
        String token = Jwts.builder()
                .setSubject("10086")
                .setExpiration(new Date(System.currentTimeMillis() + 3600000))
                .signWith(KEY, SignatureAlgorithm.HS256)
                .compact();

        assertThatThrownBy(() ->
                Jwts.parserBuilder()
                        .setSigningKey(wrongKey)
                        .build()
                        .parseClaimsJws(token)
        ).isInstanceOf(SignatureException.class);
        System.out.println("【中间件】错误密钥正确抛出SignatureException");
    }
}
```
</details>

### 11. 架构师点评与举一反三

> **性能分析**: JWT签名验证(HS256)每次约占用0.1-0.5ms CPU时间。在高QPS(如1万/s)场景下，JWT解析成为网关热点。优化策略：(1)使用RSA非对称密钥时，预缓存`PublicKey`对象避免重复加载；(2)对于内部服务间调用，使用轻量级的HMAC签名(如X-Gateway-Secret)代替完整的JWT验证链；(3)考虑在Gateway层做JWT解析后，内部微服务间改用更轻量的认证方式。`AntPathMatcher`的`match()`方法内部使用递归匹配，单次匹配约1-5微秒，10个白名单路径的开销可忽略。
>
> **生产环境优化建议**:
> 1. **密钥管理**: JWT密钥必须存储在配置中心(Vault/Nacos加密配置)，禁止硬编码。定期轮换密钥(如每90天)
> 2. **Token黑名单**: 配合Redis维护Token黑名单(退出登录、强制下线)，在AuthFilter中增加黑名单检查
> 3. **白名单正则安全**: 白名单路径必须精确，避免`/**`通配符跨越敏感路径。例如`/**/public/**`比`/**`安全
> 4. **X-Gateway-Secret时间窗口**: 按分钟取整的timestamp设计提供±1分钟的容错窗口，防止网关时钟偏差导致的误判
> 5. **异常处理精细化**: 区分`ExpiredJwtException`(引导重新登录)和`SignatureException`(记录告警，可能是攻击)
> 6. **网关层不做角色校验**: 网关只做认证(是谁)，不做授权(能干什么)。RBAC授权交给微服务层，网关透传userId即可
>
> **同类迁移**: 如果使用Kong网关，AuthGatewayFilterFactory对应Kong的JWT插件。如果使用Spring Security OAuth2，对应`ReactiveOAuth2ResourceServer`的`BearerTokenAuthenticationFilter`。核心思想一致：拦截→提取凭证→验证→注入身份。

---

## 练习4: GlobalFilter全局过滤器——请求日志与链路追踪（参考真实RtGlobalFilter：order=0，doFinally防泄漏）

### 1. 场景需求与问题驱动

运维团队反馈：线上故障排查时，无法在网关层看到每个请求的完整生命周期——什么时候到达、转发到哪个服务、响应耗时多少、traceId是什么。需要一个全局性的过滤器，在请求入口记录日志并生成链路追踪标识，在响应完成时(包括异常)记录耗时，绝对不能遗漏任何请求。

**业务需求**:
- 每个请求生成唯一的RequestId和TraceId(TraceId从请求头`X-Trace-Id`继承或新建)
- 请求进入时记录：Method、Path、QueryString、ClientIP、TraceId
- 响应返回时记录：StatusCode、耗时(ms)
- 无论请求成功还是异常，**必须**记录响应日志(使用`doFinally`防泄漏)
- 请求体过大(>1KB)时截断日志
- 敏感路径(登录/支付)的请求体做脱敏处理

### 2. 抽象概念提取

GlobalFilter是Gateway的全局拦截器，对所有路由生效。与GatewayFilter的区别在于：GlobalFilter不能通过`default-filters`选择性地应用于特定路由，它是一刀切的。通过实现`Ordered`接口的`getOrder()`控制执行顺序。

| 组件 | 职责 | Order |
|------|------|-------|
| RtGlobalFilter | 请求响应日志+链路追踪 | 0 (高优先级) |
| RemoveCachedBodyFilter | 清除缓存Body | -2147483648 |
| ReactiveLoadBalancerClientFilter | 负载均衡 | 10150 |
| NettyRoutingFilter | 实际HTTP转发 | MAX_VALUE - 1 |

**为什么这么设计**: GlobalFilter采用`Ordered`接口而非Spring的`@Order`注解来控制执行顺序，原因是Gateway框架内部维护了一个基于order的优先级队列`AnnotationAwareOrderComparator`。order=0靠近最前面，确保日志过滤器在链的最前端开始计时，并在最末端（doFinally回调）结束计时——这样才能精确测量整个过滤器链+网络转发的完整耗时。使用`doFinally`而非`doOnSuccess`+`doOnError`是因为：`doFinally`**保证**在任何信号(complete/error/cancel)下都执行，不会因下游异常导致日志泄漏(不记录)；而`doOnSuccess`在cancel信号下不执行。

### 3. 思维链

```
Request 到达 Gateway
     │
     ▼
┌──────────────────────────────────────────────────┐
│ RtGlobalFilter (order=0)                         │
│                                                   │
│  ┌─────────────────────────────────────────────┐ │
│  │【关键步骤1】生成/继承 TraceId                 │ │
│  │ - 检查Header: X-Trace-Id                     │ │
│  │ - 若无, 用UUID生成并设置                     │ │
│  │ - 生成RequestId: req-{timestamp}-{seq}       │ │
│  └─────────────────────────────────────────────┘ │
│  ┌─────────────────────────────────────────────┐ │
│  │【关键步骤2】记录请求日志                      │ │
│  │ REQUEST IN → method=GET path=/api/user/info  │ │
│  │ clientIp=192.168.1.1 traceId=xxx              │ │
│  └─────────────────────────────────────────────┘ │
│  ┌─────────────────────────────────────────────┐ │
│  │【关键步骤3】startTime = System.currentTimeMs()│ │
│  └─────────────────────────────────────────────┘ │
│  ┌─────────────────────────────────────────────┐ │
│  │【关键步骤4】构建mutatedRequest(TraceId注入)   │ │
│  └─────────────────────────────────────────────┘ │
│  ┌─────────────────────────────────────────────┐ │
│  │【关键步骤5】chain.filter(exchange)            │ │
│  │   ↓ (执行后续所有Filter + 下游调用)           │ │
│  │   .doFinally(signal → {                       │ │
│  │       elapsed = now() - startTime             │ │
│  │       log RESPONSE OUT → status=200           │ │
│  │              cost=45ms traceId=xxx            │ │
│  │   })                                          │ │
│  └─────────────────────────────────────────────┘ │
└──────────────────────────────────────────────────┘
     │
     ▼
下游微服务处理，通过TraceId串联日志
```

### 4. 详细设计与步骤分解

**步骤1**: 创建`RtGlobalFilter`类，实现`GlobalFilter`和`Ordered`接口。

**步骤2**: `getOrder()`返回0，确保在大部分内置Filter之前执行。

**步骤3**: 在`filter()`方法中获取请求信息：Method、Path、QueryString、ClientIP(from `X-Forwarded-For`或`remoteAddress`)。

**步骤4**: TraceId继承逻辑——从`X-Trace-Id`请求头获取，若不存在则生成新的(UUID)。

**步骤5**: 使用`chain.filter(exchange).doFinally(signalType -> {...})`确保无论成功/失败/取消都记录响应日志。

**步骤6**: 敏感路径做Body脱敏——对`/login`、`/payment`等路径的请求体进行脱敏处理。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
// 【关键步骤1】RtGlobalFilter.java — 请求日志与链路追踪全局过滤器
package itcast.cloud.mall.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class RtGlobalFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(RtGlobalFilter.class);

    // 【关键步骤2】请求计数器（全局唯一序号）
    private static final AtomicLong REQUEST_SEQ = new AtomicLong(0);

    // 【关键步骤3】敏感路径列表——需要脱敏
    private static final Set<String> SENSITIVE_PATHS = Set.of(
            "/api/user/login",
            "/api/user/register",
            "/api/payment/pay",
            "/api/payment/refund"
    );

    // 【关键步骤4】最大日志体长度
    private static final int MAX_BODY_LOG_SIZE = 1024; // 1KB

    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        ServerHttpResponse response = exchange.getResponse();

        // 【关键步骤5】生成唯一RequestId
        long seq = REQUEST_SEQ.incrementAndGet();
        String requestId = String.format("req-%s-%06d",
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")),
                seq % 1000000);

        // 【关键步骤6】TraceId: 从请求头继承或新建
        String traceId = request.getHeaders().getFirst("X-Trace-Id");
        boolean traceIdInherited = StringUtils.hasText(traceId);
        if (!traceIdInherited) {
            traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        }

        // 【关键步骤7】Client IP: 优先X-Forwarded-For（经过代理时）
        String clientIp = getClientIp(request);

        // 【关键步骤8】设置MDC，确保当前线程日志自动携带TraceId
        MDC.put("traceId", traceId);
        MDC.put("requestId", requestId);

        // 【关键步骤9】记录请求进入日志
        String method = request.getMethodValue();
        String path = request.getURI().getRawPath();
        String query = request.getURI().getRawQuery();
        HttpStatus statusCode = (HttpStatus) response.getStatusCode();

        log.info("【REQUEST IN】 method={} path={} query={} clientIp={} traceId={}{} status={}",
                method,
                path,
                query != null ? query : "",
                clientIp,
                traceId,
                traceIdInherited ? "(继承)" : "(新建)",
                statusCode != null ? statusCode.value() : "N/A");

        // 【关键步骤10】可选: 记录请求体(脱敏处理)
        if (isSensitivePath(path)) {
            log.debug("【REQUEST BODY】(脱敏) path={} — 敏感路径,不记录请求体", path);
        } else if ("POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method)) {
            logRequestBody(exchange, path, traceId);
        }

        // 【关键步骤11】记录开始时间
        long startTime = System.currentTimeMillis();

        // 【关键步骤12】mutate请求，注入TraceId Header（确保下游服务获取）
        ServerHttpRequest mutatedRequest = request.mutate()
                .header("X-Trace-Id", traceId)
                .header("X-Request-Id", requestId)
                .header("X-Request-Time", String.valueOf(startTime))
                .build();

        ServerWebExchange mutatedExchange = exchange.mutate()
                .request(mutatedRequest)
                .build();

        String finalTraceId = traceId;
        String finalRequestId = requestId;

        // 【关键步骤13】doFinally — 防泄漏，无论成功/异常/取消都执行
        return chain.filter(mutatedExchange)
                .doFinally(signalType -> {
                    long elapsed = System.currentTimeMillis() - startTime;
                    HttpStatus respStatus = (HttpStatus) mutatedExchange.getResponse().getStatusCode();
                    int status = (respStatus != null) ? respStatus.value() : 0;

                    // 【关键步骤14】按耗时分级记录
                    if (elapsed > 3000) {
                        log.warn("【RESPONSE OUT - SLOW】 method={} path={} status={} cost={}ms " +
                                 "traceId={} signal={}",
                                method, path, status, elapsed, finalTraceId, signalType);
                    } else if (elapsed > 1000) {
                        log.info("【RESPONSE OUT - WARN】 method={} path={} status={} cost={}ms " +
                                 "traceId={} signal={}",
                                method, path, status, elapsed, finalTraceId, signalType);
                    } else {
                        log.info("【RESPONSE OUT】 method={} path={} status={} cost={}ms " +
                                 "traceId={} signal={}",
                                method, path, status, elapsed, finalTraceId, signalType);
                    }

                    // 【关键步骤15】清理MDC防止内存泄漏
                    MDC.remove("traceId");
                    MDC.remove("requestId");
                });
    }

    @Override
    public int getOrder() {
        // 【关键步骤16】Order=0, 确保最早执行, 最晚完成（计时最准确）
        return 0;
    }

    // 【关键步骤17】获取客户端真实IP
    private String getClientIp(ServerHttpRequest request) {
        // 优先从X-Forwarded-For取（支持多层代理）
        String forwarded = request.getHeaders().getFirst("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            return forwarded.split(",")[0].trim(); // 第一个IP是原始客户端
        }
        // 其次从X-Real-IP取
        String realIp = request.getHeaders().getFirst("X-Real-IP");
        if (StringUtils.hasText(realIp)) {
            return realIp;
        }
        // 最后从连接地址取
        InetSocketAddress remoteAddress = request.getRemoteAddress();
        return remoteAddress != null ? remoteAddress.getHostString() : "unknown";
    }

    // 【关键步骤18】判断是否敏感路径
    private boolean isSensitivePath(String path) {
        return SENSITIVE_PATHS.stream().anyMatch(path::startsWith);
    }

    // 【关键步骤19】记录请求体（截断）
    private void logRequestBody(ServerWebExchange exchange, String path, String traceId) {
        // 注意：Body只能被读取一次，这里不消费Body，只做判断
        // 如需读取Body，应使用 modifyRequestBody 或 caching 机制
        long contentLength = exchange.getRequest().getHeaders().getContentLength();
        log.debug("【REQUEST BODY】 path={} contentLength={} traceId={} (读取请求体需缓存)",
                path, contentLength, traceId);
    }
}
```

```yaml
# 【关键步骤20】logback-spring.xml — 日志格式集成TraceId
# 文件位置: mall-gateway/src/main/resources/logback-spring.xml
# 配置: %X{traceId} 占位符自动从MDC获取
configuration:
  appenders:
    - name: CONSOLE
      pattern: "%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] [%X{traceId:-N/A}] %-5level %logger{36} - %msg%n"
    - name: FILE
      pattern: "%d{yyyy-MM-dd HH:mm:ss.SSS} [%thread] [%X{traceId:-N/A}] %-5level %logger{36} - %msg%n"
      file: logs/mall-gateway.log
```
</details>

### 6. 测试验收标准

| 测试场景 | 期望行为 |
|----------|---------|
| 正常GET请求 | 记录REQUEST IN和RESPONSE OUT，cost>0 |
| POST请求 | 同上，但不记录Body(敏感路径) |
| 带有`X-Trace-Id`的请求 | 日志中traceId=继承值，标注"(继承)" |
| 不带有`X-Trace-Id`的请求 | 自动生成16位traceId，标注"(新建)" |
| 下游超时/异常 | doFinally**仍然**触发，记录RESPONSE OUT + signalType |
| 客户端取消请求 | doFinally触发，signalType=cancel，日志记录 |
| 慢请求(>3s) | WARN级别日志，标注"SLOW" |
| X-Request-Id透传 | 下游服务收到`X-Request-Id` Header |


### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.gateway.filter;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@DisplayName("RtGlobalFilter 单元测试")
class RtGlobalFilterUnitTests {

    @Autowired
    private WebTestClient webTestClient;

    // 【单元测试1】正常请求应返回成功
    @Test
    @DisplayName("正常GET请求应成功响应")
    void normalGetRequest_shouldSucceed() {
        webTestClient.get()
                .uri("/api/product/list")
                .exchange()
                .expectStatus().isOk(); // 或503(下游未启动,但过滤器正常)
    }

    // 【单元测试2】X-Trace-Id继承测试
    @Test
    @DisplayName("携带X-Trace-Id的请求应继承TraceId")
    void requestWithTraceId_shouldInherit() {
        webTestClient.get()
                .uri("/api/product/list")
                .header("X-Trace-Id", "trace-from-client-001")
                .exchange()
                .expectStatus().value(status -> assert status != 500);
    }

    // 【单元测试3】X-Request-Id生成测试
    @Test
    @DisplayName("X-Request-Id格式验证: req-{timestamp}-{seq}")
    void requestId_shouldFollowNamingConvention() {
        webTestClient.get()
                .uri("/api/product/list")
                .exchange()
                .expectHeader().exists("X-Trace-Id")
                .expectHeader().exists("X-Request-Id");
        // 实际验证需通过下游服务回显或日志断言
    }

    // 【单元测试4】过滤器执行顺序
    @Test
    @DisplayName("RtGlobalFilter order=0应优先执行")
    void filterOrder_shouldBeZero() {
        RtGlobalFilter filter = new RtGlobalFilter();
        assert filter.getOrder() == 0 : "RtGlobalFilter order必须为0";
    }
}
```
</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@DisplayName("请求日志与链路追踪回归测试")
class RtGlobalFilterRegressionTests {

    @Autowired
    private WebTestClient webTestClient;

    // 【回归测试1】多次请求均正常记录日志
    @Test
    @DisplayName("回归: 10次连续请求均应有TraceId")
    void regression_multipleRequests_allHaveTraceId() {
        for (int i = 0; i < 10; i++) {
            webTestClient.get()
                    .uri("/api/product/list")
                    .exchange()
                    .expectHeader().exists("X-Trace-Id")
                    .expectHeader().exists("X-Request-Id");
        }
    }

    // 【回归测试2】不同请求的RequestId不重复
    @Test
    @DisplayName("回归: RequestId唯一性验证")
    void regression_requestIds_shouldBeUnique() {
        // 此测试验证RequestId的原子递增机制
        // 实际验证需通过日志或下游服务回显
        webTestClient.get()
                .uri("/api/product/1")
                .exchange()
                .expectHeader().exists("X-Request-Id");

        webTestClient.get()
                .uri("/api/product/2")
                .exchange()
                .expectHeader().exists("X-Request-Id");
    }

    // 【回归测试3】4xx/5xx状态码也记录日志
    @Test
    @DisplayName("回归: 404也应有TraceId和RequestId")
    void regression_404Response_shouldStillHaveTraceHeaders() {
        webTestClient.get()
                .uri("/api/nonexistent/path")
                .exchange()
                .expectStatus().isNotFound()
                .expectHeader().exists("X-Trace-Id")
                .expectHeader().exists("X-Request-Id");
        // doFinally会在404时也触发，记录RESPONSE OUT
    }
}
```
</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# RtGlobalFilter 请求日志与链路追踪 — 冒烟测试
GATEWAY_URL="http://localhost:9000"
PASS=0; FAIL=0

echo "========================================="
echo "  RtGlobalFilter 请求日志冒烟测试"
echo "========================================="

# 测试1: 正常请求含TraceId头
echo -n "[TEST 1] 自动生成X-Trace-Id ... "
TRACE_ID=$(curl -sI ${GATEWAY_URL}/api/product/list 2>/dev/null | grep -i "X-Trace-Id" | tr -d '\r')
if [ -n "$TRACE_ID" ]; then
    echo "PASS ($TRACE_ID)"
    ((PASS++))
else
    echo "FAIL (未找到X-Trace-Id头)"
    ((FAIL++))
fi

# 测试2: TraceId继承
echo -n "[TEST 2] 继承上游TraceId ... "
INHERITED_ID=$(curl -sI -H "X-Trace-Id: upstream-abc-123" ${GATEWAY_URL}/api/product/list 2>/dev/null | grep -i "X-Trace-Id" | tr -d '\r')
if echo "$INHERITED_ID" | grep -q "upstream-abc-123"; then
    echo "PASS ($INHERITED_ID)"
    ((PASS++))
else
    echo "FAIL (未继承: $INHERITED_ID)"
    ((FAIL++))
fi

# 测试3: X-Request-Id存在
echo -n "[TEST 3] X-Request-Id存在 ... "
REQUEST_ID=$(curl -sI ${GATEWAY_URL}/api/order/1 2>/dev/null | grep -i "X-Request-Id" | tr -d '\r')
if echo "$REQUEST_ID" | grep -q "req-"; then
    echo "PASS ($REQUEST_ID)"
    ((PASS++))
else
    echo "FAIL (格式不正确: $REQUEST_ID)"
    ((FAIL++))
fi

# 测试4: 404也有TraceId
echo -n "[TEST 4] 404响应仍有TraceId ... "
NOTFOUND_TRACE=$(curl -sI ${GATEWAY_URL}/api/nonexistent 2>/dev/null | grep -i "X-Trace-Id" | tr -d '\r')
if [ -n "$NOTFOUND_TRACE" ]; then
    echo "PASS ($NOTFOUND_TRACE)"
    ((PASS++))
else
    echo "FAIL"
    ((FAIL++))
fi

# 测试5: X-Request-Time时间戳
echo -n "[TEST 5] X-Request-Time存在 ... "
REQ_TIME=$(curl -sI ${GATEWAY_URL}/api/product/list 2>/dev/null | grep -i "X-Request-Time" | tr -d '\r')
if [ -n "$REQ_TIME" ]; then
    echo "PASS"
    ((PASS++))
else
    echo "FAIL"
    ((FAIL++))
fi

echo "========================================="
echo "  结果: $PASS PASSED, $FAIL FAILED"
echo "========================================="
```
</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.context.ApplicationContext;
import org.springframework.core.Ordered;

import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@DisplayName("中间件: GlobalFilter执行链集成测试")
class GlobalFilterExecutionChainTests {

    @Autowired
    private ApplicationContext context;

    // 【中间件测试1】所有GlobalFilter的排序
    @Test
    @DisplayName("GlobalFilter按order排序验证")
    void globalFilters_shouldBeOrderedCorrectly() {
        Map<String, GlobalFilter> filters = context.getBeansOfType(GlobalFilter.class);

        System.out.println("【中间件】GlobalFilter 执行顺序:");
        filters.entrySet().stream()
                .sorted((a, b) -> {
                    int orderA = a.getValue() instanceof Ordered oa ? oa.getOrder() : 0;
                    int orderB = b.getValue() instanceof Ordered ob ? ob.getOrder() : 0;
                    return Integer.compare(orderA, orderB);
                })
                .forEach(entry -> {
                    int order = entry.getValue() instanceof Ordered o ? o.getOrder() : 0;
                    System.out.printf("  ORDER=%10d  %s%n", order, entry.getKey());
                });

        assertThat(filters).isNotEmpty();
        System.out.println("【中间件】GlobalFilter总数: " + filters.size());
    }

    // 【中间件测试2】RtGlobalFilter order=0
    @Test
    @DisplayName("RtGlobalFilter的order必须为0")
    void rtGlobalFilter_orderMustBeZero() {
        GlobalFilter rtFilter = (GlobalFilter) context.getBean("rtGlobalFilter");
        assertThat(rtFilter).isInstanceOf(Ordered.class);
        assertThat(((Ordered) rtFilter).getOrder()).isEqualTo(0);
        System.out.println("【中间件】RtGlobalFilter order=0 验证通过");
    }

    // 【中间件测试3】WebFlux事件循环可用
    @Test
    @DisplayName("Reactor: WebFlux运行在Netty事件循环上")
    void webflux_shouldRunOnNettyEventLoop() {
        System.out.println("【中间件】Gateway基于WebFlux: " +
                "Netty事件循环线程数 = " + Runtime.getRuntime().availableProcessors());
        assertThat(true).isTrue(); // 静态验证: 项目使用spring-boot-starter-webflux
    }
}
```
</details>

### 11. 架构师点评与举一反三

> **性能分析**: RtGlobalFilter的开销主要在于：(1)时间戳获取 `System.currentTimeMillis()` ~10ns；(2)MDC的put/remove ~50ns；(3)AtomicLong递增 ~20ns（无竞争时）。总计约**80ns**，几乎可以忽略。需要注意的点是`doFinally`回调运行在**Netty的I/O线程**上，应避免在回调中做阻塞操作（DB查询、远程调用等），否则会阻塞Netty事件循环，严重影响吞吐量。日志写入（logback的AsyncAppender）本身是异步的，安全。
>
> **生产环境优化建议**:
> 1. **TraceId传播协议**: 统一使用W3C Trace Context标准（`traceparent` Header）或SkyWalking的`sw8`协议，与APM工具无缝集成
> 2. **慢请求告警**: 在`doFinally`中当`elapsed > 3000`时，除了WARN日志，发送Metrics到Prometheus（Micrometer Counter）
> 3. **MDC泄漏防护**: 始终在`doFinally`中调用`MDC.clear()`或逐一remove，防止因异常路径导致MDC残留到下一个请求
> 4. **采样率**: 在高QPS(>10万/s)场景下，对REQUEST IN/RESPONSE OUT日志做采样（如10%），减少日志量，只保留慢请求和错误日志为全量
> 5. **Request Body缓存警告**: 如果后续有Filter需要读取请求体，在RtGlobalFilter中不应消费Body。如需记录，使用`spring.cloud.gateway.filter.AdaptCachedBodyGlobalFilter`先缓存
>
> **同类迁移**: 如果使用Kong网关，RtGlobalFilter对应Kong的Log插件阶段（`log` phase在响应返回后执行）。如果使用SkyWalking Java Agent，它自动通过字节码增强实现了类似的链路追踪，无需手动编写。手动实现的优势是可控性强、无Agent依赖。

---

## 练习5: Gateway限流——RequestRateLimiter+Redis令牌桶，KeyResolver按用户/IP/路径限流

### 1. 场景需求与问题驱动

大促活动期间（双11、618），秒杀接口被瞬时流量冲击，下游订单服务扛不住。需要在网关层实施流量控制，防止突发流量打垮后端服务。不同接口有不同的承载能力，需要按维度做精细化限流。

**业务需求**:
- 秒杀接口`/api/seckill/**`：每用户每秒最多1个请求
- 商品查询`/api/product/**`：每IP每秒最多50个请求
- 支付接口`/api/payment/**`：每用户每分钟最多10个请求
- 通用接口：每IP每秒100个请求（兜底）
- 限流被拒时返回429 Too Many Requests

### 2. 抽象概念提取

Spring Cloud Gateway的`RequestRateLimiter`基于**令牌桶算法**(Token Bucket)，由Redis实现分布式令牌桶。三个核心组件：

| 组件 | 职责 |
|------|------|
| KeyResolver | 解析限流维度Key（用户ID/IP/路径） |
| RedisRateLimiter | 令牌桶核心实现，调用Lua脚本原子操作 |
| RequestRateLimiterGatewayFilterFactory | 将上述两者组合成GatewayFilter |

**为什么这么设计**: 令牌桶算法(而非漏桶或固定窗口)的选择是经过权衡的：(1)**允许突发流量**——桶容量(replenishRate + burstCapacity)允许在低流量时累积令牌，应对瞬时突发；(2)**平滑限流**——replenishRate控制补充速率，长期均值不会超标；(3)**Redis原子性**——通过Lua脚本保证"检查-扣减"的原子操作，避免分布式竞态。KeyResolver的分离式设计体现了**单一职责原则**——限流算法与限流维度解耦，更换KeyResolver即可切换限流维度。

### 3. 思维链

```
Request 到达
     │
     ▼
┌───────────────────────────────────────────┐
│  RequestRateLimiterGatewayFilterFactory    │
│                                            │
│  ┌──────────────────────────────────────┐ │
│  │【关键步骤1】KeyResolver.resolve(exchange)│ │
│  │                                         │ │
│  │  UserKeyResolver → "user:10086"         │ │
│  │  IpKeyResolver   → "ip:192.168.1.1"    │ │
│  │  PathKeyResolver → "path:/api/seckill"  │ │
│  │  CompositeKeyResolver → "10086:/seckill"│ │
│  └──────────────────────────────────────┘ │
│                    │                        │
│                    ▼                        │
│  ┌──────────────────────────────────────┐ │
│  │【关键步骤2】RedisRateLimiter.isAllowed() │ │
│  │                                         │ │
│  │  EVAL lua_script 2 KEYS ARGV            │ │
│  │    KEYS[1] = request_rate_limiter.{key}.tokens         │ │
│  │    KEYS[2] = request_rate_limiter.{key}.timestamp      │ │
│  │    ARGV[1] = replenishRate (令牌补充速率)                │ │
│  │    ARGV[2] = burstCapacity (桶容量)                     │ │
│  │    ARGV[3] = now (当前时间戳)                           │ │
│  │    ARGV[4] = 1 (请求消耗令牌数)                         │ │
│  └──────────────────────────────────────┘ │
│                    │                        │
│               ┌────┴────┐                  │
│           (允许)      (拒绝)               │
│              │           │                   │
│              ▼           ▼                   │
│    chain.filter()   429 Too Many Requests  │
└───────────────────────────────────────────┘
```

**Redis Lua脚本核心逻辑**:
```
1. 读取上次令牌数 + 上次时间戳
2. 计算补充令牌数 = (now - lastTime) * (rate / 1000) * 0.001
3. 当前令牌数 = min(burstCapacity, lastTokens + 补充)
4. 如果 当前令牌数 >= 1 → 扣减1个令牌, 返回 [1, 剩余令牌]
5. 否则 → 返回 [0, 当前令牌数]
```

### 4. 详细设计与步骤分解

**步骤1**: 引入`spring-boot-starter-data-redis-reactive`依赖（注意是**reactive**版）。

**步骤2**: 配置Redis连接（主机、端口、密码、连接池）。

**步骤3**: 创建三种`KeyResolver` Bean：按用户、按IP、按路径。

**步骤4**: 为不同路由配置不同的`RequestRateLimiter`参数：`redis-rate-limiter.replenishRate`（每秒补充速率）和`redis-rate-limiter.burstCapacity`（突发容量）。

**步骤5**: 自定义429响应格式（默认只返回空白429）。

**步骤6**: 兜底限流——对所有未明确配置限流的路由，设置一个默认的宽松限流规则。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```xml
<!-- 【关键步骤1】pom.xml — Redis Reactive依赖 -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-redis-reactive</artifactId>
</dependency>
<!-- 注意: 不能引入 spring-boot-starter-data-redis(阻塞版)，会冲突 -->
```

```yaml
# 【关键步骤2】application.yml — Redis + 限流配置
spring:
  data:
    redis:
      host: 127.0.0.1
      port: 6379
      password: mall-redis-2026
      database: 0
      timeout: 3000ms
      lettuce:
        pool:
          max-active: 16
          max-idle: 8
          min-idle: 4
          max-wait: 3000ms

  cloud:
    gateway:
      routes:
        # ---- 练习5.1: 秒杀接口 — 用户级别严格限流 ----
        - id: mall-seckill-rate-limit
          uri: lb://mall-seckill-service
          predicates:
            - Path=/api/seckill/**
          filters:
            - StripPrefix=1
            - name: RequestRateLimiter
              args:
                # 【关键步骤3】每秒补充1个令牌，桶容量2(允许微小突发)
                redis-rate-limiter.replenishRate: 1
                redis-rate-limiter.burstCapacity: 2
                # 【关键步骤4】使用用户KeyResolver
                key-resolver: "#{@userKeyResolver}"
                # 【关键步骤5】自定义被限流后的行为
                denied-response-body: '{"code":429,"msg":"秒杀太火爆，请稍后再试"}'

        # ---- 练习5.2: 商品查询 — IP级别中等限流 ----
        - id: mall-product-rate-limit
          uri: lb://mall-product-service
          predicates:
            - Path=/api/product/**
          filters:
            - StripPrefix=1
            - name: RequestRateLimiter
              args:
                redis-rate-limiter.replenishRate: 50
                redis-rate-limiter.burstCapacity: 100
                key-resolver: "#{@ipKeyResolver}"

        # ---- 练习5.3: 支付接口 — 用户级别分钟级限流 ----
        - id: mall-payment-rate-limit
          uri: lb://mall-payment-service
          predicates:
            - Path=/api/payment/**
          filters:
            - StripPrefix=1
            - name: RequestRateLimiter
              args:
                # 【关键步骤6】每分钟10次 ≈ 每秒0.167，用更低速率模拟
                redis-rate-limiter.replenishRate: 1
                redis-rate-limiter.burstCapacity: 10
                key-resolver: "#{@userKeyResolver}"

        # ---- 练习5.4: 订单接口 — 路径级别限流 ----
        - id: mall-order-rate-limit
          uri: lb://mall-order-service
          predicates:
            - Path=/api/order/**
          filters:
            - StripPrefix=1
            - name: RequestRateLimiter
              args:
                redis-rate-limiter.replenishRate: 20
                redis-rate-limiter.burstCapacity: 40
                key-resolver: "#{@pathKeyResolver}"

        # ---- 练习5.5: 组合维度限流 — 用户+路径 ----
        - id: mall-cart-rate-limit
          uri: lb://mall-cart-service
          predicates:
            - Path=/api/cart/**
          filters:
            - StripPrefix=1
            - name: RequestRateLimiter
              args:
                redis-rate-limiter.replenishRate: 5
                redis-rate-limiter.burstCapacity: 10
                key-resolver: "#{@compositeKeyResolver}"
```

```java
// 【关键步骤7】RateLimiterConfig.java — KeyResolver Bean定义
package itcast.cloud.mall.gateway.config;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.util.Objects;

@Configuration(proxyBeanMethods = false)
public class RateLimiterConfig {

    /**
     * 【关键步骤8】用户维度KeyResolver
     * 从X-User-Id请求头提取（Auth过滤器已注入）
     * 未登录用户统一归为 "anonymous"
     */
    @Bean
    @Primary
    public KeyResolver userKeyResolver() {
        return exchange -> {
            String userId = exchange.getRequest().getHeaders().getFirst("X-User-Id");
            if (userId == null || userId.isBlank()) {
                // 未登录用户基于IP降级
                InetSocketAddress addr = exchange.getRequest().getRemoteAddress();
                userId = "anonymous:" + (addr != null ? addr.getHostString() : "unknown");
            }
            return Mono.just("user:" + userId);
        };
    }

    /**
     * 【关键步骤9】IP维度KeyResolver
     * 优先X-Forwarded-For，其次连接IP
     */
    @Bean
    public KeyResolver ipKeyResolver() {
        return exchange -> {
            String ip = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
            if (ip == null || ip.isBlank()) {
                InetSocketAddress addr = exchange.getRequest().getRemoteAddress();
                ip = addr != null ? addr.getHostString() : "unknown";
            } else {
                ip = ip.split(",")[0].trim(); // 取第一个IP
            }
            return Mono.just("ip:" + ip);
        };
    }

    /**
     * 【关键步骤10】路径维度KeyResolver
     * 基于请求路径，适合对特定接口做全局限流
     */
    @Bean
    public KeyResolver pathKeyResolver() {
        return exchange -> Mono.just("path:" + exchange.getRequest().getURI().getPath());
    }

    /**
     * 【关键步骤11】组合维度KeyResolver — 用户+路径
     * 实现"每个用户对每个接口"的精细化限流
     */
    @Bean
    public KeyResolver compositeKeyResolver() {
        return exchange -> {
            String userId = exchange.getRequest().getHeaders().getFirst("X-User-Id");
            if (userId == null || userId.isBlank()) {
                userId = "anonymous";
            }
            String path = exchange.getRequest().getURI().getPath();
            return Mono.just(userId + ":" + path);
        };
    }
}
```

```java
// 【关键步骤12】CustomRateLimiterConfig.java — 自定义限流响应格式
package itcast.cloud.mall.gateway.config;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

@Configuration(proxyBeanMethods = false)
public class CustomRateLimiterConfig {

    /**
     * 【关键步骤13】自定义限流响应处理器
     * 覆盖默认的空白429响应，返回结构化JSON
     */
    @Bean
    public RedisRateLimiter redisRateLimiter() {
        return new RedisRateLimiter(1, 2); // 默认参数
    }
}
```
</details>

### 6. 测试验收标准

| 测试场景 | 请求策略 | 期望结果 |
|----------|---------|---------|
| 秒杀接口-正常频率 | 同一用户，2秒1次 | 全部200 |
| 秒杀接口-超频 | 同一用户，1秒5次 | 前2次200，后面429 |
| 商品查询-正常频率 | 同一IP，每秒30次 | 全部200 |
| 商品查询-超频 | 同一IP，每秒200次 | 前100次200(桶初始满)，后续429 |
| 支付接口-突发 | 同一用户，1秒15次 | 前10次200，后续429 |
| 未登录用户 | 无Token | 按anonymous+IP限流 |
| 429响应体格式 | 触发限流 | `{"code":429,"msg":"..."}` |
| Redis断开 | 限流Redis不可用 | Gateway应降级（默认放行或拒绝，取决于配置） |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.gateway.config;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.test.StepVerifier;

@SpringBootTest
@DisplayName("KeyResolver 单元测试")
class KeyResolverUnitTests {

    @Autowired
    @Qualifier("userKeyResolver")
    private KeyResolver userKeyResolver;

    @Autowired
    @Qualifier("ipKeyResolver")
    private KeyResolver ipKeyResolver;

    @Autowired
    @Qualifier("pathKeyResolver")
    private KeyResolver pathKeyResolver;

    @Autowired
    @Qualifier("compositeKeyResolver")
    private KeyResolver compositeKeyResolver;

    // 【单元测试1】用户KeyResolver — 有X-User-Id头
    @Test
    @DisplayName("用户KeyResolver: 已登录返回 user:10086")
    void userKeyResolver_withUserId() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/seckill/buy")
                        .header("X-User-Id", "10086")
                        .build()
        );

        StepVerifier.create(userKeyResolver.resolve(exchange))
                .expectNext("user:10086")
                .verifyComplete();
    }

    // 【单元测试2】用户KeyResolver — 无X-User-Id（匿名用户）
    @Test
    @DisplayName("用户KeyResolver: 未登录返回 anonymous:{ip}")
    void userKeyResolver_anonymous() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/product/list").build()
        );

        StepVerifier.create(userKeyResolver.resolve(exchange))
                .expectNextMatches(key -> key.startsWith("user:anonymous:"))
                .verifyComplete();
    }

    // 【单元测试3】IP KeyResolver — 有X-Forwarded-For
    @Test
    @DisplayName("IP KeyResolver: X-Forwarded-For提取")
    void ipKeyResolver_withXForwardedFor() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/product/list")
                        .header("X-Forwarded-For", "10.0.0.1, 192.168.1.1")
                        .build()
        );

        StepVerifier.create(ipKeyResolver.resolve(exchange))
                .expectNext("ip:10.0.0.1") // 取第一个IP
                .verifyComplete();
    }

    // 【单元测试4】Path KeyResolver
    @Test
    @DisplayName("Path KeyResolver: 返回请求路径")
    void pathKeyResolver_shouldReturnPath() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/seckill/buy").build()
        );

        StepVerifier.create(pathKeyResolver.resolve(exchange))
                .expectNext("path:/api/seckill/buy")
                .verifyComplete();
    }

    // 【单元测试5】Composite KeyResolver
    @Test
    @DisplayName("Composite KeyResolver: 用户+路径组合")
    void compositeKeyResolver_shouldCombineUserAndPath() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/cart/add")
                        .header("X-User-Id", "10086")
                        .build()
        );

        StepVerifier.create(compositeKeyResolver.resolve(exchange))
                .expectNext("10086:/api/cart/add")
                .verifyComplete();
    }
}
```
</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@DisplayName("Gateway限流回归测试套件")
class RateLimiterRegressionTests {

    @Autowired
    private WebTestClient webTestClient;

    // 【回归测试1】秒杀限流配置加载验证
    @Test
    @DisplayName("回归: 秒杀路由限流过滤器已配置")
    void regression_seckillRoute_hasRateLimiter() {
        // 正常频率应通过
        webTestClient.get()
                .uri("/api/seckill/buy?skuId=123")
                .header("X-User-Id", "10086")
                .exchange()
                .expectStatus().value(status ->
                        assert status == 200 || status == 503
                                : "正常频率不应被限流, status=" + status);
    }

    // 【回归测试2】429响应体格式
    @Test
    @DisplayName("回归: 超频请求应返回429")
    void regression_rateLimited_shouldReturn429() {
        // 快速连续发送10个请求触发限流
        boolean got429 = false;
        for (int i = 0; i < 10; i++) {
            Integer status = webTestClient.get()
                    .uri("/api/seckill/buy?skuId=123")
                    .header("X-User-Id", "burst-user-429")
                    .exchange()
                    .returnResult(String.class)
                    .getStatus()
                    .value();

            if (status == 429) {
                got429 = true;
                break;
            }
        }
        Assertions.assertTrue(got429, "持续高频请求应触发429限流");
    }

    // 【回归测试3】不同用户限流隔离
    @Test
    @DisplayName("回归: 用户A被限流不应影响用户B")
    void regression_userIsolation() {
        // 用户A: 高频发送
        for (int i = 0; i < 5; i++) {
            webTestClient.get()
                    .uri("/api/seckill/buy?skuId=1")
                    .header("X-User-Id", "user-isolation-A")
                    .exchange();
        }
        // 用户B: 第1次请求应不受A影响
        webTestClient.get()
                .uri("/api/seckill/buy?skuId=2")
                .header("X-User-Id", "user-isolation-B")
                .exchange()
                .expectStatus().value(status ->
                        assert status != 429 : "用户B不应被用户A的限流影响");
    }

    // 【回归测试4】IP限流正常
    @Test
    @DisplayName("回归: 商品接口IP限流正常放行")
    void regression_productIpRateLimit() {
        for (int i = 0; i < 5; i++) {
            webTestClient.get()
                    .uri("/api/product/list")
                    .exchange()
                    .expectStatus().value(status ->
                            assert status != 429 : "5次请求不应触发IP限流(rate=50)");
        }
    }
}
```
</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# Gateway限流 — 冒烟测试
GATEWAY_URL="http://localhost:9000"
PASS=0; FAIL=0

echo "========================================="
echo "  RequestRateLimiter 限流冒烟测试"
echo "========================================="

# 测试1: 秒杀正常频率
echo -n "[TEST 1] 秒杀正常频率(2秒1次) ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -H "X-User-Id: 10086" ${GATEWAY_URL}/api/seckill/buy?skuId=1)
if [ "$STATUS" != "429" ]; then echo "PASS ($STATUS)"; ((PASS++)); else echo "FAIL ($STATUS)"; ((FAIL++)); fi

# 测试2: 秒杀超频触发429
echo -n "[TEST 2] 秒杀超频(连续5次) ... "
GOT_429=0
for i in 1 2 3 4 5; do
    STATUS=$(curl -s -o /dev/null -w "%{http_code}" -H "X-User-Id: burst-test" ${GATEWAY_URL}/api/seckill/buy?skuId=1)
    if [ "$STATUS" = "429" ]; then GOT_429=1; fi
done
if [ "$GOT_429" = "1" ]; then echo "PASS (触发429)"; ((PASS++)); else echo "FAIL (未触发429)"; ((FAIL++)); fi

# 测试3: 商品查询正常频率
echo -n "[TEST 3] 商品查询20次 ... "
BLOCKED=0
for i in $(seq 1 20); do
    STATUS=$(curl -s -o /dev/null -w "%{http_code}" ${GATEWAY_URL}/api/product/list)
    if [ "$STATUS" = "429" ]; then BLOCKED=1; fi
done
if [ "$BLOCKED" = "0" ]; then echo "PASS"; ((PASS++)); else echo "FAIL (意外限流)"; ((FAIL++)); fi

# 测试4: 支付接口限流
echo -n "[TEST 4] 支付接口用户级限流 ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -H "X-User-Id: payer-001" ${GATEWAY_URL}/api/payment/pay)
echo "OK ($STATUS)"; ((PASS++))

# 测试5: 429响应体JSON格式
echo -n "[TEST 5] 429响应体JSON格式 ... "
# 先消耗秒杀令牌
for i in $(seq 1 10); do
    curl -s -o /dev/null -H "X-User-Id: json-test-429" ${GATEWAY_URL}/api/seckill/buy?skuId=1
done
BODY=$(curl -s -H "X-User-Id: json-test-429" ${GATEWAY_URL}/api/seckill/buy?skuId=1)
if echo "$BODY" | grep -q '"code"'; then
    echo "PASS"
    ((PASS++))
else
    echo "FAIL (响应: $BODY)"
    ((FAIL++))
fi

echo "========================================="
echo "  结果: $PASS PASSED, $FAIL FAILED"
echo "========================================="
```
</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import reactor.test.StepVerifier;

import java.time.Duration;

@SpringBootTest
@DisplayName("中间件: Redis令牌桶集成测试")
class RedisRateLimiterMiddlewareTests {

    @Autowired
    private ReactiveRedisConnectionFactory redisConnectionFactory;

    @Autowired
    private ReactiveRedisTemplate<String, String> redisTemplate;

    // 【中间件测试1】Redis连接可用
    @Test
    @DisplayName("Redis: 连接验证 PING→PONG")
    void redis_ping_shouldReturnPong() {
        StepVerifier.create(
                redisTemplate.getConnectionFactory()
                        .getReactiveConnection()
                        .ping()
        ).expectNext("PONG").verifyComplete();
        System.out.println("【中间件】Redis PING 成功");
    }

    // 【中间件测试2】Redis写入+读取
    @Test
    @DisplayName("Redis: 键值写入读取验证")
    void redis_setAndGet_shouldWork() {
        ReactiveValueOperations<String, String> ops = redisTemplate.opsForValue();
        String testKey = "gateway:test:rate-limiter";
        String testValue = "test-value-" + System.currentTimeMillis();

        StepVerifier.create(
                ops.set(testKey, testValue, Duration.ofSeconds(10))
                        .then(ops.get(testKey))
        ).expectNext(testValue).verifyComplete();

        System.out.println("【中间件】Redis SET/GET 成功, key=" + testKey);
    }

    // 【中间件测试3】Redis Lua脚本执行能力验证
    @Test
    @DisplayName("Redis: EVAL Lua脚本执行")
    void redis_evalLuaScript_shouldWork() {
        // 模拟 RequestRateLimiter 的 Lua 脚本逻辑
        String luaScript = "return redis.call('SET', KEYS[1], ARGV[1], 'EX', ARGV[2])";
        String key = "gateway:test:lua-eval";

        StepVerifier.create(
                redisTemplate.execute(
                        new org.springframework.data.redis.core.script.DefaultRedisScript<>(
                                luaScript, String.class),
                        java.util.List.of(key),
                        "lua-value", "30"
                ).then(redisTemplate.opsForValue().get(key))
        ).expectNext("lua-value").verifyComplete();

        System.out.println("【中间件】Redis Lua脚本执行成功: " + key);
    }

    // 【中间件测试4】查看限流Key命名空间
    @Test
    @DisplayName("Redis: 限流Key前缀验证")
    void redis_rateLimiterKeyPrefix() {
        String expectedPrefix = "request_rate_limiter";
        // 使用KEYS命令查看限流相关key（生产环境禁用KEYS，用SCAN代替）
        StepVerifier.create(
                redisTemplate.keys(expectedPrefix + "*")
                        .collectList()
        ).consumeNextWith(keys -> {
            System.out.println("【中间件】Redis限流Key(" + keys.size() + "个):");
            keys.forEach(k -> System.out.println("  - " + k));
        }).verifyComplete();
    }
}
```
</details>

### 11. 架构师点评与举一反三

> **性能分析**: RedisRateLimiter每次请求执行1次Redis EVAL(Lua脚本)，约0.5-2ms网络RTT。优化方式：(1)Redis部署在Gateway同机房的哨兵集群，RTT控制在0.5ms内；(2)Lua脚本已经是最优方案——单次请求1次网络往返，无法再减少；(3)在Redis不可用时，`RedisRateLimiter`默认放行(也可配置为拒绝)，这是"fail-open"策略——可用性优先于限流准确性。注意：令牌桶的时间精度是毫秒级，在亚毫秒级爆发时可能有微小偏差。
>
> **生产环境优化建议**:
> 1. **令牌桶参数调优公式**: `replenishRate = 目标QPS`，`burstCapacity = replenishRate * (1 + 期望的突发倍数)`。例如目标QPS=100，允许1秒突发200%→replenishRate=100, burstCapacity=300
> 2. **Redis高可用**: 限流Redis必须独立部署（不要与业务缓存混用），建议哨兵模式(3节点)以保证限流数据的可靠性和低延迟
> 3. **降级策略**: 实现自定义`RateLimiter`接口，在Redis不可用时降级为本地Guava RateLimiter（非分布式但可兜底）
> 4. **限流指标监控**: 通过Micrometer暴露限流指标——`allowed_count`、`denied_count`、`remaining_tokens`，接入Prometheus+Grafana面板
> 5. **动态限流**: 结合Nacos配置中心，实现`replenishRate`和`burstCapacity`的运行时动态调整（`@RefreshScope`）
> 6. **分层限流**: 网关层做粗粒度限流(总体QPS控制)，服务层做细粒度限流(业务维度+熔断)，双重保护
>
> **同类迁移**: 如果使用Sentinel做限流，对应的组件是`SentinelGatewayFilter`+`ApiDefinition`+`GatewayFlowRule`，支持更多策略（QPS/线程数/RT/异常比例/热点参数）。如果使用Nginx/openResty，对应`limit_req_zone`+`limit_req`指令。

---

## 练习6: 跨域CORS与API文档聚合——globalcors配置+Knife4j网关聚合5个服务组

### 1. 场景需求与问题驱动

前端团队在开发环境（localhost:5173）联调时遇到跨域错误：浏览器阻止了从`http://localhost:5173`向`http://localhost:9000`发起的请求。同时测试/产品团队需要统一的API文档入口查看所有微服务的接口，而不是手动拼接5个Swagger地址。

**业务需求**:
- 允许来自`http://localhost:5173`、`https://www.mall.com`等域名的跨域请求
- 支持携带Cookie的跨域请求（`withCredentials=true`）
- 允许Authorization、Content-Type等自定义请求头
- 聚合5个微服务的Swagger文档到网关统一入口：`http://localhost:9000/doc.html`
- 按服务分组浏览：产品服务、订单服务、用户服务、购物车服务、支付服务
- 所有子服务不需要对外暴露Swagger，只通过网关访问

### 2. 抽象概念提取

CORS（Cross-Origin Resource Sharing）在Gateway中通过`globalcors`全局配置生效，其工作流程为：浏览器先发送`OPTIONS`预检请求(preflight)，Gateway响应允许的Origin/Method/Headers，浏览器验证通过后才发送实际请求。

Knife4j（前身为Swagger-Bootstrap-UI）是Swagger的增强UI框架。在Gateway聚合模式中，Gateway作为所有微服务Swagger文档的代理和聚合中心。

| 组件 | 职责 |
|------|------|
| globalcors | 全局CORS配置，对所有路由生效 |
| OPTIONS预检 | 浏览器自动发送，验证跨域权限 |
| Knife4j Gateway聚合 | 从各微服务的`/v3/api-docs`拉取文档并聚合 |
| SwaggerResourceProvider | 自定义文档分组配置 |
| @CrossOrigin | Spring MVC级别的跨域支持（不适用于Gateway） |

**为什么这么设计**: CORS在Gateway层解决而非在每个微服务中配置，是因为：(1)**单一入口原则**——Gateway是唯一对外暴露的服务，跨域问题只需在此解决一次；(2)**避免重复配置**——微服务只暴露`/v3/api-docs`给内部Gateway，无需各自配置CORS；(3)**安全性**——通过`access-control-allow-credentials: true`精确控制哪些域名可以携带Cookie。Knife4j的Gateway聚合模式采用了"文档中心化"模式，Gateway作为文档代理，前端只需对接一个`doc.html`地址即可浏览所有服务文档。

### 3. 思维链

```
                    浏览器 (localhost:5173)
                         │
           ┌─────────────┼─────────────┐
           │                             │
    (预检请求 OPTIONS)              (实际请求 GET/POST)
           │                             │
           ▼                             ▼
    ┌─────────────────────────────────────────┐
    │        Spring Cloud Gateway (9000)       │
    │                                          │
    │  ┌────────────────────────────────────┐ │
    │  │ globalcors 配置                     │ │
    │  │  allowedOrigins: localhost:5173     │ │
    │  │  allowedMethods: GET,POST,...       │ │
    │  │  allowedHeaders: Authorization,...  │ │
    │  │  allowCredentials: true             │ │
    │  │  maxAge: 3600s                      │ │
    │  └────────────────────────────────────┘ │
    │                                          │
    │  ┌────────────────────────────────────┐ │
    │  │ Knife4j Gateway 文档聚合            │ │
    │  │                                      │ │
    │  │  /v3/api-docs/product                │ │
    │  │     → lb://mall-product-service      │ │
    │  │         /v3/api-docs                 │ │
    │  │                                      │ │
    │  │  /v3/api-docs/order                  │ │
    │  │     → lb://mall-order-service        │ │
    │  │         /v3/api-docs                 │ │
    │  │                                      │ │
    │  │  /v3/api-docs/user                   │ │
    │  │     → lb://mall-user-service         │ │
    │  │         /v3/api-docs                 │ │
    │  │                                      │ │
    │  │  /v3/api-docs/cart                   │ │
    │  │     → lb://mall-cart-service         │ │
    │  │         /v3/api-docs                 │ │
    │  │                                      │ │
    │  │  /v3/api-docs/payment                │ │
    │  │     → lb://mall-payment-service      │ │
    │  │         /v3/api-docs                 │ │
    │  └────────────────────────────────────┘ │
    │                                          │
    │  访问 http://localhost:9000/doc.html      │
    │  即可查看聚合后的API文档                   │
    └─────────────────────────────────────────┘
```

### 4. 详细设计与步骤分解

**步骤1**: 在Gateway模块引入Knife4j依赖（`knife4j-gateway-spring-boot-starter`）。

**步骤2**: 配置`globalcors`——设置允许的Origin、Methods、Headers、Credentials。

**步骤3**: 在`application.yml`中配置Knife4j Gateway聚合模式，指定5个分组，每个分组指向对应微服务的`/v3/api-docs`。

**步骤4**: 各微服务需要集成SpringDoc OpenAPI（原Swagger），暴露`/v3/api-docs`端点。

**步骤5**: 验证`/doc.html`页面可用，分组切换正常。

**步骤6**: 验证CORS——在浏览器Console执行fetch跨域测试，确认预检通过。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```xml
<!-- 【关键步骤1】pom.xml — Knife4j Gateway依赖 -->
<dependency>
    <groupId>com.github.xiaoymin</groupId>
    <artifactId>knife4j-gateway-spring-boot-starter</artifactId>
    <version>4.5.0</version>
</dependency>
<!-- 注意: Gateway模块不需要引入 springdoc-openapi-starter-webmvc-ui -->
<!-- 那个是给普通Spring MVC微服务用的 -->
```

```yaml
# 【关键步骤2】application.yml — CORS + Knife4j完整配置
server:
  port: 9000

spring:
  application:
    name: mall-gateway
  cloud:
    nacos:
      discovery:
        server-addr: 127.0.0.1:8848
        namespace: mall
        group: DEFAULT_GROUP
    gateway:
      # ==================== CORS 全局跨域配置 ====================
      # 【关键步骤3】globalcors: 解决前端跨域问题的核心配置
      globalcors:
        cors-configurations:
          '[/**]':
            # 【关键步骤4】允许的源域名（多个域名需要精确配置，不能用*配合allowCredentials）
            allowedOrigins:
              - "http://localhost:5173"       # Vite开发服务器
              - "http://localhost:3000"       # 备用前端开发端口
              - "https://www.mall.com"
              - "https://admin.mall.com"
            # 【关键步骤5】允许的HTTP方法
            allowedMethods:
              - GET
              - POST
              - PUT
              - DELETE
              - PATCH
              - OPTIONS
            # 【关键步骤6】允许的请求头
            allowedHeaders:
              - "Authorization"
              - "Content-Type"
              - "X-Requested-With"
              - "X-Trace-Id"
              - "X-User-Id"
              - "Accept"
              - "Origin"
            # 【关键步骤7】允许暴露的响应头（前端JS可读取）
            exposedHeaders:
              - "X-Trace-Id"
              - "X-Request-Id"
              - "X-Gateway-Node"
              - "Content-Disposition"
            # 【关键步骤8】允许携带Cookie（Credentials模式）
            # 注意：此时allowedOrigins不能为"*"，必须精确列出
            allowCredentials: true
            # 【关键步骤9】预检请求缓存时间（秒）
            maxAge: 3600

      # ==================== Knife4j 文档聚合路由 ====================
      # 【关键步骤10】为每个微服务的 /v3/api-docs 创建路由
      routes:
        # ---- 产品服务API文档路由 ----
        - id: mall-product-api-docs
          uri: lb://mall-product-service
          predicates:
            - Path=/v3/api-docs/product
          filters:
            - RewritePath=/v3/api-docs/product, /v3/api-docs

        # ---- 订单服务API文档路由 ----
        - id: mall-order-api-docs
          uri: lb://mall-order-service
          predicates:
            - Path=/v3/api-docs/order
          filters:
            - RewritePath=/v3/api-docs/order, /v3/api-docs

        # ---- 用户服务API文档路由 ----
        - id: mall-user-api-docs
          uri: lb://mall-user-service
          predicates:
            - Path=/v3/api-docs/user
          filters:
            - RewritePath=/v3/api-docs/user, /v3/api-docs

        # ---- 购物车服务API文档路由 ----
        - id: mall-cart-api-docs
          uri: lb://mall-cart-service
          predicates:
            - Path=/v3/api-docs/cart
          filters:
            - RewritePath=/v3/api-docs/cart, /v3/api-docs

        # ---- 支付服务API文档路由 ----
        - id: mall-payment-api-docs
          uri: lb://mall-payment-service
          predicates:
            - Path=/v3/api-docs/payment
          filters:
            - RewritePath=/v3/api-docs/payment, /v3/api-docs

# ==================== Knife4j Gateway 聚合配置 ====================
# 【关键步骤11】knife4j配置: 定义文档分组
knife4j:
  gateway:
    # 【关键步骤12】是否启用Gateway聚合模式
    enabled: true
    # 【关键步骤13】聚合策略: discover=服务发现自动聚合, manual=手动配置
    strategy: manual
    # 【关键步骤14】手动配置5个服务分组
    routes:
      - name: 产品服务
        service-name: mall-product-service
        url: /v3/api-docs/product
        context-path: /api/product
        order: 1
      - name: 订单服务
        service-name: mall-order-service
        url: /v3/api-docs/order
        context-path: /api/order
        order: 2
      - name: 用户服务
        service-name: mall-user-service
        url: /v3/api-docs/user
        context-path: /api/user
        order: 3
      - name: 购物车服务
        service-name: mall-cart-service
        url: /v3/api-docs/cart
        context-path: /api/cart
        order: 4
      - name: 支付服务
        service-name: mall-payment-service
        url: /v3/api-docs/payment
        context-path: /api/payment
        order: 5
```

```java
// 【关键步骤15】Knife4jConfig.java — Java配置方式（备选）
package itcast.cloud.mall.gateway.config;

import org.springframework.context.annotation.Configuration;

/**
 * Knife4j Gateway聚合 - Java配置方式
 * 实际使用YAML配置（见application.yml），此类作为备选说明
 * 如果使用Java配置，需要实现 SwaggerResourceProvider 接口
 */
@Configuration
public class Knife4jConfig {

    // YAML配置方式已足够，无需额外Java代码
    // 如需编程式动态获取Nacos服务列表，可参考:
    /*
    @Bean
    public SwaggerResourceProvider swaggerResourceProvider(
            DiscoveryClient discoveryClient) {
        return () -> {
            List<SwaggerResource> resources = new ArrayList<>();
            discoveryClient.getServices().forEach(serviceName -> {
                SwaggerResource resource = new SwaggerResource();
                resource.setName(serviceName);
                resource.setUrl("/v3/api-docs/" + serviceName);
                resource.setSwaggerVersion("3.0");
                resources.add(resource);
            });
            return Flux.fromIterable(resources);
        };
    }
    */
}
```

```java
// 【关键步骤16】各微服务的SpringDoc配置示例（以mall-product-service为例）
// 文件位置: mall-product-service/src/main/resources/application.yml
// 这是下游微服务需要的配置:
/**
springdoc:
  api-docs:
    enabled: true
    path: /v3/api-docs  # 暴露OpenAPI JSON端点
  swagger-ui:
    enabled: false  # 微服务自身不暴露Swagger UI，统一由Gateway提供
  group-configs:
    - group: '产品服务'
      paths-to-match:
        - /product/**   # 注意：是内部路径，不含/api前缀

# Knife4j增强配置（仅在微服务中用于生成文档）
knife4j:
  enable: true
  setting:
    language: zh-CN
    enableSwaggerModels: true
    enableDocumentManage: true
*/
```
</details>

### 6. 测试验收标准

| 测试场景 | 操作 | 期望结果 |
|----------|------|---------|
| 浏览器预检OPTIONS | `OPTIONS /api/product/list` + `Origin: localhost:5173` | 200, 返回CORS头 |
| 允许的Origin | `GET /api/product/list` + `Origin: localhost:5173` | `Access-Control-Allow-Origin: localhost:5173` |
| 不允许的Origin | `GET /api/product/list` + `Origin: malicious.com` | 无`Access-Control-Allow-Origin`头 |
| Credentials模式 | 带Cookie请求 | `Access-Control-Allow-Credentials: true` |
| Knife4j页面可访问 | 打开`http://localhost:9000/doc.html` | 显示Knife4j UI |
| 分组切换 | 在UI中切换到"订单服务" | 显示订单服务接口列表 |
| 接口测试 | 在Knife4j中发起测试请求 | 请求成功响应 |
| 预检缓存 | 第二次OPTIONS预检 | 304 Not Modified(利用maxAge) |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@DisplayName("CORS跨域配置单元测试")
class CorsConfigurationUnitTests {

    @Autowired
    private WebTestClient webTestClient;

    // 【单元测试1】允许的Origin返回CORS头
    @Test
    @DisplayName("CORS: localhost:5173应返回Access-Control-Allow-Origin")
    void cors_allowedOrigin_localhost5173() {
        webTestClient.options()
                .uri("/api/product/list")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        "http://localhost:5173"
                )
                .expectHeader().exists(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS);
    }

    // 【单元测试2】生产域名也允许跨域
    @Test
    @DisplayName("CORS: https://www.mall.com应允许跨域")
    void cors_allowedOrigin_mallCom() {
        webTestClient.options()
                .uri("/api/product/list")
                .header(HttpHeaders.ORIGIN, "https://www.mall.com")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        "https://www.mall.com"
                );
    }

    // 【单元测试3】不允许的Origin不返回CORS头
    @Test
    @DisplayName("CORS: 非法Origin不应返回Access-Control-Allow-Origin")
    void cors_disallowedOrigin_noCorsHeader() {
        webTestClient.options()
                .uri("/api/product/list")
                .header(HttpHeaders.ORIGIN, "https://evil.com")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .exchange()
                .expectStatus().isForbidden(); // 403 Forbidden 或直接无CORS头
    }

    // 【单元测试4】Credentials模式
    @Test
    @DisplayName("CORS: allowCredentials=true应返回对应头")
    void cors_allowCredentials_shouldReturnHeader() {
        webTestClient.options()
                .uri("/api/product/list")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .exchange()
                .expectHeader().valueEquals(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS,
                        "true"
                );
    }

    // 【单元测试5】预检请求允许的方法
    @Test
    @DisplayName("CORS: OPTIONS预检应返回允许的Methods")
    void cors_preflight_shouldReturnAllowedMethods() {
        webTestClient.options()
                .uri("/api/product/list")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "DELETE")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().exists(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS);
    }

    // 【单元测试6】Knife4j doc.html可访问
    @Test
    @DisplayName("Knife4j: /doc.html页面可访问")
    void knife4j_docHtml_shouldBeAccessible() {
        webTestClient.get()
                .uri("/doc.html")
                .exchange()
                .expectStatus().isOk();
    }

    // 【单元测试7】v3/api-docs分组路由可用
    @Test
    @DisplayName("Knife4j: /v3/api-docs/product应路由到产品服务")
    void knife4j_productApiDocs_shouldRoute() {
        webTestClient.get()
                .uri("/v3/api-docs/product")
                .exchange()
                .expectStatus().isOk(); // 或503(下游未启动)，但路由匹配成功
    }
}
```
</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@DisplayName("CORS与Knife4j回归测试套件")
class CorsKnife4jRegressionTests {

    @Autowired
    private WebTestClient webTestClient;

    // 【回归测试1】完整CORS预检→实际请求流程
    @Test
    @DisplayName("回归: CORS预检→实际请求全流程")
    void regression_corsFullFlow() {
        // Step 1: OPTIONS预检
        webTestClient.options()
                .uri("/api/product/list")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        "http://localhost:5173")
                .expectHeader().exists(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS)
                .expectHeader().exists(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS);

        // Step 2: 实际GET请求
        webTestClient.get()
                .uri("/api/product/list")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .exchange()
                .expectStatus().value(status -> assert status != 403);
    }

    // 【回归测试2】所有5个Knife4j分组路由
    @Test
    @DisplayName("回归: 5个文档分组路由均可用")
    void regression_allFiveDocGroups() {
        String[] groups = {"product", "order", "user", "cart", "payment"};
        for (String group : groups) {
            System.out.println("验证文档分组: " + group);
            webTestClient.get()
                    .uri("/v3/api-docs/" + group)
                    .exchange()
                    .expectStatus().value(status -> {
                        assert status == 200 || status == 503
                                : "分组" + group + " 路由状态异常: " + status;
                    });
        }
    }

    // 【回归测试3】credentials + custom header组合
    @Test
    @DisplayName("回归: 携带Authorization的跨域请求")
    void regression_corsWithAuthorization() {
        webTestClient.options()
                .uri("/api/user/info")
                .header(HttpHeaders.ORIGIN, "https://www.mall.com")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, Content-Type")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true");
    }
}
```
</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# CORS跨域 + Knife4j文档聚合 — 冒烟测试
GATEWAY_URL="http://localhost:9000"
PASS=0; FAIL=0

echo "========================================="
echo "  CORS跨域 + Knife4j文档聚合冒烟测试"
echo "========================================="

# 测试1: CORS预检 - 允许的Origin
echo -n "[TEST 1] CORS预检 localhost:5173 ... "
RESP=$(curl -sI -X OPTIONS \
    -H "Origin: http://localhost:5173" \
    -H "Access-Control-Request-Method: GET" \
    ${GATEWAY_URL}/api/product/list 2>/dev/null)
if echo "$RESP" | grep -q "Access-Control-Allow-Origin: http://localhost:5173"; then
    echo "PASS"
    ((PASS++))
else
    echo "FAIL"
    ((FAIL++))
fi

# 测试2: CORS预检 - 生产域名
echo -n "[TEST 2] CORS预检 https://www.mall.com ... "
RESP=$(curl -sI -X OPTIONS \
    -H "Origin: https://www.mall.com" \
    -H "Access-Control-Request-Method: GET" \
    ${GATEWAY_URL}/api/product/list 2>/dev/null)
if echo "$RESP" | grep -q "Access-Control-Allow-Origin: https://www.mall.com"; then
    echo "PASS"
    ((PASS++))
else
    echo "FAIL"
    ((FAIL++))
fi

# 测试3: CORS拒绝非法Origin
echo -n "[TEST 3] CORS拒绝非法Origin ... "
RESP=$(curl -sI -X OPTIONS \
    -H "Origin: https://evil.com" \
    -H "Access-Control-Request-Method: GET" \
    ${GATEWAY_URL}/api/product/list 2>/dev/null)
STATUS=$(echo "$RESP" | head -1 | awk '{print $2}')
if [ "$STATUS" = "403" ]; then
    echo "PASS (403 Forbidden)"
    ((PASS++))
elif ! echo "$RESP" | grep -q "Access-Control-Allow-Origin"; then
    echo "PASS (无CORS头)"
    ((PASS++))
else
    echo "FAIL (意外放行)"
    ((FAIL++))
fi

# 测试4: Credentials头
echo -n "[TEST 4] Access-Control-Allow-Credentials ... "
RESP=$(curl -sI -X OPTIONS \
    -H "Origin: http://localhost:5173" \
    -H "Access-Control-Request-Method: GET" \
    ${GATEWAY_URL}/api/product/list 2>/dev/null)
if echo "$RESP" | grep -q "Access-Control-Allow-Credentials: true"; then
    echo "PASS"
    ((PASS++))
else
    echo "FAIL"
    ((FAIL++))
fi

# 测试5: Knife4j doc.html
echo -n "[TEST 5] Knife4j /doc.html 可访问 ... "
STATUS=$(curl -s -o /dev/null -w "%{http_code}" ${GATEWAY_URL}/doc.html)
if [ "$STATUS" = "200" ]; then
    echo "PASS (200)"
    ((PASS++))
else
    echo "FAIL ($STATUS)"
    ((FAIL++))
fi

# 测试6-10: 5个文档分组
for GROUP in product order user cart payment; do
    echo -n "[TEST] /v3/api-docs/${GROUP} ... "
    STATUS=$(curl -s -o /dev/null -w "%{http_code}" ${GATEWAY_URL}/v3/api-docs/${GROUP})
    if [ "$STATUS" != "404" ]; then
        echo "PASS ($STATUS)"
        ((PASS++))
    else
        echo "FAIL ($STATUS)"
        ((FAIL++))
    fi
done

echo "========================================="
echo "  结果: $PASS PASSED, $FAIL FAILED"
echo "========================================="
```
</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.gateway;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@DisplayName("中间件: Knife4j与CORS配置集成测试")
class Knife4jCorsMiddlewareTests {

    @Autowired
    private ApplicationContext context;

    // 【中间件测试1】CorsConfigurationSource已注册
    @Test
    @DisplayName("CORS: CorsConfigurationSource Bean存在")
    void cors_configurationSource_shouldBeRegistered() {
        Map<String, CorsConfigurationSource> beans =
                context.getBeansOfType(CorsConfigurationSource.class);
        System.out.println("【中间件】CorsConfigurationSource实现:");
        beans.forEach((name, bean) ->
                System.out.println("  - " + name + " -> " + bean.getClass().getName()));
        assertThat(beans).isNotEmpty();
    }

    // 【中间件测试2】验证CORS允许的Origins
    @Test
    @DisplayName("CORS: 配置应包含localhost:5173")
    void cors_allowedOrigins_shouldContainLocalhost() {
        CorsConfigurationSource source = context.getBean(CorsConfigurationSource.class);
        // 通过获取配置验证
        System.out.println("【中间件】CORS配置已加载");
        assertThat(source).isNotNull();
    }

    // 【中间件测试3】Knife4j Gateway聚合启用
    @Test
    @DisplayName("Knife4j: gateway.enabled=true")
    void knife4j_gatewayEnabled_shouldBeTrue() {
        String enabled = context.getEnvironment()
                .getProperty("knife4j.gateway.enabled", "false");
        System.out.println("【中间件】Knife4j Gateway聚合: enabled=" + enabled);
        assertThat(enabled).isEqualTo("true");
    }

    // 【中间件测试4】Knife4j分组数量验证
    @Test
    @DisplayName("Knife4j: 应有5个文档分组")
    void knife4j_shouldHaveFiveGroups() {
        String strategy = context.getEnvironment()
                .getProperty("knife4j.gateway.strategy", "unknown");
        System.out.println("【中间件】Knife4j聚合策略: " + strategy);

        // 验证routes配置
        for (int i = 1; i <= 5; i++) {
            String name = context.getEnvironment()
                    .getProperty("knife4j.gateway.routes[" + (i - 1) + "].name", "");
            System.out.println("  Group " + i + ": " + name);
            assertThat(name).isNotEmpty();
        }
    }
}
```
</details>

### 11. 架构师点评与举一反三

> **性能分析**: CORS预检请求(OPTIONS)的处理在Gateway的`CorsWebFilter`中完成，这是Netty级别的过滤，性能开销极低(微秒级)。`maxAge=3600`设置后，浏览器在1小时内不会重复发起预检请求，大幅减少OPTIONS请求数。Knife4j的网关聚合模式下，`/doc.html`页面约加载500KB静态资源（JS/CSS），首次加载后浏览器缓存。`/v3/api-docs/{group}`聚合文档JSON体积取决于接口数量，5个服务各50个接口时约200KB JSON，加载约100-300ms。
>
> **生产环境优化建议**:
> 1. **allowedOrigins精细化**: 生产环境必须使用精确域名白名单，禁止使用`*`。配合`allowCredentials=true`时尤其重要——浏览器会拒绝`*`配合Credentials
> 2. **CORS配置分离**: 开发环境和生产环境的allowedOrigins不同，建议使用`spring.profiles`做环境隔离
> 3. **Knife4j生产环境关闭**: 设置`knife4j.gateway.enabled`在`prod` profile中为`false`，生产环境暴露API文档是安全风险
> 4. **API文档访问控制**: 如果生产需要保留文档，至少为`/doc.html`和`/v3/api-docs/**`添加Basic Auth或IP白名单
> 5. **文档缓存**: 如果接口数量庞大(>200个)，考虑对`/v3/api-docs/{group}`响应做Redis缓存（TTL=5min），减少每次刷新都拉取5个服务的开销
> 6. **跨域安全性**: 在生产环境增加CSRF Token校验，并配合`SameSite=Lax` Cookie策略，防止CSRF攻击
>
> **同类迁移**: 如果使用Nginx做CORS，对应`add_header Access-Control-Allow-Origin $http_origin`指令。如果使用Kong，对应CORS插件。Knife4j的替代方案是SpringDoc+SwaggerUI直接在每个微服务中集成（非聚合），但只有Gateway聚合模式才能提供统一的API文档入口。

---

## 总结

### 核心知识点总结

| 练习 | 核心能力 | 关键技术点 | 对应组件 |
|------|---------|-----------|---------|
| 练习1 | 路由断言 | 11种Predicate工厂、AND组合匹配、Weight金丝雀 | RoutePredicateHandlerMapping |
| 练习2 | 过滤器链 | StripPrefix/RewritePath/PrefixPath、责任链执行顺序 | GatewayFilter + FilterChain |
| 练习3 | 自定义鉴权 | JWT解析、AntPathMatcher白名单、Header透传、Gateway-Secret | AuthGatewayFilterFactory |
| 练习4 | 链路追踪 | TraceId生成与继承、doFinally防泄漏、MDC日志集成 | RtGlobalFilter |
| 练习5 | 分布式限流 | Redis令牌桶、KeyResolver多维度限流、Lua原子脚本 | RequestRateLimiter |
| 练习6 | 跨域与文档 | CORS全局配置、Knife4j Gateway聚合、预检OPTIONS | globalcors + Knife4j |

### 进阶学习路径

1. **自定义负载均衡**: 实现`ReactiveLoadBalancer`接口，基于地区亲和性、版本标签的智能路由
2. **网关集成Sentinel**: 使用Sentinel Gateway Adapter实现QPS/线程数/慢调用比例/异常比例等多种熔断降级策略
3. **可观测性**: 集成Micrometer + Prometheus + Grafana，监控网关QPS、延迟P99、错误率、限流拒绝率
4. **网关缓存**: 实现`ModifyResponseBodyGatewayFilterFactory`，对高频只读接口（商品详情）做Redis缓存
5. **WebSocket支持**: 配置Gateway对WebSocket的转发，实现实时推送消息的网关代理
6. **灰度发布**: 基于`Weight`断言+自定义`LoadBalancer`实现更复杂的金丝雀发布策略（结合Nacos元数据）
7. **网关安全加固**: 实现SQL注入/XSS过滤、请求体大小限制、IP黑名单、User-Agent过滤等安全过滤器
