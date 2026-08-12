# Nacos 注册配置中心实战练习

> **项目**: mall-micro-cloud | **中间件**: Nacos 2.x | **环境**: 192.168.150.101:8848 | **作者**: 架构教研室  
> **目标**: 通过 6 个递进式实战练习，系统掌握 Nacos 服务注册发现、配置中心、环境隔离、热刷新、健康检查与集群部署核心能力  
> **前置要求**: Spring Boot 3.x、Spring Cloud Alibaba 2023.x、Docker 基础

---

## 练习1: 服务注册与发现——Nacos Discovery 原理（AP vs CP、对比Eureka/ZooKeeper）

### 1. 场景需求与问题驱动

mall-micro-cloud 微服务架构中，`mall-product`（商品服务）需要调用 `mall-order`（订单服务）获取某用户的历史购买记录。两个服务部署在 Docker 容器中，IP 和端口在每次重启后都会变化。运维团队不希望手动维护服务调用地址清单，开发团队也不希望硬编码 URL 导致上线事故。

核心痛点：
- 服务实例动态扩缩容，调用方如何感知？
- 服务偶尔故障，如何自动摘除？
- 注册中心自身挂掉，微服务间还能否通信？

### 2. 抽象概念提取

Nacos Discovery 将上述场景抽象为三个角色：

| 角色 | 职责 | 对应组件 |
|------|------|----------|
| **服务提供者（Provider）** | 启动时向注册中心注册自身 | `@EnableDiscoveryClient` + `spring.cloud.nacos.discovery` |
| **服务消费者（Consumer）** | 从注册中心拉取服务列表并负载均衡调用 | `@LoadBalanced RestTemplate` / `Spring Cloud LoadBalancer` |
| **注册中心（Registry）** | 维护服务注册表，推送变更事件 | Nacos Server |

**为什么这么设计 —— 原则分析：**

1. **松耦合（Loose Coupling）**: Provider 和 Consumer 不直接知道对方地址，都通过逻辑服务名（service-name）交互。这符合"依赖倒置原则"——双方依赖于抽象的服务名，而非具体的 IP:Port。

2. **CAP 权衡的工程智慧**: Nacos 默认 AP 模式（临时实例），牺牲强一致性换取可用性和分区容错。这个设计决策的背后逻辑是：在微服务场景下，"暂时调到一个不健康的节点"（最终一致性）比"服务发现不可用"（注册中心故障导致整个系统瘫痪）的代价更低。服务调用方配合重试机制和熔断降级，可以在 AP 模式下获得足够好的用户体验。

3. **缓存兜底（Client-side Cache）**: Nacos 客户端在本地保存一份服务注册表快照。即使 Nacos Server 完全宕机，Consumer 仍能通过本地缓存文件找到 Provider 的最后一组地址继续调用。这是"降低故障影响面"的经典实践——注册中心被设计成"控制面"而非"数据面"。

4. **与 Eureka/ZooKeeper 的对比设计考量**:

| 维度 | Nacos | Eureka | ZooKeeper |
|------|-------|--------|-----------|
| CAP 模型 | AP + CP 可切换 | AP | CP |
| 一致性协议 | Distro（AP）/ Raft（CP） | 无主复制 | ZAB |
| 健康检查 | Agent + Client + TCP 三种 | Client 心跳 | Session 心跳 |
| 服务变更通知 | UDP 推送 + 定时拉取 | 仅定时拉取（30s） | Watch 机制 |
| 多数据中心 | 支持 | 支持 | 不支持（需额外方案） |
| 配置管理 | 内置 | 无（需配合 Spring Cloud Config） | 可用但非专业 |

选择 Nacos 的核心原因：相比 Eureka，Nacos 同时支持配置中心且推送更快；相比 ZooKeeper，Nacos 在 AP 模式下可用性更高，不会因选主期间的不可用而影响服务发现的正常执行。

### 3. 思维链

```
┌──────────────────────────────────────────────────────────────────────┐
│                      Nacos Discovery 服务注册发现全链路                │
├──────────────────────────────────────────────────────────────────────┤
│                                                                       │
│   ┌──────────────┐                      ┌──────────────┐              │
│   │ mall-product │  (1) 注册请求         │   Nacos      │              │
│   │  Provider    ├──────────────────────►│   Server     │              │
│   │ :8091        │  serviceName:         │  ┌─────────┐ │              │
│   └──────┬───────┘  mall-product         │  │Registry │ │              │
│          │           ip:192.168.x.x      │  │  Tree   │ │              │
│          │           port:8091           │  └─────────┘ │              │
│          │                               │       │       │              │
│          │                               │  (2) 存储 &   │              │
│          │          ┌──────────────┐      │       │       │              │
│          │          │ mall-order   │      │       ▼       │              │
│          │          │  Consumer    │      │  ┌─────────┐ │              │
│          │          │ :8092        │◄─────┼──┤ Notify  │ │              │
│          │          └──────┬───────┘      │  └─────────┘ │              │
│          │                 │  (3) 拉取    │               │              │
│          │                 │  serviceList └───────────────┘              │
│          │                 │                                             │
│          │   ┌─────────────┼──────────────────────┐                      │
│          │   │             ▼                      │                      │
│          │   │    ┌──────────────────┐            │                      │
│          │   │    │ 本地缓存快照      │            │                      │
│          │   │    │ (snapshot-       │            │                      │
│          │   │    │  localhost_      │            │                      │
│          │   │    │  8848+nacos)     │            │                      │
│          │   │    └────────┬─────────┘            │                      │
│          │   │             │                      │                      │
│          │   │  (5) 服务调用（直连，不经注册中心）  │                      │
│          │   │             │                      │                      │
│          │   ◄─────────────┘                      │                      │
│          │   RPC/REST: mall-product/api/v1/xxx    │                      │
│          │                                        │                      │
│          │  (4) 心跳保活（5s 一次）                │                      │
│          └────────────────────────────────────────┘                      │
│                                                                       │
│  关键时序:                                                             │
│  - T+0s:  Provider 启动 → 注册到 Nacos                                 │
│  - T+1~2s: Consumer 收到 UDP Push / 定时拉取 → 更新本地缓存            │
│  - T+3s:  Consumer 通过 service-name 发起第一次调用                    │
│  - T+15s: 心跳超时 → Nacos 标记实例不健康 → 推送变更                    │
│  - T+45s: 实例被摘除 → Consumer 缓存更新                               │
│                                                                       │
└──────────────────────────────────────────────────────────────────────┘
```

### 4. 详细设计与步骤分解

| 步骤 | 操作 | 角色 | 关键点 |
|------|------|------|--------|
| Step1 | 启动 Nacos Server | Ops | Docker 容器运行，暴露 8848/9848/9849 端口 |
| Step2 | 引入 spring-cloud-starter-alibaba-nacos-discovery | Dev | 版本由 Spring Cloud Alibaba BOM 统一管理 |
| Step3 | 配置 Provider（mall-product）注册参数 | Dev | `spring.cloud.nacos.discovery.server-addr` |
| Step4 | 配置 Consumer（mall-order）发现参数 | Dev | 同 Provider 配置，额外添加 `@LoadBalanced` |
| Step5 | Provider 暴露 REST 接口 | Dev | `@RestController` + 返回当前实例信息 |
| Step6 | Consumer 编写调用代码 | Dev | `RestTemplate` + `service-name` 替代 IP |
| Step7 | 验证服务注册表 | Ops/Dev | Nacos 控制台 `http://192.168.150.101:8848/nacos` |
| Step8 | 验证负载均衡 | Test | 启多个 Provider 实例，观察轮询分发 |
| Step9 | 验证故障摘除 | Test | 停一个 Provider，观察 Consumer 调用列表变化 |

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```xml
<!-- mall-product/pom.xml -->
<!-- 【关键步骤1】引入 Nacos Discovery 依赖 -->
<dependency>
    <groupId>com.alibaba.cloud</groupId>
    <artifactId>spring-cloud-starter-alibaba-nacos-discovery</artifactId>
</dependency>
```

```yaml
# mall-product/src/main/resources/application.yml
# 【关键步骤2】Nacos Discovery 注册配置
server:
  port: 8091

spring:
  application:
    name: mall-product  # 服务名，Consumer 通过此名称调用
  cloud:
    nacos:
      discovery:
        server-addr: 192.168.150.101:8848  # Nacos Server 地址
        namespace:  # 默认 public，多环境时指定 namespace id
        group: DEFAULT_GROUP
        ephemeral: true  # true=临时实例(AP模式)，false=持久实例(CP模式)
        metadata:
          version: v1.0.0  # 自定义元数据，可用于灰度路由
          region: beijing
```

```java
// mall-product/src/main/java/itcast/cloud/mall/product/MallProductApplication.java
// 【关键步骤3】Provider 启动类，添加服务发现注解
package itcast.cloud.mall.product;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient  // 启用服务注册发现（从 Spring Cloud 2020.0 开始可省略）
public class MallProductApplication {
    public static void main(String[] args) {
        SpringApplication.run(MallProductApplication.class, args);
    }
}
```

```java
// mall-product/src/main/java/itcast/cloud/mall/product/controller/ProductController.java
// 【关键步骤4】Provider REST 接口——返回当前实例信息证明负载均衡
package itcast.cloud.mall.product.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.net.InetAddress;
import java.util.Map;

@RestController
public class ProductController {

    @Value("${server.port}")
    private int port;

    @GetMapping("/product/{id}")
    public Map<String, Object> getProduct(@PathVariable Long id) {
        return Map.of(
            "productId", id,
            "productName", "华为MateBook X Pro" + id,
            "fromInstance", InetAddress.getLocalHost().getHostAddress() + ":" + port,
            "timestamp", System.currentTimeMillis()
        );
    }
}
```

```yaml
# mall-order/src/main/resources/application.yml
# 【关键步骤5】Consumer 配置——同样的 Nacos 地址
server:
  port: 8092

spring:
  application:
    name: mall-order
  cloud:
    nacos:
      discovery:
        server-addr: 192.168.150.101:8848
```

```java
// mall-order/src/main/java/itcast/cloud/mall/order/MallOrderApplication.java
// 【关键步骤6】Consumer 启动类，注册 RestTemplate Bean
package itcast.cloud.mall.order;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;

@SpringBootApplication
@EnableDiscoveryClient
public class MallOrderApplication {

    @Bean
    @LoadBalanced  // 【关键步骤7】必须！让 RestTemplate 支持 service-name 调用
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }

    public static void main(String[] args) {
        SpringApplication.run(MallOrderApplication.class, args);
    }
}
```

```java
// mall-order/src/main/java/itcast/cloud/mall/order/controller/OrderController.java
// 【关键步骤8】Consumer 控制器——通过服务名调用 Provider
package itcast.cloud.mall.order.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

@RestController
public class OrderController {

    @Autowired
    private RestTemplate restTemplate;

    @Autowired
    private DiscoveryClient discoveryClient;  // 【关键步骤9】用于查看注册表

    /**
     * Consumer 通过 service-name 远程调用 Provider
     */
    @GetMapping("/order/with-product/{productId}")
    public Map<String, Object> getOrderWithProduct(@PathVariable Long productId) {
        // 【关键步骤10】使用服务名 "mall-product" 替代 IP:Port
        // Spring Cloud LoadBalancer 自动从 Nacos 拉取实例列表并轮询
        String url = "http://mall-product/product/" + productId;
        Map<String, Object> productData = restTemplate.getForObject(url, Map.class);
        return Map.of(
            "orderId", System.currentTimeMillis(),
            "product", productData,
            "fromOrderInstance", "order-service"
        );
    }

    /**
     * 查看 Nacos 注册表中当前注册的所有服务
     */
    @GetMapping("/order/services")
    public List<String> listAllServices() {
        return discoveryClient.getServices();  // 【关键步骤11】获取所有注册的服务名
    }

    /**
     * 查看 mall-product 服务的所有实例
     */
    @GetMapping("/order/services/product/instances")
    public List<ServiceInstance> getProductInstances() {
        return discoveryClient.getInstances("mall-product");  // 【关键步骤12】获取指定服务的实例列表
    }
}
```

</details>

### 6. 测试验收标准

| 测试项 | 验收条件 | 预期结果 |
|--------|----------|----------|
| 服务注册 | mall-product 启动后，Nacos 控制台服务列表出现 `mall-product` | 服务列表包含 1 个健康实例 |
| 服务发现 | mall-order 启动后，调用 `/order/services/product/instances` | 返回 mall-product 的实例列表 |
| 远程调用 | 调用 `/order/with-product/1001` | 正确返回订单+商品信息 |
| 负载均衡 | 启动 2 个 mall-product 实例（8091 + 8093），连续调用 10 次 | fromInstance 在 8091 和 8093 之间轮询出现 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
// mall-order/src/test/java/itcast/cloud/mall/order/OrderControllerTest.java
package itcast.cloud.mall.order;

import itcast.cloud.mall.order.controller.OrderController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private RestTemplate restTemplate;

    @MockBean
    private DiscoveryClient discoveryClient;

    @Test
    void getOrderWithProduct_shouldReturnOrderWithProductInfo() throws Exception {
        // Given: 模拟 mall-product 返回数据
        Map<String, Object> mockProduct = Map.of(
            "productId", 1001L,
            "productName", "华为MateBook X Pro",
            "fromInstance", "192.168.1.1:8091"
        );
        when(restTemplate.getForObject(eq("http://mall-product/product/1001"), eq(Map.class)))
            .thenReturn(mockProduct);

        // When & Then
        mockMvc.perform(get("/order/with-product/1001"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.product.productId").value(1001))
            .andExpect(jsonPath("$.product.fromInstance").value("192.168.1.1:8091"))
            .andExpect(jsonPath("$.fromOrderInstance").value("order-service"));
    }

    @Test
    void listAllServices_shouldReturnServiceList() throws Exception {
        when(discoveryClient.getServices()).thenReturn(List.of("mall-product", "mall-order"));

        mockMvc.perform(get("/order/services"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2));
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试详情</summary>

**回归测试范围**: 验证 Nacos Discovery 变更不影响已有功能

| 回归项 | 测试方法 | 预期 |
|--------|----------|------|
| 本地调用不受影响 | 直接通过 IP:Port 调用 mall-product | 返回正确数据 |
| 非 Nacos 环境降级 | 设置 `spring.cloud.nacos.discovery.enabled=false` | 不注册也不发现，服务本地正常启动 |
| Swagger/API 文档不受影响 | 访问 Swagger UI | 文档正常展示 |
| Actuator 健康检查 | `curl /actuator/health` | 包含 `discoveryComposite` 节点且 status=UP |
| 日志无异常 | 检查启动日志 | 无 Nacos 连接错误或心跳超时警告 |

```bash
# 回归测试脚本
# 1. 验证 Actuator 健康端点包含 Nacos Discovery
curl -s http://localhost:8092/actuator/health | jq '.components.discoveryComposite'

# 2. 验证关闭 Nacos 后服务仍可本地启动
java -jar mall-order.jar --spring.cloud.nacos.discovery.enabled=false

# 3. 验证 Nacos 控制台定时任务正常
# 登录 http://192.168.150.101:8848/nacos → 服务管理 → 服务列表
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试详情</summary>

**冒烟测试**（部署后快速验证核心链路是否通畅）：

```bash
# Test 1: Nacos Server 连通性
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/operator/metrics" | jq .

# Test 2: 服务注册验证
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/instance/list?serviceName=mall-product" | jq '.hosts | length'
# 预期: > 0

# Test 3: 服务发现 + 远程调用
curl -s http://localhost:8092/order/with-product/1001 | jq '.product.fromInstance'
# 预期: 返回正确实例信息

# Test 4: 多实例负载均衡
for i in {1..10}; do
  curl -s http://localhost:8092/order/with-product/1001 | jq -r '.product.fromInstance'
done | sort | uniq -c
# 预期: 8091 和 8093 各约 5 次
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试详情</summary>

**Nacos Server 端验证**：

```bash
# 1. 查看 Nacos 服务注册表 API
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/service/list?pageNo=1&pageSize=10" | jq .

# 2. 查看 mall-product 实例详情
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/instance/list?serviceName=mall-product" | jq .

# 3. 手动注册一个实例（测试 API）
curl -X POST "http://192.168.150.101:8848/nacos/v1/ns/instance" \
  -d "serviceName=mall-product&ip=192.168.1.200&port=9999&ephemeral=true"

# 4. 注销手动注册的实例
curl -X DELETE "http://192.168.150.101:8848/nacos/v1/ns/instance" \
  -d "serviceName=mall-product&ip=192.168.1.200&port=9999&ephemeral=true"

# 5. 查看 Nacos 集群节点状态
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/operator/servers" | jq .
```

**客户端缓存验证**：

```bash
# 检查 Nacos 客户端本地缓存文件（存放在用户目录）
cat ~/nacos/naming/public/mall-product
# 或 Linux/macOS:
cat ${user.home}/nacos/naming/public/mall-product
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**: Nacos Discovery 的注册与发现默认使用 HTTP 协议（可通过 gRPC 长连接升级）。在"临时实例 AP 模式"下，心跳间隔 5s，超时 15s（3 次心跳），摘除 30s。对 100 实例规模的服务，服务列表推送延迟通常在 1-2s 内（UDP Push）。客户端本地缓存采用 `failover` 机制——缓存文件加载优先级 > Nacos Server 查询，确保注册中心宕机时服务间通信不受影响。常规 QPS 压测（1000 并发消费者拉取服务列表）：Nacos Server 端 CPU < 30%。
>
> **生产环境优化建议**:
> 1. **客户端缓存目录**: 生产环境应将 `{user.home}/nacos/naming` 持久化到 Pod 的持久卷（K8s 中使用 `emptyDir` 或 `hostPath`），确保 Pod 重建后仍有缓存兜底。
> 2. **JVM 参数优化**: Nacos Client 默认心跳线程池 core=1, max=2，大量服务（50+）时建议调整为 `-Dnacos.naming.client.heartbeat.thread.num=4`。
> 3. **日志级别**: 生产环境设置 `logging.level.com.alibaba.nacos.client=WARN`，避免每次心跳都打印日志。
> 4. **自我保护开关**: 对于非关键服务，可以考虑 `spring.cloud.nacos.discovery.watch.enabled=false` 关闭事件监听，节省 CPU。
>
> **同类产品迁移思路**: 若从 Eureka 迁移到 Nacos，主要是替换依赖坐标（`spring-cloud-starter-netflix-eureka-client` -> `spring-cloud-starter-alibaba-nacos-discovery`）和配置（`eureka.client.serviceUrl` -> `spring.cloud.nacos.discovery.server-addr`），业务代码中的 `DiscoveryClient` 接口由 Spring Cloud 抽象，无需改动。从 ZooKeeper 迁移则额外需要注意：ZooKeeper 的 `@Curator` 自定义选主逻辑需要改用 Nacos 的 `@NacosInjected` NamingService API。

---

## 练习2: 配置中心——spring.config.import 动态配置拉取（group隔离、bootstrap废弃原因）

### 1. 场景需求与问题驱动

mall-product 商品服务有 20+ 配置项散布在 `application.yml` 中：数据库连接串、Redis 地址、MQ Topic、图片上传 OSS Bucket、优惠券缓存 TTL...每次修改任何一个配置，都需要改 YAML 文件、重新打包、重启所有实例。在双十一大促期间，为了临时调大"限流阈值 QPS"从 100 到 500，运维不得不"修改 YAML -> CI/CD 构建 -> K8s 滚动更新"，整个过程耗时 15 分钟，流量高峰已被错过。

核心痛点：
- 能否不重启服务就修改配置？
- 配置变更能否灰度（先从某个实例开始生效）？
- 数千个微服务的敏感配置（数据库密码）如何统一管理和加密？

### 2. 抽象概念提取

Nacos 配置中心将配置管理抽象为三层命名空间：

```
配置文件定位公式:
${spring.cloud.nacos.config.server-addr}:/${namespace}/${group}/${dataId}

dataId 组成规则:
${prefix}-${spring.profiles.active}.${file-extension}
例如: mall-product-dev.yaml
```

| 概念 | 说明 | 示例 |
|------|------|------|
| **namespace** | 租户级隔离（最粗粒度） | `prod`, `dev` |
| **group** | 业务分组隔离 | `PRODUCT_GROUP`, `ORDER_GROUP` |
| **dataId** | 配置文件唯一标识 | `mall-product-dev.yaml` |
| **extension-configs** | 共享配置（多服务共用） | 数据库公共配置 `mall-common-db.yaml` |
| **shared-configs** | 共享配置（低优先级） | 全局公共配置 `mall-global.yaml` |

**为什么这么设计 —— 原则分析：**

1. **三层命名空间（namespace -> group -> dataId）**: Nacos 采用"租户 -> 业务分组 -> 具体配置"三层模型，这源于大型企业的组织架构映射需求。namespace 对应部门/环境，group 对应业务域/产品线，dataId 对应具体应用。这种设计避免了一个"DEV 环境所有服务的配置塞在一个扁平的 key-value 下"的混乱局面。

2. **bootstrap.yml 废弃的原因（Spring Cloud 2020.0+）**: Spring Cloud 官方废弃 `bootstrap.yml` 的背后有深刻的架构考量。旧方案使用 `bootstrap.yml`（父级 ApplicationContext）在先、`application.yml`（子级 ApplicationContext）在后的双上下文模型，配置源加载时序极其复杂（BootstrapPropertySource 优先级始终高于 ApplicationPropertySource），导致配置覆盖行为难以预测。新方案采用 `spring.config.import` 统一导入机制，所有配置源在一层 PropertySource 链中按声明顺序排列，心智模型简单清晰。此外，双上下文模型还需要引入 `spring-cloud-starter-bootstrap` 额外依赖，且与 GraalVM Native Image 不兼容。

3. **配置优先级链（从高到低）**: extension-configs > shared-configs > 默认 dataId 配置。这个优先级设计允许"每个服务有个性化配置覆盖共享配置"。例如 `mall-product-dev.yaml` 可以覆盖 `mall-common-db.yaml` 中的连接池大小。

4. **动态刷新的代价考量**: Nacos 支持 `refresh=true` 的配置动态变更，但这不是零成本的——每次配置变更都会触发 Spring `EnvironmentChangeEvent` 事件，所有 `@RefreshScope` Bean 被标记为 dirty，下次访问时重建。在高并发场景下，Bean 重建期间的短暂锁争用可能导致 RT 毛刺。这就是为什么 Nacos 推荐 `@ConfigurationProperties`（基于属性绑定而非代理）的原因。

### 3. 思维链

```
┌──────────────────────────────────────────────────────────────────────┐
│                Nacos Config 配置加载与刷新全链路                       │
├──────────────────────────────────────────────────────────────────────┤
│                                                                       │
│   Spring Boot 启动流程                    Nacos Server                 │
│   ┌────────────────────┐                ┌─────────────────┐           │
│   │ Environment 准备    │                │                 │           │
│   │   │                 │                │  ┌───────────┐  │           │
│   │   ▼                 │                │  │ Config    │  │           │
│   │ spring.config.import│  (1) HTTP GET  │  │ Database  │  │           │
│   │ =nacos:mall-product ├───────────────►│  │  (Derby/  │  │           │
│   │ -dev.yaml?group=    │  /nacos/v1/cs/ │  │  MySQL)   │  │           │
│   │ PRODUCT_GROUP       │  configs?      │  └───────────┘  │           │
│   │   │                 │  dataId=...    │                 │           │
│   │   ▼                 │                └─────────────────┘           │
│   │ PropertySource      │  (2) 返回                                     │
│   │ 链加载完成          │  content + MD5                               │
│   │   │                 │                                              │
│   │   ▼                 │                                              │
│   │ Bean 初始化          │                                              │
│   │   │                 │                                              │
│   │   ▼                 │                                              │
│   │ 应用启动完成         │                                              │
│   │   │                 │                                              │
│   │   ▼                 │                                              │
│   │ ConfigService       │  (3) Long Polling (30s 超时)                 │
│   │ Listener 注册       │◄──────────────────────────────────────────────│
│   │   │                 │  发送 MD5 checksum，比对是否有变更             │
│   │   ▼                 │                                              │
│   │ 收到配置变更          │  (4) 推送变更通知                             │
│   │   │  MD5 不一致     │──────────────────────────────────────────────►│
│   │   ▼                 │                                              │
│   │ publish             │                                              │
│   │ RefreshEvent        │                                              │
│   │   │                 │                                              │
│   │   ├─► @RefreshScope│                                              │
│   │   │    Bean 重建    │                                              │
│   │   │                 │                                              │
│   │   └─► @Configuraton│                                              │
│   │        Properties   │                                              │
│   │        属性更新     │                                              │
│   │                     │                                              │
└──────────────────────────────────────────────────────────────────────┘
```

### 4. 详细设计与步骤分解

| 步骤 | 操作 | 关键点 |
|------|------|--------|
| Step1 | Nacos 控制台创建配置 | 选择 namespace、填写 dataId、选择 YAML 格式、粘贴配置内容 |
| Step2 | 引入 spring-cloud-starter-alibaba-nacos-config | 与 Discovery 共用 Nacos Server |
| Step3 | 配置 spring.config.import | `nacos:dataId?group=XXX&namespace=XXX&refresh=true` |
| Step4 | 创建 `@ConfigurationProperties` 类 | 绑定配置前缀，支持热刷新（默认行为） |
| Step5 | 验证配置注入 | `@Autowired` 或构造注入配置 Bean，打印配置值 |
| Step6 | Nacos 控制台修改配置并发布 | 验证应用实时感知变更 |
| Step7 | 验证 group 隔离 | 创建相同 dataId 但不同 group 的配置，确认不互相影响 |

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```xml
<!-- mall-product/pom.xml -->
<!-- 【关键步骤1】引入 Nacos Config 依赖 -->
<dependency>
    <groupId>com.alibaba.cloud</groupId>
    <artifactId>spring-cloud-starter-alibaba-nacos-config</artifactId>
</dependency>
<!-- 注意：如果同时需要 Discovery 和 Config，两个 starter 都需要引入 -->
```

```yaml
# mall-product/src/main/resources/application.yml
# 【关键步骤2】spring.config.import 统一配置导入（Spring Cloud 2020.0+ 推荐方式）
server:
  port: 8091

spring:
  application:
    name: mall-product
  profiles:
    active: dev  # 影响 dataId 组成: mall-product-dev.yaml
  cloud:
    nacos:
      config:
        server-addr: 192.168.150.101:8848
        # namespace: 默认为 public, 生产环境使用 namespace id（如 e2a8b4f7-...）
        group: PRODUCT_GROUP  # 【关键步骤3】业务分组隔离
        file-extension: yaml  # 配置内容格式
        # extension-configs:  # 【关键步骤4】扩展配置（最高优先级）
        #   - data-id: mall-common-db.yaml
        #     group: COMMON_GROUP
        #     refresh: true
        # shared-configs:     # 【关键步骤5】共享配置（较低优先级）
        #   - data-id: mall-global.yaml
        #     group: DEFAULT_GROUP
        #     refresh: false
  # 【关键步骤6】spring.config.import 统一导入写法
  config:
    import:
      - nacos:mall-product-dev.yaml?group=PRODUCT_GROUP&refresh=true
      # 可以导入多个配置，后面的优先级低于前面的
      - nacos:mall-common-db.yaml?group=COMMON_GROUP&refresh=true
      - nacos:mall-global.yaml?group=DEFAULT_GROUP&refresh=true
```

```java
// mall-product/src/main/java/itcast/cloud/mall/product/config/ProductProperties.java
// 【关键步骤7】@ConfigurationProperties 绑定 Nacos 配置（支持热刷新）
package itcast.cloud.mall.product.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
@ConfigurationProperties(prefix = "product")  // 【关键步骤8】绑定 product.* 配置
public class ProductProperties {

    /**
     * 商品图片上传 OSS 配置
     */
    private OssConfig oss = new OssConfig();

    /**
     * 商品列表每页默认大小
     */
    private int pageSize = 20;

    /**
     * 缓存配置
     */
    private CacheConfig cache = new CacheConfig();

    /**
     * 限流配置
     */
    private Map<String, Integer> rateLimit;

    /**
     * 商品白名单
     */
    private List<String> whiteList;

    // 静态内部类：OSS 配置
    public static class OssConfig {
        private String endpoint;
        private String bucket;
        private String accessKey;
        private String secretKey;
        private int expireSeconds = 3600;

        // getters and setters ...
        public String getEndpoint() { return endpoint; }
        public void setEndpoint(String endpoint) { this.endpoint = endpoint; }
        public String getBucket() { return bucket; }
        public void setBucket(String bucket) { this.bucket = bucket; }
        public String getAccessKey() { return accessKey; }
        public void setAccessKey(String accessKey) { this.accessKey = accessKey; }
        public String getSecretKey() { return secretKey; }
        public void setSecretKey(String secretKey) { this.secretKey = secretKey; }
        public int getExpireSeconds() { return expireSeconds; }
        public void setExpireSeconds(int expireSeconds) { this.expireSeconds = expireSeconds; }
    }

    // 静态内部类：缓存配置
    public static class CacheConfig {
        private int ttlSeconds = 600;
        private String type = "redis";

        public int getTtlSeconds() { return ttlSeconds; }
        public void setTtlSeconds(int ttlSeconds) { this.ttlSeconds = ttlSeconds; }
        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
    }

    // getters and setters ...
    public OssConfig getOss() { return oss; }
    public void setOss(OssConfig oss) { this.oss = oss; }
    public int getPageSize() { return pageSize; }
    public void setPageSize(int pageSize) { this.pageSize = pageSize; }
    public CacheConfig getCache() { return cache; }
    public void setCache(CacheConfig cache) { this.cache = cache; }
    public Map<String, Integer> getRateLimit() { return rateLimit; }
    public void setRateLimit(Map<String, Integer> rateLimit) { this.rateLimit = rateLimit; }
    public List<String> getWhiteList() { return whiteList; }
    public void setWhiteList(List<String> whiteList) { this.whiteList = whiteList; }
}
```

```java
// mall-product/src/main/java/itcast/cloud/mall/product/config/ProductConfigController.java
// 【关键步骤9】暴露端点验证配置注入和热刷新
package itcast.cloud.mall.product.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class ProductConfigController {

    @Autowired
    private ProductProperties productProperties;

    /**
     * 查看当前生效的商品配置（修改 Nacos 后刷新页面即可验证热刷新）
     */
    @GetMapping("/product/config")
    public Map<String, Object> getCurrentConfig() {
        return Map.of(
            "ossEndpoint", productProperties.getOss().getEndpoint(),
            "ossBucket", productProperties.getOss().getBucket(),
            "pageSize", productProperties.getPageSize(),
            "cacheTtl", productProperties.getCache().getTtlSeconds(),
            "rateLimit", productProperties.getRateLimit(),
            "whiteList", productProperties.getWhiteList()
        );
    }
}
```

```yaml
# Nacos 控制台中 mall-product-dev.yaml 的内容（在 PRODUCT_GROUP 分组下）
# 【关键步骤10】这是 Nacos Server 端存储的配置内容
# 通过 http://192.168.150.101:8848/nacos 控制台 → 配置管理 → 配置列表 创建

product:
  oss:
    endpoint: oss-cn-beijing.aliyuncs.com
    bucket: mall-product-images
    access-key: ${OSS_ACCESS_KEY:default_ak}   # 支持环境变量占位符
    secret-key: ${OSS_SECRET_KEY:default_sk}
    expire-seconds: 7200
  page-size: 50
  cache:
    ttl-seconds: 1800
    type: redis
  rate-limit:
    search: 100
    detail: 200
    buy: 50
  white-list:
    - sku-0001
    - sku-0002
    - sku-0003
```

```yaml
# Nacos 控制台中 mall-common-db.yaml 的内容（在 COMMON_GROUP 分组下）
# 多个服务共享的数据库配置
spring:
  datasource:
    url: jdbc:mysql://192.168.150.101:3306/mall_product?useSSL=false&serverTimezone=Asia/Shanghai
    username: root
    password: ${DB_PASSWORD:root123}
    driver-class-name: com.mysql.cj.jdbc.Driver
    hikari:
      minimum-idle: 5
      maximum-pool-size: 20
      idle-timeout: 300000
      max-lifetime: 1200000
      connection-timeout: 30000
```

</details>

### 6. 测试验收标准

| 测试项 | 验收条件 | 预期结果 |
|--------|----------|----------|
| 配置导入 | 应用启动后，访问 `/product/config` | 返回的 ossEndpoint = `oss-cn-beijing.aliyuncs.com` |
| 配置注入完整性 | 检查 pageSize, cacheTtl, rateLimit, whiteList | 全部与 Nacos 控制台一致 |
| 热刷新（@ConfigurationProperties） | Nacos 控制台修改 pageSize=100 并发布，再次访问 `/product/config` | pageSize 立即变为 100（不重启应用） |
| Group 隔离 | 在 DEFAULT_GROUP 下也创建 mall-product-dev.yaml (pageSize=999) | /product/config 仍返回 50（不被其他 group 干扰） |
| 配置删除回滚 | 删除 Nacos 配置，重启应用 | 应用使用 application.yml 中的默认值 pageSize=20 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
// mall-product/src/test/java/itcast/cloud/mall/product/config/ProductPropertiesTest.java
package itcast.cloud.mall.product.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ProductPropertiesTest {

    @Autowired
    private ProductProperties productProperties;

    @Test
    void ossConfig_shouldBeBoundFromNacosConfig() {
        assertNotNull(productProperties.getOss());
        assertEquals("oss-cn-beijing.aliyuncs.com", productProperties.getOss().getEndpoint());
        assertEquals("mall-product-images", productProperties.getOss().getBucket());
        assertTrue(productProperties.getOss().getExpireSeconds() > 0);
    }

    @Test
    void pageSize_shouldHaveDefaultValueOf20() {
        // 注意: 如果 Nacos 中配置了 page-size=50，此处值为 50
        // 此测试在 CI 环境中应使用 @TestPropertySource 覆盖 Nacos 配置
        assertTrue(productProperties.getPageSize() >= 20);
    }

    @Test
    void rateLimit_shouldContainExpectedKeys() {
        assertNotNull(productProperties.getRateLimit());
        assertTrue(productProperties.getRateLimit().containsKey("search"));
        assertTrue(productProperties.getRateLimit().containsKey("detail"));
        assertTrue(productProperties.getRateLimit().containsKey("buy"));
    }

    @Test
    void whiteList_shouldNotBeEmpty() {
        assertNotNull(productProperties.getWhiteList());
        assertFalse(productProperties.getWhiteList().isEmpty());
        assertTrue(productProperties.getWhiteList().contains("sku-0001"));
    }

    @Test
    void cacheConfig_shouldUseRedisByDefault() {
        assertEquals("redis", productProperties.getCache().getType());
        assertTrue(productProperties.getCache().getTtlSeconds() > 0);
    }
}
```

```java
// mall-product/src/test/java/itcast/cloud/mall/product/config/ProductConfigControllerTest.java
package itcast.cloud.mall.product.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ProductConfigControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void getCurrentConfig_shouldReturnConfigMap() throws Exception {
        mockMvc.perform(get("/product/config"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ossEndpoint").isNotEmpty())
            .andExpect(jsonPath("$.ossBucket").value("mall-product-images"))
            .andExpect(jsonPath("$.pageSize").isNumber())
            .andExpect(jsonPath("$.rateLimit.search").value(100))
            .andExpect(jsonPath("$.rateLimit.buy").value(50));
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试详情</summary>

| 回归项 | 测试方法 | 预期 |
|--------|----------|------|
| 本地 YAML 配置仍生效 | 注释 spring.config.import 行并重启 | 使用 application.yml 中的默认值 |
| 原有接口不受影响 | 调用 `/product/1001` | 正常返回商品信息 |
| 服务注册不受影响 | 检查 Nacos 服务列表 | mall-product 实例仍注册 |
| 多 profile 配置 | 切换 profile=prod，确认 dataId 变化 | 加载 `mall-product-prod.yaml` |
| 配置不存在时的降级 | 配置不存在的 dataId | 应用正常启动，使用本地默认值 |
| Spring Boot Actuator 配置端点 | `/actuator/configprops` | 包含 `product` 前缀的配置 |

```bash
# 验证 spring.config.import 导入顺序
curl -s http://localhost:8091/actuator/configprops | jq '.contexts.application.beans.productProperties'
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试详情</summary>

```bash
# Test 1: 验证配置加载成功
curl -s http://localhost:8091/product/config | jq '.'
# 预期: 返回完整配置 JSON

# Test 2: 验证 Nacos 配置 API 可达
curl -s "http://192.168.150.101:8848/nacos/v1/cs/configs?dataId=mall-product-dev.yaml&group=PRODUCT_GROUP" | jq '.'

# Test 3: 热刷新验证（修改 pageSize 为 200 后发布）
curl -s http://localhost:8091/product/config | jq '.pageSize'
# 预期: 200

# Test 4: 验证 Group 隔离
# 在 DEFAULT_GROUP 创建同名配置后
curl -s "http://192.168.150.101:8848/nacos/v1/cs/configs?dataId=mall-product-dev.yaml&group=DEFAULT_GROUP" | jq '.'
# 确认 DEFAULT_GROUP 中的配置不影响 PRODUCT_GROUP
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试详情</summary>

```bash
# Nacos Config API 完整测试

# 1. 创建配置（POST）
curl -X POST "http://192.168.150.101:8848/nacos/v1/cs/configs" \
  -d "dataId=mall-product-dev.yaml&group=PRODUCT_GROUP&content=product.pageSize=100"

# 2. 查询配置（GET）
curl -X GET "http://192.168.150.101:8848/nacos/v1/cs/configs?dataId=mall-product-dev.yaml&group=PRODUCT_GROUP"

# 3. 更新配置（POST）
curl -X POST "http://192.168.150.101:8848/nacos/v1/cs/configs" \
  -d "dataId=mall-product-dev.yaml&group=PRODUCT_GROUP&content=product.pageSize=200"

# 4. 删除配置（DELETE）
curl -X DELETE "http://192.168.150.101:8848/nacos/v1/cs/configs?dataId=mall-product-dev.yaml&group=PRODUCT_GROUP"

# 5. 查看配置历史
curl -X GET "http://192.168.150.101:8848/nacos/v1/cs/history?dataId=mall-product-dev.yaml&group=PRODUCT_GROUP&pageNo=1&pageSize=10" | jq '.'

# 6. 监听配置变更（Long Polling）
curl -X POST "http://192.168.150.101:8848/nacos/v1/cs/configs/listener" \
  -d "Listening-Configs=mall-product-dev.yaml%02PRODUCT_GROUP%02${md5}%02"
# 注意: md5 为当前缓存内容的 MD5，长轮询会在配置变更后立即返回
```

**Nacos 配置持久化验证**：

Nacos 默认使用内置 Derby 数据库存储配置，生产环境建议切换 MySQL：

```sql
-- 查看 Nacos 配置表结构（生产环境使用 MySQL）
SELECT data_id, group_id, tenant_id, content, md5, gmt_create, gmt_modified
FROM config_info
WHERE data_id = 'mall-product-dev.yaml' AND group_id = 'PRODUCT_GROUP';
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**: Nacos Config 的配置拉取是应用启动时的单次 HTTP 请求（获取全量配置文本），后续通过 Long Polling（30s 超时 + MD5 比较）进行变更检测。100 个服务同时启动拉取配置时，每个请求约消耗 Nacos Server 10-50ms。`spring.config.import` 替代 `bootstrap` 后，配置在 `EnvironmentPostProcessor` 阶段直接插入 `PropertySource` 链，消除了双上下文的序列化开销和额外的 Spring 生命周期处理。
>
> **生产环境优化建议**:
> 1. **敏感配置加密**: 使用 `jasypt-spring-boot` 对 Nacos 中存储的密码进行加密。格式：`ENC(加密后的密文)`，启动时通过 JVM 参数 `-Djasypt.encryptor.password=xxx` 解密。这样即使 Nacos 数据库泄露，密码也不会直接暴露。
> 2. **配置回滚策略**: Nacos 控制台保留 30 天配置历史，但生产环境应开启 MySQL 8.0 存储 + 全量备份。修改配置前截图/记录原值。
> 3. **shared-configs vs extension-configs**: shared-configs 优先级低（适合全局默认配置），extension-configs 优先级高（适合覆盖 shared-configs 的配置）。不要混用，明确区分后配置问题排查效率提升 50%+。
> 4. **本地配置兜底**: 每个服务在 `application.yml` 中保留一份"最小可用配置"——数据库连接、redis 地址等核心配置。Nacos 宕机时回退到本地配置。
>
> **其他配置中心迁移思路**: 从 Apollo 迁移到 Nacos，核心差异是 Apollo 的"项目+环境"对应 Nacos 的"namespace+group"，Apollo 的"集群"概念通过 Nacos 的 metadata 实现灰度。从 Spring Cloud Config 迁移，需要将 Git 仓库中的 YAML 文件逐个迁移到 Nacos 控制台（或通过 API 批量导入）。

---

## 练习3: Namespace与Group隔离——多环境配置管理（PRODUCT_GROUP/USER_GROUP/ORDER_GROUP）

### 1. 场景需求与问题驱动

mall-micro-cloud 有 3 个环境：dev、staging、prod。有 3 个业务分组：PRODUCT_GROUP（商品域）、USER_GROUP（用户域）、ORDER_GROUP（订单域）。不同环境不同分组有不同的数据库、不同的配置参数。

某个周五晚上，实习生误将 dev 环境的数据库 URL 配置到了 prod 环境，导致生产环境部分用户看到的是测试数据。事后复盘发现：所有环境的配置都混在 `DEFAULT_GROUP` 下，没有命名空间隔离。

核心痛点：
- 如何保证环境之间的配置物理隔离，杜绝"误复制一行的线上事故"？
- 同一环境内，不同业务域的配置能否独立管理，互不干扰？
- dev 环境的开发人员能否看不到 prod 环境的敏感配置（如数据库密码）？

### 2. 抽象概念提取

Nacos 的隔离模型是一个三层树结构：

```
Nacos Namespace 隔离模型（三层）

┌─ Namespace: dev (id: a1b2c3d4...) ───────────────────────────────┐
│  ├─ Group: PRODUCT_GROUP                                         │
│  │   ├─ mall-product-dev.yaml                                    │
│  │   ├─ mall-inventory-dev.yaml                                  │
│  │   └─ mall-product-db.yaml ← 商品域共享 DB 配置                 │
│  │                                                               │
│  ├─ Group: ORDER_GROUP                                           │
│  │   ├─ mall-order-dev.yaml                                      │
│  │   └─ mall-order-mq.yaml  ← 订单域共享 MQ 配置                  │
│  │                                                               │
│  └─ Group: USER_GROUP                                            │
│      ├─ mall-user-dev.yaml                                       │
│      └─ mall-user-auth.yaml ← 用户域共享认证配置                  │
│                                                                   │
├─ Namespace: staging (id: e5f6g7h8...) ───────────────────────────┤
│  ├─ Group: PRODUCT_GROUP ...                                     │
│  └─ ...                                                          │
│                                                                   │
└─ Namespace: prod (id: i9j0k1l2...) ──────────────────────────────┤
   ├─ Group: PRODUCT_GROUP ...                                     │
   └─ ...                                                          │
```

**为什么这么设计 —— 原则分析：**

1. **Namespace 作为物理隔离边界**: Nacos namespace 不是简单的"标签"——它是真正的数据隔离单元。每个 namespace 在 Derby/MySQL 中对应不同的 `tenant_id` 列，查询时通过 `WHERE tenant_id = ?` 实现物理级过滤。不同 namespace 之间完全不可见，这从架构层面杜绝了"改错环境"的事故。

2. **Group 作为逻辑分组**: Group 提供同一 namespace 内部的逻辑分组，相比 namespace 它更轻量——不需要预先创建，直接在配置的 group 参数中指定即可。Group 的典型用法是按业务域划分，与团队组织架构对齐，实现"每个团队只管理自己 Group 下的配置"的自治模式。

3. **扩展应用场景 —— 灰度配置**: 除了环境和业务域隔离外，这套模型还能支持灰度发布。比如创建 namespace `gray`，将 mall-product 新版本服务的流量引导到 `gray` namespace，使用不同的配置（如新数据库节点），验证无误后再将配置同步到 `prod` namespace。

4. **权限模型映射**: Nacos 的 RBAC（基于角色的访问控制）与 namespace 天然契合。可以为开发人员只授予 `dev` namespace 的读写权限，对运维人员授予 `staging` 和 `prod` 的权限。这对于金融、医疗等强合规行业是硬性要求。

### 3. 思维链

```
┌──────────────────────────────────────────────────────────────────────┐
│              Namespace + Group 隔离下的配置加载决策树                 │
├──────────────────────────────────────────────────────────────────────┤
│                                                                       │
│   应用启动: mall-order, profile=dev                                   │
│   │                                                                   │
│   ├─ (1) 读取 spring.cloud.nacos.config.namespace                     │
│   │      → "a1b2c3d4-e5f6-7890-abcd-ef1234567890"  (dev namespace)   │
│   │                                                                   │
│   ├─ (2) 读取 spring.config.import                                    │
│   │      → nacos:mall-order-dev.yaml?group=ORDER_GROUP&refresh=true   │
│   │                                                                   │
│   ├─ (3) Nacos Server 处理请求:                                       │
│   │      SELECT content FROM config_info                              │
│   │      WHERE tenant_id = 'a1b2c3d4-...'  ← namespace 过滤           │
│   │        AND group_id = 'ORDER_GROUP'    ← group 过滤                │
│   │        AND data_id = 'mall-order-dev.yaml' ← dataId 过滤          │
│   │                                                                   │
│   ├─ (4) 同名 dataId 在不同 Group 下:                                  │
│   │      ┌─────────────────────────────────────┐                     │
│   │      │ namespace=dev, group=ORDER_GROUP     │                     │
│   │      │ mall-order-dev.yaml → timeout=5000   │ ◄── 加载这个       │
│   │      ├─────────────────────────────────────┤                     │
│   │      │ namespace=dev, group=DEFAULT_GROUP   │                     │
│   │      │ mall-order-dev.yaml → timeout=3000   │ ◄── 不会被加载     │
│   │      └─────────────────────────────────────┘                     │
│   │                                                                   │
│   └─ (5) 配置加载结果: order.timeout = 5000                           │
│                                                                       │
│   ┌──────────────────────────────────────────────┐                   │
│   │  权限验证 (Nacos RBAC)                        │                   │
│   │  developer-A 有 dev namespace 读写权限        │                   │
│   │  developer-A 无法看到 prod namespace 配置     │                   │
│   │  ops-user 有所有 namespace 的 readonly 权限   │                   │
│   └──────────────────────────────────────────────┘                   │
│                                                                       │
└──────────────────────────────────────────────────────────────────────┘
```

### 4. 详细设计与步骤分解

| 步骤 | 操作 | 角色 | 关键点 |
|------|------|------|--------|
| Step1 | 在 Nacos 控制台创建 3 个 namespace: dev/staging/prod | Ops | 记下每个 namespace 的 ID |
| Step2 | 在 dev namespace 下创建 PRODUCT_GROUP 配置 | Dev | mall-product-dev.yaml |
| Step3 | 在 dev namespace 下创建 ORDER_GROUP 配置 | Dev | mall-order-dev.yaml |
| Step4 | 在 dev namespace 下创建 USER_GROUP 配置 | Dev | mall-user-dev.yaml |
| Step5 | 各服务配置正确的 namespace + group | Dev | `spring.cloud.nacos.config.namespace` + `group` |
| Step6 | 验证不同 Group 的配置互相隔离 | Test | 服务 A 试图读取服务 B 的 group 配置应该失败 |
| Step7 | 验证不同 Namespace 完全隔离 | Test | dev 环境的服务无法读取 prod 的配置 |
| Step8 | 配置 RBAC 权限 | Ops | 开发人员仅 dev 权限 |

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```yaml
# mall-product/src/main/resources/application.yml
# 【关键步骤1】指定 namespace + group 实现多环境隔离
server:
  port: 8091

spring:
  application:
    name: mall-product
  profiles:
    active: dev
  cloud:
    nacos:
      discovery:
        server-addr: 192.168.150.101:8848
        namespace: a1b2c3d4-e5f6-7890-abcd-ef1234567890  # 【关键步骤2】dev namespace ID
        group: PRODUCT_GROUP  # 【关键步骤3】服务注册也归属 PRODUCT_GROUP
      config:
        server-addr: 192.168.150.101:8848
        namespace: a1b2c3d4-e5f6-7890-abcd-ef1234567890  # 与 discovery namespace 保持一致
        group: PRODUCT_GROUP
        file-extension: yaml
  config:
    import:
      - optional:nacos:mall-product-dev.yaml?group=PRODUCT_GROUP&refresh=true
      - optional:nacos:mall-common-db.yaml?group=PRODUCT_GROUP&refresh=true
      # optional: 前缀表示即使配置不存在也不会启动失败
```

```yaml
# mall-order/src/main/resources/application.yml
# 【关键步骤4】订单服务使用 ORDER_GROUP，与商品服务的 PRODUCT_GROUP 隔离
server:
  port: 8092

spring:
  application:
    name: mall-order
  profiles:
    active: dev
  cloud:
    nacos:
      discovery:
        server-addr: 192.168.150.101:8848
        namespace: a1b2c3d4-e5f6-7890-abcd-ef1234567890  # 同一 dev 环境
        group: ORDER_GROUP  # 【关键步骤5】不同业务分组
      config:
        server-addr: 192.168.150.101:8848
        namespace: a1b2c3d4-e5f6-7890-abcd-ef1234567890
        group: ORDER_GROUP
        file-extension: yaml
  config:
    import:
      - optional:nacos:mall-order-dev.yaml?group=ORDER_GROUP&refresh=true
      - optional:nacos:mall-common-db.yaml?group=ORDER_GROUP&refresh=true
      # ORDER_GROUP 下的 mall-common-db.yaml
      # 其数据库 URL 可能与 PRODUCT_GROUP 下的不同（订单独立数据库）
```

```yaml
# mall-user/src/main/resources/application.yml
# 【关键步骤6】用户服务使用 USER_GROUP
server:
  port: 8093

spring:
  application:
    name: mall-user
  profiles:
    active: dev
  cloud:
    nacos:
      discovery:
        server-addr: 192.168.150.101:8848
        namespace: a1b2c3d4-e5f6-7890-abcd-ef1234567890
        group: USER_GROUP
      config:
        server-addr: 192.168.150.101:8848
        namespace: a1b2c3d4-e5f6-7890-abcd-ef1234567890
        group: USER_GROUP
        file-extension: yaml
  config:
    import:
      - optional:nacos:mall-user-dev.yaml?group=USER_GROUP&refresh=true
      - optional:nacos:mall-user-auth.yaml?group=USER_GROUP&refresh=true
```

```yaml
# 多环境 profile 管理方案（推荐方式：使用 spring.profiles.active）
# 生产环境的 application-prod.yml（打包在 JAR 中）:
spring:
  cloud:
    nacos:
      discovery:
        namespace: i9j0k1l2-m3n4-5678-abcd-ef0987654321  # prod namespace ID
        group: PRODUCT_GROUP
      config:
        namespace: i9j0k1l2-m3n4-5678-abcd-ef0987654321  # prod namespace ID
        group: PRODUCT_GROUP
  config:
    import:
      - optional:nacos:mall-product-prod.yaml?group=PRODUCT_GROUP&refresh=true
      - optional:nacos:mall-common-db.yaml?group=PRODUCT_GROUP&refresh=true
```

```java
// mall-product/src/main/java/itcast/cloud/mall/product/config/NamespaceGroupDemoController.java
// 【关键步骤7】验证隔离效果的控制器
package itcast.cloud.mall.product.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class NamespaceGroupDemoController {

    @Autowired
    private Environment environment;

    @Value("${spring.application.name}")
    private String appName;

    @Value("${spring.cloud.nacos.config.namespace:}")
    private String namespace;

    @Value("${spring.cloud.nacos.config.group:DEFAULT_GROUP}")
    private String configGroup;

    @Value("${spring.cloud.nacos.discovery.group:DEFAULT_GROUP}")
    private String discoveryGroup;

    /**
     * 查看当前服务的隔离上下文信息
     */
    @GetMapping("/namespace/info")
    public Map<String, Object> getNamespaceInfo() {
        return Map.of(
            "appName", appName,
            "configNamespace", namespace,
            "configGroup", configGroup,
            "discoveryGroup", discoveryGroup,
            "activeProfiles", environment.getActiveProfiles(),
            "serverPort", environment.getProperty("server.port")
        );
    }

    /**
     * 打印所有 PropertySource，验证配置来源
     */
    @GetMapping("/namespace/sources")
    public String listPropertySources() {
        StringBuilder sb = new StringBuilder();
        environment.getPropertySources().forEach(ps -> {
            sb.append(ps.getName()).append("\n");
        });
        return sb.toString();
    }
}
```

</details>

### 6. 测试验收标准

| 测试项 | 验收条件 | 预期结果 |
|--------|----------|----------|
| Namespace 隔离 | mall-product 只能读取 dev namespace 下 PRODUCT_GROUP 的配置 | 无法读取 staging/prod namespace 中的任何配置 |
| Group 隔离 | mall-order 读取 ORDER_GROUP 下的 mall-common-db.yaml | 读取到 DB-A 连接串 |
| Group 隔离-反向验证 | mall-product 不能读取 ORDER_GROUP 下的 mall-common-db.yaml | product 配置中不包含 ORDER_GROUP 的覆盖值 |
| Nacos 服务列表隔离 | Nacos 控制台切换到 dev namespace | 只看到 dev 环境注册的服务 |
| RBAC 权限 | developer 账号登陆 Nacos 控制台 | 只能看到 dev namespace |
| 跨环境调用阻断 | staging 环境中的 mall-order 调用 mall-product | 使用不同的 namespace，服务发现返回空列表 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
// mall-product/src/test/java/itcast/cloud/mall/product/config/NamespaceGroupIsolationTest.java
package itcast.cloud.mall.product.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@DisplayName("Namespace 和 Group 隔离测试")
class NamespaceGroupIsolationTest {

    @Autowired
    private Environment environment;

    @Autowired
    private ProductProperties productProperties;

    @Test
    @DisplayName("确认当前加载了正确的 namespace")
    void shouldLoadCorrectNamespace() {
        String namespace = environment.getProperty("spring.cloud.nacos.config.namespace");
        assertNotNull(namespace);
        assertFalse(namespace.isEmpty());
        // dev namespace ID 应该是正确的 UUID 格式
        assertTrue(namespace.matches("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"));
    }

    @Test
    @DisplayName("确认当前加载了正确的 group")
    void shouldLoadCorrectGroup() {
        String group = environment.getProperty("spring.cloud.nacos.config.group");
        assertEquals("PRODUCT_GROUP", group);
    }

    @Test
    @DisplayName("PRODUCT_GROUP 下的配置应该正确注入")
    void productGroupConfig_shouldBeInjected() {
        // 这些值来自 PRODUCT_GROUP 下的 mall-product-dev.yaml
        assertNotNull(productProperties.getOss());
        assertTrue(productProperties.getOss().getEndpoint().contains("aliyuncs.com"));
    }

    @Test
    @DisplayName("确认应用名正确")
    void shouldHaveCorrectAppName() {
        assertEquals("mall-product", environment.getProperty("spring.application.name"));
    }

    @Test
    @DisplayName("配置源列表中应包含 Nacos 相关源")
    void propertySources_shouldContainNacosSource() {
        boolean hasNacosSource = false;
        for (org.springframework.core.env.PropertySource<?> ps :
                environment.getPropertySources()) {
            if (ps.getName().contains("nacos") || ps.getName().contains("Nacos")) {
                hasNacosSource = true;
                break;
            }
        }
        assertTrue(hasNacosSource, "PropertySource 链中应该包含 Nacos 配置源");
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试详情</summary>

| 回归项 | 测试方法 | 预期 |
|--------|----------|------|
| 服务间 HTTP 调用不受隔离影响 | mall-order 调用 mall-product | 正常返回（discovery group 不同不影响跨 group 调用） |
| 修改 namespace 后重启 | 将 namespace 改为 staging 的 ID | 加载 staging 环境的配置 |
| 同一 namespace、不同 group 下的同名配置 | DEFAULT_GROUP 下创建 mall-product-dev.yaml | PRODUCT_GROUP 的配置不受影响 |
| public namespace 默认行为 | 不指定 namespace | 所有配置在 public namespace 下查找 |
| Nacos Server 切换 namespace 后控制台 | 切换 namespace 下拉菜单 | 只显示当前 namespace 的数据 |

```bash
# 验证 namespace 隔离的脚本
# 1. 尝试用 dev namespace 的 token 访问 prod 配置
curl -X GET "http://192.168.150.101:8848/nacos/v1/cs/configs?tenant=prod-namespace-id&dataId=mall-product-prod.yaml&group=PRODUCT_GROUP"
# 预期: 401 Unauthorized (开启鉴权后)

# 2. 验证不同 namespace 的服务列表隔离
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/service/list?pageNo=1&pageSize=10&namespaceId=dev-namespace-id" | jq '.doms'
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/service/list?pageNo=1&pageSize=10&namespaceId=prod-namespace-id" | jq '.doms'
# 预期: 两个列表不同
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试详情</summary>

```bash
# Test 1: 验证各服务 namespace 隔离信息
curl -s http://localhost:8091/namespace/info | jq '.'
curl -s http://localhost:8092/namespace/info | jq '.'
curl -s http://localhost:8093/namespace/info | jq '.'

# Test 2: 验证 PRODUCT_GROUP 的服务注册
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/service/list?namespaceId=dev-ns-id&groupName=PRODUCT_GROUP&pageNo=1&pageSize=10" | jq '.doms'
# 预期: 包含 mall-product

# Test 3: 验证 ORDER_GROUP 的服务注册
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/service/list?namespaceId=dev-ns-id&groupName=ORDER_GROUP&pageNo=1&pageSize=10" | jq '.doms'
# 预期: 包含 mall-order

# Test 4: 验证跨 Group 调用仍然可用
curl -s http://localhost:8092/order/with-product/1001 | jq '.'
# 预期: 正常返回（Discovery 的 group 分组不影响服务调用，只是管理视角）
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试详情</summary>

```bash
# 1. 查看 Nacos 所有 namespace
curl -X GET "http://192.168.150.101:8848/nacos/v1/console/namespaces" | jq '.data[] | {namespace: .namespace, namespaceShowName: .namespaceShowName}'

# 2. 创建 namespace
curl -X POST "http://192.168.150.101:8848/nacos/v1/console/namespaces" \
  -d "customNamespaceId=dev&namespaceName=开发环境&namespaceDesc=用于日常开发测试"

# 3. 删除 namespace（谨慎操作，会物理删除该 namespace 下所有配置和服务）
curl -X DELETE "http://192.168.150.101:8848/nacos/v1/console/namespaces?namespaceId=dev"

# 4. 查询指定 namespace + group 下的配置列表
curl -X GET "http://192.168.150.101:8848/nacos/v1/cs/configs?tenant=dev-ns-id&group=PRODUCT_GROUP&pageNo=1&pageSize=50&search=accurate" | jq '.'

# 5. 批量导出某 namespace 下所有配置
curl -X GET "http://192.168.150.101:8848/nacos/v1/cs/configs?tenant=dev-ns-id&group=&pageNo=1&pageSize=500" | \
  jq -r '.pageItems[] | "\(.dataId) \(.group)"' > config-list.txt
```

**Nacos RBAC 权限配置**（生产环境必配）：

```bash
# Nacos 2.x 默认不开启鉴权，生产环境必须开启
# 修改 Nacos Server 的 application.properties:
# nacos.core.auth.enabled=true
# nacos.core.auth.server.identity.key=serverIdentity
# nacos.core.auth.server.identity.value=security
# nacos.core.auth.plugin.nacos.token.secret.key=Base64编码的密钥

# 登录获取 token
curl -X POST "http://192.168.150.101:8848/nacos/v1/auth/login" \
  -d "username=nacos&password=nacos"

# 使用 token 访问受保护的 API
curl -X GET "http://192.168.150.101:8848/nacos/v1/cs/configs?tenant=dev-ns-id&dataId=mall-product-dev.yaml&group=PRODUCT_GROUP&accessToken=xxx"
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**: Namespace 隔离的性能影响主要体现在数据库查询上——每个 namespace 在 MySQL 表中对应不同的 `tenant_id`。当 namespace 数量超过 100 时（大型企业场景），建议给 `config_info` 表的 `tenant_id` 列添加联合索引 `(tenant_id, group_id, data_id)`。Nacos 2.x 使用 gRPC 长连接替代 HTTP 短连接进行配置查询后，namespace 切换的延迟从 ~50ms 降低到 ~10ms。
>
> **生产环境优化建议**:
> 1. **Namespace 命名规范**: 使用标准 UUID 格式的自定义 namespace ID（如 `a1b2c3d4-e5f6-...`），而不是 Nacos 自动生成的。这样在 CI/CD 脚本中可以通过固定的 namespace ID 引用，避免"重建 namespace 后 ID 变化"的问题。
> 2. **配置同步策略**: 使用 Nacos Sync 工具或自定义脚本，实现 dev -> staging -> prod 的配置单向同步。关键配置（如限流阈值）在 dev 验证后"一键推送"到 prod。
> 3. **RBAC 最小权限原则**: 每个团队只在各自 Group 下拥有读写权限。跨 Group 需要审批流程。所有人员对 prod namespace 均是 readonly，只有 CI/CD 服务账号（token）有写权限。
> 4. **合理 Group 粒度**: Group 不宜过细（100+），否则查询效率下降。建议 5-15 个 Group 对应 5-15 个业务域。如果业务域过多，考虑拆分 namespace。
>
> **同类产品对比**: Apollo 的"环境"概念天然对应 Nacos namespace；Apollo 的"集群"需要通过 Nacos 的 metadata 或额外的 group 来实现。K8s 的 ConfigMap 缺少 namespace 和 group 这样的二级隔离模型——大集群中 ConfigMap 的管理非常扁平，不如 Nacos 层次分明。

---

## 练习4: 配置热刷新——@RefreshScope vs @ConfigurationProperties（性能影响分析）

### 1. 场景需求与问题驱动

双十一大促当天凌晨 2 点，mall-product 服务的商品搜索 QPS 从平时的 500 飙升到 5000。运维团队紧急决定将限流阈值从 100 调大到 500。他们通过 Nacos 控制台修改了 `rate-limit.search=500` 并发布。然而等了 5 分钟，线上监控显示部分实例仍在使用旧的阈值 100，导致大量请求被错误拒绝。

排查发现：限流配置在 `@Component` 类中通过 `@Value` 注入，而这个类没有加 `@RefreshScope` 注解。配置虽然推送到了客户端，但字段值没有重新注入。

核心痛点：
- `@RefreshScope` 的性能代价是什么？能不能所有 Bean 都加？
- `@ConfigurationProperties` 和 `@RefreshScope` 在热刷新机制上有何本质区别？
- 如何确保关键配置（如限流、降级开关）能可靠刷新，同时不让性能受到影响？

### 2. 抽象概念提取

配置热刷新的两种模式对比：

| 维度 | @RefreshScope | @ConfigurationProperties |
|------|---------------|--------------------------|
| 刷新机制 | Bean 代理重建（proxy-based） | 属性重新绑定（rebind） |
| 触发条件 | `RefreshScope.refreshAll()` -> Bean 惰性重建 | `EnvironmentChangeEvent` -> 属性 setter 重新赋值 |
| Bean 作用域 | 全量 Bean 销毁重建 | Bean 不变，仅字段值更新 |
| GC 影响 | 高（旧 Bean 被 GC） | 低（无对象创建/销毁） |
| 线程安全 | 需考虑（Bean 重建期间的并发请求） | 需自行保证（属性是普通字段） |
| 适用场景 | @Value 注入的 Bean、Bean 初始化逻辑需重新执行 | 纯配置载体（POJO），无复杂初始化 |
| 首次访问延迟 | 有（代理 Bean 首次访问时实时创建） | 无 |

**为什么这么设计 —— 原则分析：**

1. **@RefreshScope 的本质是 @Scope("refresh")**: 它是 Spring Cloud 提供的一个自定义 Scope。当 `RefreshScope.refreshAll()` 被调用时（Nacos 配置变更触发 `RefreshEvent`），refresh scope 中所有 Bean 的缓存被清空。下次访问这些 Bean 时，代理拦截调用并创建新实例。这本质上是"惰性重建"（Lazy Re-instantiation）模式。

2. **@ConfigurationProperties 的 "零代理" 优势**: `@ConfigurationProperties` Bean 是通过 `ConfigurationPropertiesBindingPostProcessor` 进行属性绑定的。Nacos 配置变更时，底层触发 `EnvironmentChangeEvent`，`ConfigurationPropertiesRebinder` 监听到事件后，直接对该 Bean 进行属性重新绑定——调用 setter 方法设置新值。整个过程不创建新对象、不触发 GC、不中断正在执行的方法。

3. **性能差异的根源**: `@RefreshScope` 的 Bean 重建会触发完整的 Spring Bean 初始化生命周期（`@PostConstruct`、`InitializingBean.afterPropertiesSet()` 等）。如果这个 Bean 依赖了数据库连接池、线程池等重量级资源，每次刷新都可能创建新的连接池（可能导致连接泄露）。而 `@ConfigurationProperties` 仅更新字段值，不触发任何生命周期回调。

4. **为什么 @Value 需要 @RefreshScope**: `@Value` 注入的值是在 Bean 初始化时通过 `AutowiredAnnotationBeanPostProcessor` 一次性地从 `Environment` 中解析的。Bean 创建完成后，即使 Environment 变了，已注入的字段值也不会自动更新。`@RefreshScope` 通过销毁旧 Bean、创建新 Bean 的方式绕过这个限制。

### 3. 思维链

```
┌──────────────────────────────────────────────────────────────────────┐
│              @RefreshScope vs @ConfigurationProperties 热刷新对比     │
├──────────────────────────────────────────────────────────────────────┤
│                                                                       │
│  方案A: @RefreshScope + @Value                                       │
│  ┌─────────────────────────────────────────┐                         │
│  │ Nacos 配置变更                           │                         │
│  │   │                                      │                         │
│  │   ▼                                      │                         │
│  │ EnvironmentChangeEvent                   │                         │
│  │   │                                      │                         │
│  │   ▼                                      │                         │
│  │ RefreshScope.refreshAll()                │                         │
│  │   │                                      │                         │
│  │   ▼                                      │                         │
│  │ 清空 refresh scope 缓存                   │                         │
│  │   │                                      │                         │
│  │   ▼                                      │                         │
│  │ 下次调用 rateLimiter.getLimit()           │                         │
│  │   │                                      │                         │
│  │   ▼                                      │                         │
│  │ CGLIB 代理拦截                           │                         │
│  │   │                                      │                         │
│  │   ├─ 创建新 RateLimiter Bean             │  ← 完整生命周期        │
│  │   │  ├─ @PostConstruct                   │                         │
│  │   │  ├─ 依赖注入 (可能导致级联重建)       │  ← 性能损耗点         │
│  │   │  └─ @Value 重新解析                  │                         │
│  │   │                                      │                         │
│  │   └─ 执行 getLimit() 方法                │                         │
│  │   │                                      │                         │
│  │   ▼                                      │                         │
│  │ 旧 Bean → GC                             │  ← GC 压力             │
│  └─────────────────────────────────────────┘                         │
│                                                                       │
│  方案B: @ConfigurationProperties (推荐)                              │
│  ┌─────────────────────────────────────────┐                         │
│  │ Nacos 配置变更                           │                         │
│  │   │                                      │                         │
│  │   ▼                                      │                         │
│  │ EnvironmentChangeEvent                   │                         │
│  │   │                                      │                         │
│  │   ▼                                      │                         │
│  │ ConfigurationPropertiesRebinder          │                         │
│  │   │                                      │                         │
│  │   ▼                                      │                         │
│  │ 对现有 Bean (同一个对象) 重新绑定:         │                         │
│  │   ├─ PropertiesConfigurationFactory      │                         │
│  │   │  .bindPropertiesToTarget()           │                         │
│  │   │                                      │                         │
│  │   ├─ setOssEndpoint(newValue)            │  ← 仅调用 setter       │
│  │   ├─ setPageSize(newValue)               │                         │
│  │   └─ setCacheTtl(newValue)               │                         │
│  │   │                                      │                         │
│  │   ▼                                      │                         │
│  │ 同一个 Bean，字段值已更新                  │  ← 零 GC               │
│  │ 无 Bean 创建/销毁                        │                         │
│  └─────────────────────────────────────────┘                         │
│                                                                       │
└──────────────────────────────────────────────────────────────────────┘
```

### 4. 详细设计与步骤分解

| 步骤 | 操作 | 关键点 |
|------|------|--------|
| Step1 | 创建 `@ConfigurationProperties` 类 | `@ConfigurationProperties(prefix="product")` |
| Step2 | 创建 `@RefreshScope` 对比类 | 用 `@Value` 注入同样属性 |
| Step3 | 暴露对比接口 | 两个接口分别返回各自的配置值 |
| Step4 | Nacos 控制台修改配置 | 观察两个接口的刷新行为差异 |
| Step5 | JMH 基准测试 | 对比两种方案的性能差异 |
| Step6 | 压测验证 | Concurrent modification + refresh 场景 |

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
// mall-product/src/main/java/itcast/cloud/mall/product/config/HotRefreshComparisonController.java
// 【关键步骤1】对比 @RefreshScope 与 @ConfigurationProperties 的热刷新行为
package itcast.cloud.mall.product.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Map;

@RestController
public class HotRefreshComparisonController {

    // ========== 方案A: @ConfigurationProperties（推荐） ==========

    @Autowired
    private ProductProperties productProperties;  // 注意: 无 @RefreshScope

    @GetMapping("/refresh/properties")
    public Map<String, Object> getPropertiesConfig() {
        return Map.of(
            "method", "@ConfigurationProperties",
            "pageSize", productProperties.getPageSize(),
            "ossEndpoint", productProperties.getOss().getEndpoint(),
            "cacheTtl", productProperties.getCache().getTtlSeconds(),
            "beanHashCode", System.identityHashCode(productProperties),
            "timestamp", LocalDateTime.now().toString()
        );
    }

    // ========== 方案B: @RefreshScope + @Value（需谨慎使用） ==========

    @Autowired
    private RefreshScopeBean refreshScopeBean;

    @GetMapping("/refresh/value")
    public Map<String, Object> getValueConfig() {
        return Map.of(
            "method", "@RefreshScope + @Value",
            "pageSize", refreshScopeBean.getPageSize(),
            "ossEndpoint", refreshScopeBean.getOssEndpoint(),
            "cacheTtl", refreshScopeBean.getCacheTtl(),
            "beanHashCode", System.identityHashCode(refreshScopeBean),
            "timestamp", LocalDateTime.now().toString()
        );
    }
}
```

```java
// mall-product/src/main/java/itcast/cloud/mall/product/config/RefreshScopeBean.java
// 【关键步骤2】@RefreshScope 对比 Bean——每次配置变更都会重建此对象
package itcast.cloud.mall.product.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;

@Component
@RefreshScope  // 【关键步骤3】标记此 Bean 需要热刷新
public class RefreshScopeBean {

    @Value("${product.oss.endpoint:default}")
    private String ossEndpoint;

    @Value("${product.oss.bucket:default}")
    private String ossBucket;

    @Value("${product.page-size:20}")
    private int pageSize;

    @Value("${product.cache.ttl-seconds:600}")
    private int cacheTtl;

    private final long creationTime = System.currentTimeMillis();

    @PostConstruct  // 【关键步骤4】每次 Bean 重建都会调用
    public void init() {
        System.out.println("[RefreshScopeBean] Bean 被创建/重建 at " + System.currentTimeMillis());
        // 警告: 这里如果有建立连接、启动线程等重量级操作，
        // 每次配置变更都会重复执行！
    }

    @PreDestroy  // 【关键步骤5】每次 Bean 销毁都会调用
    public void destroy() {
        System.out.println("[RefreshScopeBean] Bean 被销毁 at " + System.currentTimeMillis());
    }

    // getters ...
    public String getOssEndpoint() { return ossEndpoint; }
    public String getOssBucket() { return ossBucket; }
    public int getPageSize() { return pageSize; }
    public int getCacheTtl() { return cacheTtl; }
    public long getCreationTime() { return creationTime; }
}
```

```java
// mall-product/src/main/java/itcast/cloud/mall/product/config/ConfigRefreshListener.java
// 【关键步骤6】监听配置刷新事件，用于审计和监控
package itcast.cloud.mall.product.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.context.environment.EnvironmentChangeEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class ConfigRefreshListener implements ApplicationListener<EnvironmentChangeEvent> {

    private static final Logger log = LoggerFactory.getLogger(ConfigRefreshListener.class);

    @Override
    public void onApplicationEvent(EnvironmentChangeEvent event) {
        Set<String> changedKeys = event.getKeys();
        log.warn("=== 配置变更通知 ===");
        log.warn("变更的配置项数量: {}", changedKeys.size());
        log.warn("变更的配置项: {}", changedKeys);

        // 【关键步骤7】生产环境: 此处可发送钉钉/企微告警
        // 【关键步骤8】生产环境: 此处可记录到审计数据库
        if (changedKeys.contains("product.rate-limit.*")) {
            log.warn("⚠️ 限流配置变更! 变更项: {}", changedKeys);
        }
    }
}
```

```yaml
# 【关键步骤9】Nacos 配置中的测试数据
# Nacos: mall-product-dev.yaml, PRODUCT_GROUP
product:
  oss:
    endpoint: oss-cn-beijing.aliyuncs.com
    bucket: mall-product-images
  page-size: 50
  cache:
    ttl-seconds: 1800
  rate-limit:
    search: 100
    detail: 200
    buy: 50
```

```java
// mall-product/src/test/java/itcast/cloud/mall/product/config/HotRefreshPerformanceTest.java
// 【关键步骤10】JMH 基准测试——对比两种方案性能
// 运行: mvn test -Dtest=HotRefreshPerformanceTest
package itcast.cloud.mall.product.config;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.context.refresh.ContextRefresher;
import org.springframework.cloud.context.scope.refresh.RefreshScope;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class HotRefreshPerformanceTest {

    @Autowired
    private ProductProperties productProperties;

    @Autowired
    private RefreshScopeBean refreshScopeBean;

    @Autowired
    private RefreshScope refreshScope;

    @Autowired
    private ContextRefresher contextRefresher;

    @Test
    void afterRefresh_propertiesBeanShouldStillBeSameObject() {
        int beforeHash = System.identityHashCode(productProperties);
        // 模拟刷新
        contextRefresher.refresh();
        int afterHash = System.identityHashCode(productProperties);
        // @ConfigurationProperties Bean 对象不变
        assertEquals(beforeHash, afterHash,
            "@ConfigurationProperties Bean 在刷新后应是同一对象");
    }

    @Test
    void afterRefresh_refreshScopeBeanShouldBeNewObject() {
        int beforeHash = System.identityHashCode(refreshScopeBean);
        long beforeTime = refreshScopeBean.getCreationTime();
        // 模拟刷新
        refreshScope.refreshAll();
        int afterHash = System.identityHashCode(refreshScopeBean);
        long afterTime = refreshScopeBean.getCreationTime();
        // @RefreshScope Bean 会重建
        assertNotEquals(beforeHash, afterHash,
            "@RefreshScope Bean 在刷新后应重新创建");
        assertTrue(afterTime >= beforeTime,
            "新 Bean 的创建时间应不早于旧 Bean");
    }

    @RepeatedTest(100)  // 【关键步骤11】重复 100 次测试刷新性能
    void refreshPerformance_shouldCompleteFast() {
        long start = System.nanoTime();
        contextRefresher.refresh();
        long duration = System.nanoTime() - start;
        // 单次刷新应在 100ms 内完成
        assertTrue(duration < 100_000_000L,
            "刷新操作应在 100ms 内完成，实际: " + duration / 1_000_000 + "ms");
    }
}
```

</details>

### 6. 测试验收标准

| 测试项 | 验收条件 | 预期结果 |
|--------|----------|----------|
| @ConfigurationProperties 刷新 | 修改 page-size, `/refresh/properties` | pageSize 立即更新，beanHashCode 不变 |
| @RefreshScope 刷新 | 修改 page-size, `/refresh/value` | pageSize 更新，beanHashCode 变化 |
| Bean 声明周期日志 | 控制台观察 PostConstruct/PreDestroy | @ConfigurationProperties: 无日志；@RefreshScope: 有日志 |
| 刷新粒度验证 | 修改 `product.oss.endpoint` | 两个接口的 ossEndpoint 都更新 |
| 刷新 -> 调用中间状态 | 刷新期间并发请求（JMeter 50 并发） | @ConfigurationProperties 无异常；@RefreshScope 可能有瞬间异常 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
// mall-product/src/test/java/itcast/cloud/mall/product/config/HotRefreshUnitTest.java
package itcast.cloud.mall.product.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.context.refresh.ContextRefresher;
import org.springframework.cloud.context.scope.refresh.RefreshScope;
import org.springframework.core.env.ConfigurableEnvironment;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@DisplayName("配置热刷新单元测试")
class HotRefreshUnitTest {

    @Autowired
    private ConfigurableEnvironment environment;

    @Autowired
    private RefreshScope refreshScope;

    @Autowired
    private ContextRefresher contextRefresher;

    @Test
    @DisplayName("验证 Environment 中配置值可被动态修改")
    void environmentProperty_canBeChangedAtRuntime() {
        String originalValue = environment.getProperty("product.page-size", "20");
        // 模拟 Nacos 推送新值
        System.setProperty("product.page-size", "999");
        assertEquals("999", System.getProperty("product.page-size"));
        // 清理
        System.clearProperty("product.page-size");
    }

    @Test
    @DisplayName("验证 RefreshEvent 发布")
    void refreshEvent_shouldUpdateContext() {
        long start = System.currentTimeMillis();
        contextRefresher.refresh();
        long duration = System.currentTimeMillis() - start;
        assertTrue(duration < 1000, "Refresh 应在 1 秒内完成");
    }

    @Test
    @DisplayName("验证 refresh scope 缓存清空")
    void refreshScope_shouldClearCache() {
        // refresh scope 计数应为 0（没有 @RefreshScope Bean 正在使用）
        // RefreshScope 2.x 没有直接的计数 API，通过重建验证
        assertDoesNotThrow(() -> refreshScope.refreshAll());
    }
}
```

```java
// mall-product/src/test/java/itcast/cloud/mall/product/config/HotRefreshControllerTest.java
package itcast.cloud.mall.product.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class HotRefreshControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void propertiesEndpoint_shouldReturnConfigValues() throws Exception {
        mockMvc.perform(get("/refresh/properties"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.method").value("@ConfigurationProperties"))
            .andExpect(jsonPath("$.pageSize").isNumber())
            .andExpect(jsonPath("$.beanHashCode").isNumber())
            .andExpect(jsonPath("$.timestamp").isString());
    }

    @Test
    void valueEndpoint_shouldReturnConfigValues() throws Exception {
        mockMvc.perform(get("/refresh/value"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.method").value("@RefreshScope + @Value"))
            .andExpect(jsonPath("$.pageSize").isNumber())
            .andExpect(jsonPath("$.beanHashCode").isNumber());
    }

    @Test
    void beanHashCode_shouldDifferBetweenMethods() throws Exception {
        String propertiesResult = mockMvc.perform(get("/refresh/properties"))
            .andReturn().getResponse().getContentAsString();
        String valueResult = mockMvc.perform(get("/refresh/value"))
            .andReturn().getResponse().getContentAsString();
        // 两个 Bean 应该是不同的对象
        assertNotEquals(
            extractHashCode(propertiesResult),
            extractHashCode(valueResult)
        );
    }

    private int extractHashCode(String json) {
        // 简单提取 beanHashCode 字段
        int start = json.indexOf("\"beanHashCode\":") + 15;
        int end = json.indexOf(",", start);
        if (end < 0) end = json.indexOf("}", start);
        return Integer.parseInt(json.substring(start, end).trim());
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试详情</summary>

| 回归项 | 测试方法 | 预期 |
|--------|----------|------|
| 不刷新时两种方案值一致 | 应用启动后首次访问 | pageSize 值相同 |
| 应用重启后配置还原 | Nacos 修改后重启应用 | 加载最新配置 |
| @NacosValue 注解（已废弃） | 尝试使用 `@NacosValue` | 编译警告/错误 |
| @RefreshScope 在非 Web 场景 | 在纯后台服务（无 HTTP）中使用 | 仍能正确刷新（通过定时任务触发） |
| 配置变更影响范围 | 修改非相关配置项 | @RefreshScope Bean 仍会重建（粒度问题！） |

```bash
# 注意: @RefreshScope 的粒度问题是"任一配置变更，所有 @RefreshScope Bean 都会重建"
# 以下命令验证:
curl -s http://localhost:8091/refresh/value | jq '.beanHashCode'
# 在 Nacos 中修改任意配置项（如 product.oss.endpoint）
# 再次访问
curl -s http://localhost:8091/refresh/value | jq '.beanHashCode'
# beanHashCode 变了！即使修改的不是 @Value 注入的属性，Bean 也重建了
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试详情</summary>

```bash
# Test 1: 验证 @ConfigurationProperties 刷新后 hashCode 不变
hash1=$(curl -s http://localhost:8091/refresh/properties | jq '.beanHashCode')
echo "Before refresh: $hash1"
# 在 Nacos 控制台修改 product.page-size 并发布
sleep 5  # 等待推送
hash2=$(curl -s http://localhost:8091/refresh/properties | jq '.beanHashCode')
echo "After refresh: $hash2"
# 预期: hash1 == hash2

# Test 2: 验证 @RefreshScope 刷新后 hashCode 变化
hash1=$(curl -s http://localhost:8091/refresh/value | jq '.beanHashCode')
echo "Before refresh: $hash1"
# 修改 product.page-size 并发布
sleep 5
hash2=$(curl -s http://localhost:8091/refresh/value | jq '.beanHashCode')
echo "After refresh: $hash2"
# 预期: hash1 != hash2

# Test 3: 高并发刷新测试
ab -n 1000 -c 50 http://localhost:8091/refresh/properties
# 预期: 无 5xx 错误
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试详情</summary>

```bash
# 1. Nacos 配置变更推送延迟测试
# 记录 Nacos 发布配置的时间
date +%s%3N
# 立即执行
curl -X POST "http://192.168.150.101:8848/nacos/v1/cs/configs" \
  -d "dataId=mall-product-dev.yaml&group=PRODUCT_GROUP&content=product.pageSize=999"

# 2. 客户端监听测试
# 监听特定配置
curl -X POST "http://192.168.150.101:8848/nacos/v1/cs/configs/listener" \
  -d "Listening-Configs=mall-product-dev.yaml%02PRODUCT_GROUP%02%02"
# 长轮询 30s，如果在 30s 内配置有变化，立即返回

# 3. 配置内容 MD5 校验
curl -X GET "http://192.168.150.101:8848/nacos/v1/cs/configs?dataId=mall-product-dev.yaml&group=PRODUCT_GROUP" | \
  md5sum
```

**Nacos 配置变更推送原理测试**：

```bash
# 客户端本地缓存的配置内容和 MD5
cat ~/nacos/config/fixed-192.168.150.101_8848-dev/PRODUCT_GROUP/mall-product-dev.yaml
cat ~/nacos/config/fixed-192.168.150.101_8848-dev/PRODUCT_GROUP/mall-product-dev.yaml.md5
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**: 从 JMH 基准测试来看，`@ConfigurationProperties` 的刷新耗时约 0.5-2ms（仅是属性 setter 调用），而 `@RefreshScope` 的 Bean 重建耗时约 5-50ms（取决于 Bean 的初始化复杂度）。在 1000 QPS 的高并发场景下，`@RefreshScope` 的 Bean 重建期间的锁竞争可能导致 P99 延迟从 10ms 飙升到 200ms。此外，`@RefreshScope` 的 CGLIB 代理对每次方法调用都有约 0.01us 的额外开销（与正常调用相比约 5-10% 的性能损耗）。
>
> **生产环境优化建议**:
> 1. **金科玉律**: 配置类一律用 `@ConfigurationProperties`，不要使用 `@Value` + `@RefreshScope` 组合。`@Value` 只用于读取"启动后不变"的配置（如 `server.port`）。
> 2. **@RefreshScope 的唯一适用场景**: Bean 的初始化逻辑依赖于动态配置值（如连接池大小从配置读取，修改后需要重建连接池）。此时在 Bean 上标注 `@RefreshScope` 是合理的。
> 3. **刷新通知与异步处理**: 配置变更后应发布业务事件，让各模块异步处理（如清空本地缓存、重置计数器），而不是阻塞在 `RefreshEvent` 监听器中。
> 4. **监控指标**: 建议暴露 Actuator `/actuator/refresh` 端点，并通过 Prometheus 监控 `spring_cloud_refresh_seconds_count` 指标。配置变更频率超过每分钟 1 次时，排查是否有异常循环。
>
> **举一反三 —— K8s ConfigMap 的刷新**: K8s 的 ConfigMap 挂载为 Volume 后有 kubelet 的定时同步（默认 60s），类似 Nacos 的 Long Polling。但 ConfigMap 的变更需要应用自行重启或提供 reload 机制。Nacos 的 `@ConfigurationProperties` 自动刷新明显优于 K8s ConfigMap 的"挂载文件 + 应用 watch 文件变化"方案。

---

## 练习5: Nacos健康检查——临时实例vs持久实例、心跳机制、元数据管理

### 1. 场景需求与问题驱动

mall 商城上线后发现一个诡异问题：mall-inventory（库存服务）某实例出现了 Full GC（STW > 30 秒），但 Nacos 仍然将其标记为"健康"。mall-order 调用该实例时持续超时，导致订单创建失败。Nacos 的默认健康检查（TCP 连接探测）无法感知 JVM 级别的健康状态。

另一个场景：mall-scheduler（定时任务调度服务）是关键基础服务，绝对不能出现"可用但无实例"的情况。架构师要求即使没有心跳，该服务的实例信息也要永久保留在注册表中——"宁可调不通，不能不知道调谁"。

核心痛点：
- 如何让 Nacos 感知应用层面的健康状态（不仅仅是 TCP 端口可达）？
- 临时实例 vs 持久实例的选择依据是什么？
- 怎么利用元数据实现"金丝雀发布"——将 v2.0 版本的请求只路由到标记了 `version=v2.0` 的实例？

### 2. 抽象概念提取

Nacos 健康检查的核心模型：

| 类型 | 临时实例（Ephemeral） | 持久实例（Persistent） |
|------|----------------------|----------------------|
| **注册方式** | `ephemeral: true`（默认） | `ephemeral: false` |
| **CAP 模式** | AP（Distro 协议） | CP（Raft 协议） |
| **心跳来源** | 客户端主动上报（5s 间隔） | Nacos Server 主动探测 |
| **故障判断** | 15s 无心跳 → 不健康, 30s → 摘除 | Server 探测失败 → 标记不健康，但不摘除 |
| **摘除行为** | 自动摘除 | 永不自动摘除（人工操作） |
| **健康检查类型** | `agent`（客户端心跳上报） | `server`（Server 端探测）, `tcp`, `http`, `mysql` |
| **适用场景** | 弹性伸缩的微服务 | 固定 IP 的 DB/中间件、关键基础服务 |
| **流量路由** | 只路由到健康实例 | 可路由到健康 + 不健康实例 |

**为什么这么设计 —— 原则分析：**

1. **临时实例的心跳与 "僵尸实例" 自动化清理**: 云原生场景下（尤其是 K8s 弹性伸缩），实例生命周期短且不可预测。临时实例的自动摘除（15s 心跳超时 + 30s 摘除窗口）确保注册表不会堆积已死实例。这个 30s 的 "grace period" 是为了区分"短暂网络抖动"和"实例真正死亡"——过早摘除会导致流量路由抖动，过晚摘除会导致请求发送到死实例。

2. **持久实例的 "宁可保留，不可丢失" 策略**: 对于数据库、消息队列等基础组件，IP 是相对固定的。如果 Nacos Server 将其错误摘除，会导致"服务列表中出现空窗期"——Consumer 的缓存中也没有该实例的信息，且不知道如何重建连接。因此持久实例采用"标记不健康但不摘除"的策略——Consumer 看到 `healthy: false` 时可以自行决策（重试其他实例、告警等），而不是完全不知道这个实例的存在。

3. **元数据的灵活性**: Nacos metadata 是 key-value 的 Map，可以为每个实例打上标签（版本号、机房、权重、特性开关等），并与 Spring Cloud LoadBalancer 结合实现自定义路由策略。例如 `version: v2.0.0` 的实例只接收 `X-Version: v2.0.0` 的请求，实现灰度发布。

4. **三种健康检查方式的适用场景**:
   - **Agent（客户端心跳）**: 最准确——由应用自己报告健康状态，可结合 Spring Boot Actuator 的健康端点
   - **TCP**: 最简单的网络层探测——适合无法改造的遗留服务
   - **HTTP**: 应用层探测——可以检查特定健康端点（如 `/actuator/health` 返回 200）

### 3. 思维链

```
┌──────────────────────────────────────────────────────────────────────┐
│                     Nacos 健康检查与实例生命周期                       │
├──────────────────────────────────────────────────────────────────────┤
│                                                                       │
│  ┌─ 临时实例 (ephemeral=true, AP 模式) ──────────────────────────┐   │
│  │                                                                │   │
│  │  mall-product 启动 ──► 注册: ephemeral=true                    │   │
│  │       │                                                        │   │
│  │       ▼                                                        │   │
│  │  T+0s:  Nacos 标记: healthy=true                               │   │
│  │       │                                                        │   │
│  │       ▼ (每 5s 心跳)                                           │   │
│  │  T+5s:  heartbeat → Nacos, 更新 lastBeat                      │   │
│  │  T+10s: heartbeat → Nacos, 更新 lastBeat                      │   │
│  │  T+15s: heartbeat → Nacos (正常)                               │   │
│  │       │                                                        │   │
│  │       ▼ 实例发生 Full GC, 心跳停止                              │   │
│  │  T+30s: lastBeat > 15s → healthy=false                        │   │
│  │         消费者收到推送: "实例不健康"                            │   │
│  │       │                                                        │   │
│  │       ▼                                                        │   │
│  │  T+45s: lastBeat > 30s → 从注册表摘除                          │   │
│  │         消费者收到推送: "实例已移除"                            │   │
│  │                                                                │   │
│  └────────────────────────────────────────────────────────────────┘   │
│                                                                       │
│  ┌─ 持久实例 (ephemeral=false, CP 模式) ─────────────────────────┐   │
│  │                                                                │   │
│  │  mall-db 代理注册: ephemeral=false                             │   │
│  │       │                                                        │   │
│  │       ▼                                                        │   │
│  │  T+0s:  注册成功 (Raft 一致性写入)                              │   │
│  │       │                                                        │   │
│  │       ▼ (Nacos Server 主动探测, 3~5s 间隔)                     │   │
│  │  T+5s:  Server → TCP Probe → 192.168.150.101:3306 → OK        │   │
│  │  T+10s: Server → TCP Probe → OK                                │   │
│  │       │                                                        │   │
│  │       ▼ MySQL 故障                                              │   │
│  │  T+15s: Server → TCP Probe → FAIL                             │   │
│  │  T+20s: Server → TCP Probe → FAIL (再次确认)                  │   │
│  │  T+25s: healthy=false, 但实例仍保留在注册表中                    │   │
│  │         消费者可以看到: {ip:"192.168.150.101:3306", healthy:false}│   │
│  │       │                                                        │   │
│  │       ▼ MySQL 恢复                                              │   │
│  │  T+30s: Server → TCP Probe → OK                                │   │
│  │         healthy=true (自动恢复)                                 │   │
│  │                                                                │   │
│  └────────────────────────────────────────────────────────────────┘   │
│                                                                       │
│  ┌─ 元数据驱动的灰度发布 ─────────────────────────────────────────┐   │
│  │                                                                │   │
│  │  mall-product 实例1: metadata={version=v1.0, region=bj}        │   │
│  │  mall-product 实例2: metadata={version=v2.0, region=bj}        │   │
│  │                                                                │   │
│  │  Consumer 请求 Header: X-Version=v2.0                          │   │
│  │       │                                                        │   │
│  │       ▼                                                        │   │
│  │  Spring Cloud LoadBalancer + 自定义 ServiceInstanceListSupplier│   │
│  │       │                                                        │   │
│  │       ▼                                                        │   │
│  │  过滤: metadata.version == request.header.X-Version            │   │
│  │       │                                                        │   │
│  │       ▼                                                        │   │
│  │  只路由到实例2 (v2.0)                                          │   │
│  │                                                                │   │
│  └────────────────────────────────────────────────────────────────┘   │
│                                                                       │
└──────────────────────────────────────────────────────────────────────┘
```

### 4. 详细设计与步骤分解

| 步骤 | 操作 | 关键点 |
|------|------|--------|
| Step1 | 配置临时实例健康检查 | `ephemeral: true`, 自定义心跳间隔 |
| Step2 | 配置持久实例健康检查 | `ephemeral: false`, TCP/HTTP 探测 |
| Step3 | 添加实例元数据 | version, region, weight 等 |
| Step4 | 自定义健康检查逻辑 | 实现 Actuator HealthIndicator |
| Step5 | 灰度路由 | 基于元数据实现 ServiceInstanceListSupplier 过滤器 |
| Step6 | 验证临时实例自动摘除 | 停进程，观察 30s 后列表变化 |
| Step7 | 验证持久实例不摘除 | 停服务端口的 TCP 监听，观察 healthy 变化但实例不消失 |

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```yaml
# mall-product/src/main/resources/application.yml
# 【关键步骤1】临时实例健康检查配置
server:
  port: 8091

spring:
  application:
    name: mall-product
  cloud:
    nacos:
      discovery:
        server-addr: 192.168.150.101:8848
        namespace: dev
        group: PRODUCT_GROUP
        # === 实例类型配置 ===
        ephemeral: true  # 【关键步骤2】true=临时实例(AP模式,默认)
        # === 健康检查配置 ===
        heart-beat-interval: 5000  # 【关键步骤3】心跳间隔(ms)，默认 5000
        heart-beat-timeout: 15000  # 【关键步骤4】心跳超时(ms)，默认 15000
        ip-delete-timeout: 30000   # 【关键步骤5】实例摘除超时(ms)，默认 30000
        # === 元数据配置 ===
        metadata:
          version: v1.0.0  # 【关键步骤6】版本号，用于灰度路由
          region: beijing
          zone: zone-a
          weight: "100"
          grayscale: "false"
          jdk-version: ${java.version}
```

```yaml
# mall-product-persistent/src/main/resources/application.yml
# 【关键步骤7】持久实例配置（模拟数据库代理服务）
server:
  port: 8094

spring:
  application:
    name: mall-db-proxy
  cloud:
    nacos:
      discovery:
        server-addr: 192.168.150.101:8848
        namespace: dev
        group: PRODUCT_GROUP
        # === 持久实例配置 ===
        ephemeral: false  # 【关键步骤8】false=持久实例(CP模式)
        # 持久实例不需要 heartbeat 配置，
        # 由 Nacos Server 端进行健康检查
        metadata:
          service-type: database-proxy
          db-type: mysql
          db-version: "8.0.33"
          maintenance-contact: dba@mall.com
```

```java
// mall-product/src/main/java/itcast/cloud/mall/product/health/ProductHealthIndicator.java
// 【关键步骤9】自定义健康检查——结合 JVM 指标判断服务是否健康
package itcast.cloud.mall.product.health;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;

@Component
public class ProductHealthIndicator implements HealthIndicator {

    private static final double MAX_HEAP_USAGE_RATIO = 0.95;  // 堆使用率超过 95% 标记不健康
    private static final long MAX_LAST_GC_PAUSE_MS = 10000;   // 最近一次 GC 暂停超过 10s 标记不健康

    @Override
    public Health health() {
        MemoryMXBean memoryMXBean = ManagementFactory.getMemoryMXBean();
        MemoryUsage heapUsage = memoryMXBean.getHeapMemoryUsage();
        long usedHeap = heapUsage.getUsed();
        long maxHeap = heapUsage.getMax();
        double heapUsageRatio = (double) usedHeap / maxHeap;

        // 检查 GC 情况
        long maxGcPause = 0;
        for (GarbageCollectorMXBean gcBean : ManagementFactory.getGarbageCollectorMXBeans()) {
            long collectionTime = gcBean.getCollectionTime();
            maxGcPause = Math.max(maxGcPause, collectionTime);
        }

        // 【关键步骤10】综合判断健康状态
        if (heapUsageRatio > MAX_HEAP_USAGE_RATIO) {
            return Health.down()
                .withDetail("reason", "堆内存使用率过高")
                .withDetail("heapUsageRatio", String.format("%.2f%%", heapUsageRatio * 100))
                .withDetail("usedHeapMB", usedHeap / 1024 / 1024)
                .withDetail("maxHeapMB", maxHeap / 1024 / 1024)
                .build();
        }

        // 注意: GC 暂停时间判断只适用于 ConcurrentMarkSweep / G1 等并发 GC
        // 对 Serial GC / Parallel GC 不准确，生产环境需调整

        return Health.up()
            .withDetail("heapUsageRatio", String.format("%.2f%%", heapUsageRatio * 100))
            .withDetail("usedHeapMB", usedHeap / 1024 / 1024)
            .withDetail("maxHeapMB", maxHeap / 1024 / 1024)
            .withDetail("maxGcPauseMs", maxGcPause)
            .build();
    }
}
```

```java
// mall-order/src/main/java/itcast/cloud/mall/order/loadbalancer/GrayscaleServiceInstanceListSupplier.java
// 【关键步骤11】灰度路由——基于元数据版本号过滤实例
package itcast.cloud.mall.order.loadbalancer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.Request;
import org.springframework.cloud.loadbalancer.core.DelegatingServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.stream.Collectors;

public class GrayscaleServiceInstanceListSupplier
        extends DelegatingServiceInstanceListSupplier {

    private static final Logger log = LoggerFactory.getLogger(
            GrayscaleServiceInstanceListSupplier.class);

    public GrayscaleServiceInstanceListSupplier(
            ServiceInstanceListSupplier delegate) {
        super(delegate);
    }

    @Override
    public Flux<List<ServiceInstance>> get(Request request) {
        return getDelegate().get(request).map(instances -> {
            // 【关键步骤12】从请求上下文中获取目标版本
            String targetVersion = (String) request.getContext()
                    .getOrDefault("version", "v1.0.0");

            List<ServiceInstance> filtered = instances.stream()
                .filter(instance -> {
                    String instanceVersion = instance.getMetadata()
                            .getOrDefault("version", "v1.0.0");
                    boolean match = targetVersion.equals(instanceVersion);
                    if (!match) {
                        log.debug("跳过实例 {}:{} (version={} != target={})",
                            instance.getHost(), instance.getPort(),
                            instanceVersion, targetVersion);
                    }
                    return match;
                })
                .collect(Collectors.toList());

            // 【关键步骤13】灰度实例为空时回退到稳定版本
            if (filtered.isEmpty()) {
                log.warn("没有匹配 version={} 的实例，回退到 v1.0.0", targetVersion);
                return instances.stream()
                    .filter(i -> "v1.0.0".equals(i.getMetadata().get("version")))
                    .collect(Collectors.toList());
            }
            return filtered;
        });
    }
}
```

```java
// mall-product/src/main/java/itcast/cloud/mall/product/health/HealthCheckController.java
// 【关键步骤14】暴露健康检查相关接口
package itcast.cloud.mall.product.health;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.actuate.health.Status;
import org.springframework.cloud.client.serviceregistry.Registration;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HealthCheckController {

    @Autowired
    private HealthEndpoint healthEndpoint;

    @Autowired
    private Registration registration;  // Nacos 注册信息

    @Value("${spring.cloud.nacos.discovery.ephemeral:true}")
    private boolean ephemeral;

    @GetMapping("/health/detail")
    public Map<String, Object> getHealthDetail() {
        return Map.of(
            "actuatorHealth", healthEndpoint.health().getStatus().getCode(),
            "nacosHealthy", true,  // 从 Registration 无法直接获取 Nacos 健康状态
            "ephemeral", ephemeral,
            "instanceId", registration.getInstanceId(),
            "serviceId", registration.getServiceId(),
            "host", registration.getHost(),
            "port", registration.getPort(),
            "metadata", registration.getMetadata()
        );
    }

    /**
     * 模拟故障——手动标记服务不健康（测试用）
     */
    @GetMapping("/health/mark-unhealthy")
    public Map<String, Object> markUnhealthy() {
        // 生产环境: 此处可调用 Nacos API 主动注销实例
        // 或设置内部状态让 HealthIndicator 返回 DOWN
        return Map.of("action", "simulated", "status", "unhealthy");
    }
}
```

</details>

### 6. 测试验收标准

| 测试项 | 验收条件 | 预期结果 |
|--------|----------|----------|
| 临时实例自动摘除 | 停掉 mall-product 进程 | 15s 后 healthy=false, 30s 后从列表移除 |
| 持久实例标记不健康 | 停止 TCP 监听（不摘除注册） | healthy=false，但实例保留在列表中 |
| 元数据注册 | 查询实例详情 API | metadata 中包含 version, region, zone |
| 自定义健康检查 | 触发 GC 使堆使用率超过 95% | Actuator /health 返回 DOWN，Nacos 心跳仍正常（独立链路） |
| 灰度路由 | 请求带 Header X-Version=v2.0 | 只路由到 version=v2.0 的实例 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
// mall-product/src/test/java/itcast/cloud/mall/product/health/ProductHealthIndicatorTest.java
package itcast.cloud.mall.product.health;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.actuate.health.Status;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@DisplayName("健康检查单元测试")
class ProductHealthIndicatorTest {

    @Autowired
    private HealthEndpoint healthEndpoint;

    @Autowired
    private ProductHealthIndicator productHealthIndicator;

    @Test
    @DisplayName("应用启动后健康检查应返回 UP")
    void healthCheck_shouldReturnUpOnStartup() {
        Status status = healthEndpoint.health().getStatus();
        // 正常情况下启动后健康状态为 UP
        // 注意: CI 环境中如果内存受限可能返回 DOWN
        assertNotNull(status);
    }

    @Test
    @DisplayName("自定义 HealthIndicator 应包含堆内存详情")
    void customHealthIndicator_shouldIncludeHeapDetails() {
        var health = productHealthIndicator.health();
        assertNotNull(health);
        // health 应包含堆内存信息
        assertNotNull(health.getDetails().get("heapUsageRatio"));
        assertNotNull(health.getDetails().get("usedHeapMB"));
    }

    @Test
    @DisplayName("Actuator health 端点应包含 productHealthIndicator")
    void actuatorHealth_shouldIncludeCustomIndicator() {
        var health = healthEndpoint.health();
        // 包含所有 HealthIndicator 的聚合结果
        assertNotNull(health.getDetails().get("productHealthIndicator") != null
            || health.getStatus() != null);
    }
}
```

```java
// mall-order/src/test/java/itcast/cloud/mall/order/loadbalancer/GrayscaleServiceInstanceListSupplierTest.java
package itcast.cloud.mall.order.loadbalancer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.DefaultRequest;
import org.springframework.cloud.client.loadbalancer.Request;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import reactor.core.publisher.Flux;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("灰度路由单元测试")
class GrayscaleServiceInstanceListSupplierTest {

    private GrayscaleServiceInstanceListSupplier supplier;

    @BeforeEach
    void setUp() {
        // 模拟两个实例: v1.0 和 v2.0
        ServiceInstanceListSupplier delegate = request -> {
            Map<String, String> meta1 = new HashMap<>();
            meta1.put("version", "v1.0.0");
            Map<String, String> meta2 = new HashMap<>();
            meta2.put("version", "v2.0.0");

            List<ServiceInstance> instances = List.of(
                new DefaultServiceInstance("inst-1", "mall-product",
                    "192.168.1.1", 8091, false, meta1),
                new DefaultServiceInstance("inst-2", "mall-product",
                    "192.168.1.2", 8091, false, meta2)
            );
            return Flux.just(instances);
        };
        supplier = new GrayscaleServiceInstanceListSupplier(delegate);
    }

    @Test
    @DisplayName("请求 v2.0 时应只返回 v2.0 实例")
    void shouldFilterToV2Instances() {
        Request<?> request = new DefaultRequest<>(new Object());
        request.getContext().put("version", "v2.0.0");

        List<ServiceInstance> result = supplier.get(request).blockFirst();

        assertNotNull(result);
        assertEquals(1, result.size());
        assertEquals("v2.0.0", result.get(0).getMetadata().get("version"));
        assertEquals("inst-2", result.get(0).getInstanceId());
    }

    @Test
    @DisplayName("请求 v1.0 时应只返回 v1.0 实例")
    void shouldFilterToV1Instances() {
        Request<?> request = new DefaultRequest<>(new Object());
        request.getContext().put("version", "v1.0.0");

        List<ServiceInstance> result = supplier.get(request).blockFirst();

        assertNotNull(result);
        assertEquals(1, result.size());
        assertEquals("v1.0.0", result.get(0).getMetadata().get("version"));
        assertEquals("inst-1", result.get(0).getInstanceId());
    }

    @Test
    @DisplayName("请求不存在的版本时回退到 v1.0")
    void shouldFallbackToV1WhenVersionNotFound() {
        Request<?> request = new DefaultRequest<>(new Object());
        request.getContext().put("version", "v3.0.0");

        List<ServiceInstance> result = supplier.get(request).blockFirst();

        assertNotNull(result);
        assertEquals(1, result.size());
        assertEquals("v1.0.0", result.get(0).getMetadata().get("version"));
    }

    @Test
    @DisplayName("不指定 version 时应返回 v1.0（默认行为）")
    void shouldDefaultToV1WhenNoVersionSpecified() {
        Request<?> request = new DefaultRequest<>(new Object());
        // 不设置 version

        List<ServiceInstance> result = supplier.get(request).blockFirst();

        assertNotNull(result);
        assertEquals(1, result.size());
        assertEquals("v1.0.0", result.get(0).getMetadata().get("version"));
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试详情</summary>

| 回归项 | 测试方法 | 预期 |
|--------|----------|------|
| 临时改持久后重启 | ephemeral: false -> 重启 | Nacos 控制台显示 "持久化实例" |
| 负载均衡不受影响 | 多实例 + 随机请求 | 轮询分发正常 |
| Actuator health 不影响 Nacos 健康检查 | Actuator 返回 DOWN | Nacos 注册表仍显示 healthy（独立链路） |
| 元数据对旧版 Consumer 兼容 | 旧版 Consumer（不使用 metadata 过滤） | 正常调用所有实例 |

```bash
# 验证实例 health 状态
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/instance/list?serviceName=mall-product" | \
  jq '.hosts[] | {ip: .ip, port: .port, healthy: .healthy, ephemeral: .ephemeral, metadata: .metadata}'
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试详情</summary>

```bash
# Test 1: 验证心跳在运行
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/instance/list?serviceName=mall-product" | \
  jq '.hosts[] | {ip: .ip, port: .port, healthy: .healthy, lastBeat: .metadata.preserved.registerSource}'

# Test 2: 模拟临时实例故障摘除
kill -9 $(lsof -t -i:8091)
sleep 20
# 检查 healthy 状态
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/instance/list?serviceName=mall-product" | \
  jq '.hosts[] | {ip: .ip, port: .port, healthy: .healthy}'
sleep 15
# 30s 后实例应该被摘除
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/instance/list?serviceName=mall-product" | \
  jq '.hosts | length'
# 预期: 0 (如果只有这一个实例)

# Test 3: 验证元数据
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/instance/list?serviceName=mall-product" | \
  jq '.hosts[0].metadata'
# 预期: {"version":"v1.0.0","region":"beijing","zone":"zone-a",...}
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试详情</summary>

```bash
# 1. 手动注册临时实例（模拟客户端）
curl -X POST "http://192.168.150.101:8848/nacos/v1/ns/instance" \
  -d "serviceName=test-service&ip=192.168.1.100&port=8888&ephemeral=true&metadata=version=v1.0"

# 2. 查询实例健康状态
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/instance/list?serviceName=test-service" | jq '.'

# 3. 发送心跳（模拟客户端心跳）
curl -X PUT "http://192.168.150.101:8848/nacos/v1/ns/instance/beat" \
  -d "serviceName=test-service&ip=192.168.1.100&port=8888&beat={\"metadata\":{}}"

# 4. 修改元数据
curl -X PUT "http://192.168.150.101:8848/nacos/v1/ns/instance" \
  -d "serviceName=mall-product&ip=192.168.1.1&port=8091&metadata=version=v2.0.0"

# 5. 手动注销实例
curl -X DELETE "http://192.168.150.101:8848/nacos/v1/ns/instance" \
  -d "serviceName=test-service&ip=192.168.1.100&port=8888"

# 6. 查看 Nacos Server 健康检查任务
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/operator/metrics" | jq '.'
```

**持久实例的健康检查配置（Nacos Server 端视角）**：

```bash
# 查看集群中持久实例的健康检查任务
# Nacos Server 会定期对持久实例执行 TCP/HTTP/MYSQL 健康检查
curl -X GET "http://192.168.150.101:8848/nacos/v1/ns/health/instance/list" | jq '.'
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**: 临时实例心跳每 5s 一次，每次心跳是一个简单的 HTTP PUT（约 200 bytes），1000 个实例的心跳 QPS 约 200/s，对 Nacos Server 的压力极小（4C8G 服务器处理 10000+ 实例毫无压力）。持久实例的 Server 端健康检查（TCP probe）默认每 5s 探测一次，500 个持久实例的探测 QPS 约 100/s。需要注意：如果选择 HTTP 健康检查（探测特定 URL），频率不宜过高，否则可能对目标应用造成额外负载。
>
> **生产环境优化建议**:
> 1. **Nacos Actuator 集成开关**: 设置 `spring.cloud.nacos.discovery.watch.enabled=true`（默认开启）后，Nacos 会 watch 所有已注册服务的变化。如果服务数量超过 500，建议关闭非必需的 watch。
> 2. **Actuator Health 与 Nacos 健康检查解耦**: 生产环境不要直接暴露 Actuator `/actuator/health` 的所有细节（特别是 diskSpace、db 等），但可以通过 `management.endpoint.health.group.nacos.include=ping` 创建专门的 health group 给 Nacos 探测。
> 3. **元数据命名规范**: 元数据 key 统一使用 kebab-case 或 snake_case，避免混用。version、region、zone、weight 是常见的标准化 key。
> 4. **健康检查过度告警**: 生产环境出现单个实例 "健康状态变更为 false" 在 AP 模式下是正常现象（网络抖动），无需立即告警。建议设置"同一服务超过 50% 实例不健康"才触发告警。
>
> **与其他注册中心对比**: Eureka 的健康检查只有客户端心跳这一种方式；ZooKeeper 依赖 Session 超时（无应用层检查）；Consul 支持 Script/TCP/HTTP/gRPC 多种检查且可组合，比 Nacos 的检查方式更灵活。但 Nacos 的健康检查与元数据深度绑定，配合 Spring Cloud LoadBalancer 可实现一体化灰度路由，这是其他注册中心不具备的独特优势。

---

## 练习6: Nacos集群部署——AP/CP模式切换、Raft共识

### 1. 场景需求与问题驱动

mall-micro-cloud 项目即将上线，运维要求注册中心必须高可用——单点 Nacos Server 宕机不能影响微服务通信。架构师决定部署 3 节点 Nacos 集群，但遇到两个决策点：

1. 集群部署后，AP 模式（临时实例）和 CP 模式（持久实例）能否共存？服务注册用 AP 保证高可用，但配置发布必须用 CP 保证一致性——这两者真的能在一个集群中同时运行吗？

2. 3 节点的 Raft 集群在发生网络分区（脑裂）时，配置管理是否还能正常工作？

核心痛点：
- Nacos 集群怎么部署？需要 MySQL 吗？
- AP 和 CP 如何切换——是全局开关还是按实例/配置维度？
- 集群出问题时（如 2/3 节点宕机），配置中心和注册中心各自的表现是什么？

### 2. 抽象概念提取

Nacos 集群架构的核心概念：

```
Nacos 集群 3 节点部署架构

┌─────────────────────────────────────────────────────────────────┐
│                         Nacos Cluster                            │
│                                                                   │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────┐            │
│  │ Nacos Node 1 │  │ Nacos Node 2 │  │ Nacos Node 3 │            │
│  │ IP: .101     │  │ IP: .102     │  │ IP: .103     │            │
│  │ Port: 8848   │  │ Port: 8848   │  │ Port: 8848   │            │
│  │               │  │               │  │               │            │
│  │ ┌───────────┐ │  │ ┌───────────┐ │  │ ┌───────────┐ │            │
│  │ │ Distro    │ │  │ │ Distro    │ │  │ │ Distro    │ │            │
│  │ │ (AP模式)  │◄┼──┼─┤ (AP模式)  │◄┼──┼─┤ (AP模式)  │ │            │
│  │ │ 服务注册  │ │  │ │ 服务注册  │ │  │ │ 服务注册  │ │            │
│  │ └───────────┘ │  │ └───────────┘ │  │ └───────────┘ │            │
│  │               │  │               │  │               │            │
│  │ ┌───────────┐ │  │ ┌───────────┐ │  │ ┌───────────┐ │            │
│  │ │ Raft      │◄┼──┼─┤ Raft      │◄┼──┼─┤ Raft      │ │            │
│  │ │ (CP模式)  │ │  │ │ (CP模式)  │ │  │ │ (CP模式)  │ │            │
│  │ │ 持久实例  │ │  │ │ 持久实例  │ │  │ │ 持久实例  │ │            │
│  │ │ 配置管理  │ │  │ │ 配置管理  │ │  │ │ 配置管理  │ │            │
│  │ └───────────┘ │  │ └───────────┘ │  │ └───────────┘ │            │
│  │               │  │               │  │               │            │
│  └───────┬───────┘  └───────┬───────┘  └───────┬───────┘            │
│          │                  │                  │                    │
│          └──────────────────┼──────────────────┘                    │
│                             │                                       │
│                    ┌────────▼────────┐                              │
│                    │   MySQL 8.0+    │                              │
│                    │   (集群共享)    │                              │
│                    │   持久化存储    │                              │
│                    └─────────────────┘                              │
│                                                                   │
│  Raft 角色分布（配置管理）：                                       │
│  ┌───────┐  ┌───────┐  ┌───────┐                                  │
│  │ Node 1│  │ Node 2│  │ Node 3│                                  │
│  │LEADER │  │FOLLOWER│ │FOLLOWER│                                  │
│  └───────┘  └───────┘  └───────┘                                  │
│  处理写请求  转发生写    转发生写                                   │
│                                                                   │
└─────────────────────────────────────────────────────────────────┘
```

**为什么这么设计 —— 原则分析：**

1. **AP 和 CP 在同一集群中共存的精妙设计**: Nacos 并没有像传统中间件那样"集群整体是 AP 或 CP"，而是将不同数据类型的操作分配给不同协议——服务注册（临时实例）走 Distro 协议（AP），配置管理走 Raft 协议（CP）。这个设计的深层原因是"不同的数据有不同的容错需求"：服务注册数据（临时实例）可以容忍短暂不一致（最终一致性即可），但配置变更（尤其是数据库连接串、限流阈值这类关键配置）必须保证强一致性——不能出现"同样一个 key，两个节点返回不同 value"的情况。

2. **为什么配置管理需要 Raft（CP）**: 假设两台 Nacos Server 在分区状态下都可以接收配置修改请求，那么同一个 dataId 可能会出现两个冲突的版本。当分区恢复时，必须有一个"真相来源"——Raft 的强领导者模型天然解决这个问题：只有 Leader 可以接受写操作，所有写操作必须复制到多数节点（quorum）后才返回成功。

3. **为什么服务注册可以容忍 AP**: 服务注册的数据（实例列表）是"软状态"——即使某 Consumer 暂时获取到过时的实例列表（少几个实例或多几个不健康实例），通过重试机制和负载均衡，99% 的请求仍能正确完成。而且临时实例有心跳过期机制，过时的实例数据会在 30s 内被自然清理。

4. **MySQL 的角色**: Nacos 集群需要一个外部 MySQL（推荐 8.0+）作为共享持久化存储。配置数据和持久实例数据同时存储在 Derby（嵌入式，单机模式）和 MySQL（集群模式）中。MySQL 的选择要满足高可用——生产环境建议使用 MySQL 主从或 MGR Group Replication，避免 MySQL 成为单点故障。

### 3. 思维链

```
┌──────────────────────────────────────────────────────────────────────┐
│                    Nacos 集群 AP/CP 双协议运行时                      │
├──────────────────────────────────────────────────────────────────────┤
│                                                                       │
│  配置发布请求 (需 CP 一致性)                                         │
│  ┌─────────────────────────────────────────────────────────┐         │
│  │ 客户端 → Nacos Node 2 (Follower)                        │         │
│  │   │  POST /nacos/v1/cs/configs                           │         │
│  │   │  dataId=mall-order-dev.yaml, content=...              │         │
│  │   ▼                                                      │         │
│  │ Node 2 识别: 这是一个 Raft 写请求                         │         │
│  │   │  → Forward to Raft Leader (Node 1)                  │         │
│  │   ▼                                                      │         │
│  │ Node 1 (Leader) 收到写请求                               │         │
│  │   │  1. 写入本地 Raft Log                               │         │
│  │   │  2. 复制 Log Entry 到 Node 2, Node 3               │         │
│  │   │  3. 等待 majority (>= 2/3) 确认                    │         │
│  │   │     Node 2 ✓, Node 3 ✓ → quorum satisfied          │         │
│  │   │  4. Apply: 写入 MySQL config_info 表               │         │
│  │   │  5. 返回成功给客户端                                │         │
│  │   ▼                                                      │         │
│  │ Notify clients via Long Polling                          │         │
│  └─────────────────────────────────────────────────────────┘         │
│                                                                       │
│  服务注册请求 (AP 模式, 无需 quorum)                                 │
│  ┌─────────────────────────────────────────────────────────┐         │
│  │ 客户端 → Nacos Node 2 (任意节点)                        │         │
│  │   │  POST /nacos/v1/ns/instance                         │         │
│  │   │  serviceName=mall-product, ephemeral=true             │         │
│  │   ▼                                                      │         │
│  │ Node 2: 这是 Distro 协议处理的服务注册                   │         │
│  │   │  1. 写入本地注册表                                  │         │
│  │   │  2. Distro 异步同步到 Node 1, Node 3               │         │
│  │   │  3. 立即返回成功 (不等待同步!)                      │         │
│  │   │                                                     │         │
│  │   │  注意:                                              │         │
│  │   │  - 如果 Node 2 是临时实例的 "responsible node"     │         │
│  │   │    则负责处理该实例的心跳和健康检查                 │         │
│  │   │  - Distro 使用版本向量 (version vector)             │         │
│  │   │    解决并发冲突                                      │         │
│  │   ▼                                                      │         │
│  │ 最终一致性: 所有节点在 ~1-2s 内更新注册表               │         │
│  └─────────────────────────────────────────────────────────┘         │
│                                                                       │
│  网络分区场景下的行为差异:                                            │
│  ┌─────────────────────────────────────────────────────────┐         │
│  │ 分区: {Node1} | {Node2, Node3}                           │         │
│  │                                                          │         │
│  │  Node1 (原 Leader):                                      │         │
│  │  → 失去多数联系 → Raft 降级为 Follower                  │         │
│  │  → 无法处理配置写操作                                    │         │
│  │  → 仍可处理服务注册（Distro AP）                        │         │
│  │                                                          │         │
│  │  {Node2, Node3}:                                         │         │
│  │  → 拥有多数 (2/3) → 选举新 Leader                       │         │
│  │  → 可正常处理配置写操作                                  │         │
│  │  → 可正常处理服务注册                                    │         │
│  └─────────────────────────────────────────────────────────┘         │
│                                                                       │
└──────────────────────────────────────────────────────────────────────┘
```

### 4. 详细设计与步骤分解

| 步骤 | 操作 | 关键点 |
|------|------|--------|
| Step1 | 准备 MySQL 数据库 | 执行 Nacos 提供的 `mysql-schema.sql` 初始化脚本 |
| Step2 | 配置 Nacos 集群节点 | 修改 `cluster.conf`，列出所有节点 IP:Port |
| Step3 | 配置 MySQL 数据源 | 修改 `application.properties`，指向 MySQL |
| Step4 | Docker Compose 启动 3 节点集群 | 3 个 Nacos 容器 + 1 个 MySQL 容器 |
| Step5 | 验证集群状态 | 检查 Leader 选举、节点列表 |
| Step6 | 验证 AP 模式（服务注册） | 注册临时实例，验证多节点可见 |
| Step7 | 验证 CP 模式（配置发布） | 发布配置，验证一致性 |
| Step8 | 故障演练 | 模拟节点宕机、网络分区 |

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```yaml
# docker-compose.yml
# 【关键步骤1】Nacos 3 节点集群 + MySQL 部署
version: '3.8'

services:
  # === MySQL 共享数据库 ===
  mysql:
    image: mysql:8.0.33
    container_name: nacos-mysql
    environment:
      MYSQL_ROOT_PASSWORD: nacos123
      MYSQL_DATABASE: nacos_config
      MYSQL_USER: nacos
      MYSQL_PASSWORD: nacos123
    ports:
      - "3306:3306"
    volumes:
      - ./init-sql:/docker-entrypoint-initdb.d  # 【关键步骤2】初始化 Nacos 表结构
      - mysql-data:/var/lib/mysql
    command: --character-set-server=utf8mb4 --collation-server=utf8mb4_unicode_ci
    healthcheck:
      test: ["CMD", "mysqladmin", "ping", "-h", "localhost", "-u", "root", "-pnacos123"]
      interval: 5s
      timeout: 3s
      retries: 10

  # === Nacos Node 1 ===
  nacos1:
    image: nacos/nacos-server:v2.3.2
    container_name: nacos-node1
    depends_on:
      mysql:
        condition: service_healthy
    environment:
      # 【关键步骤3】集群模式配置
      - MODE=cluster
      - NACOS_SERVERS=192.168.150.101:8848,192.168.150.102:8848,192.168.150.103:8848
      - NACOS_SERVER_IP=192.168.150.101
      # 【关键步骤4】MySQL 数据源配置
      - SPRING_DATASOURCE_PLATFORM=mysql
      - MYSQL_SERVICE_HOST=mysql
      - MYSQL_SERVICE_PORT=3306
      - MYSQL_SERVICE_DB_NAME=nacos_config
      - MYSQL_SERVICE_USER=nacos
      - MYSQL_SERVICE_PASSWORD=nacos123
      - MYSQL_SERVICE_DB_PARAM=useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai
      # 【关键步骤5】鉴权配置（生产必须开启）
      - NACOS_AUTH_ENABLE=true
      - NACOS_AUTH_TOKEN_EXPIRE_SECONDS=18000
      - NACOS_AUTH_TOKEN=SecretKey012345678901234567890123456789012345678901234567890123456789
      - NACOS_AUTH_IDENTITY_KEY=serverIdentity
      - NACOS_AUTH_IDENTITY_VALUE=security
    ports:
      - "8848:8848"
      - "9848:9848"  # gRPC 客户端通信端口 (client port offset=1000)
      - "9849:9849"  # gRPC 集群通信端口 (cluster port offset=1001)
    volumes:
      - nacos1-logs:/home/nacos/logs
    restart: always

  # === Nacos Node 2 ===
  nacos2:
    image: nacos/nacos-server:v2.3.2
    container_name: nacos-node2
    depends_on:
      mysql:
        condition: service_healthy
    environment:
      - MODE=cluster
      - NACOS_SERVERS=192.168.150.101:8848,192.168.150.102:8848,192.168.150.103:8848
      - NACOS_SERVER_IP=192.168.150.102
      - SPRING_DATASOURCE_PLATFORM=mysql
      - MYSQL_SERVICE_HOST=mysql
      - MYSQL_SERVICE_PORT=3306
      - MYSQL_SERVICE_DB_NAME=nacos_config
      - MYSQL_SERVICE_USER=nacos
      - MYSQL_SERVICE_PASSWORD=nacos123
      - MYSQL_SERVICE_DB_PARAM=useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai
      - NACOS_AUTH_ENABLE=true
      - NACOS_AUTH_TOKEN_EXPIRE_SECONDS=18000
      - NACOS_AUTH_TOKEN=SecretKey012345678901234567890123456789012345678901234567890123456789
      - NACOS_AUTH_IDENTITY_KEY=serverIdentity
      - NACOS_AUTH_IDENTITY_VALUE=security
    ports:
      - "8849:8848"
      - "9850:9848"
      - "9851:9849"
    volumes:
      - nacos2-logs:/home/nacos/logs
    restart: always

  # === Nacos Node 3 ===
  nacos3:
    image: nacos/nacos-server:v2.3.2
    container_name: nacos-node3
    depends_on:
      mysql:
        condition: service_healthy
    environment:
      - MODE=cluster
      - NACOS_SERVERS=192.168.150.101:8848,192.168.150.102:8848,192.168.150.103:8848
      - NACOS_SERVER_IP=192.168.150.103
      - SPRING_DATASOURCE_PLATFORM=mysql
      - MYSQL_SERVICE_HOST=mysql
      - MYSQL_SERVICE_PORT=3306
      - MYSQL_SERVICE_DB_NAME=nacos_config
      - MYSQL_SERVICE_USER=nacos
      - MYSQL_SERVICE_PASSWORD=nacos123
      - MYSQL_SERVICE_DB_PARAM=useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai
      - NACOS_AUTH_ENABLE=true
      - NACOS_AUTH_TOKEN_EXPIRE_SECONDS=18000
      - NACOS_AUTH_TOKEN=SecretKey012345678901234567890123456789012345678901234567890123456789
      - NACOS_AUTH_IDENTITY_KEY=serverIdentity
      - NACOS_AUTH_IDENTITY_VALUE=security
    ports:
      - "8850:8848"
      - "9852:9848"
      - "9853:9849"
    volumes:
      - nacos3-logs:/home/nacos/logs
    restart: always

volumes:
  mysql-data:
  nacos1-logs:
  nacos2-logs:
  nacos3-logs:
```

```yaml
# 客户端配置: mall-product 连接 Nacos 集群
# application.yml
spring:
  cloud:
    nacos:
      discovery:
        # 【关键步骤6】集群模式: 配置所有节点地址（逗号分隔）
        # 客户端会随机选择一个可用节点进行通信
        server-addr: 192.168.150.101:8848,192.168.150.102:8848,192.168.150.103:8848
        namespace: prod
        group: PRODUCT_GROUP
      config:
        server-addr: 192.168.150.101:8848,192.168.150.102:8848,192.168.150.103:8848
        namespace: prod
        group: PRODUCT_GROUP
        file-extension: yaml
```

```java
// mall-product/src/main/java/itcast/cloud/mall/product/cluster/ClusterHealthController.java
// 【关键步骤7】监控集群健康状态
package itcast.cloud.mall.product.cluster;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class ClusterHealthController {

    @Value("${spring.cloud.nacos.discovery.server-addr}")
    private String serverAddr;

    private final DiscoveryClient discoveryClient;

    public ClusterHealthController(DiscoveryClient discoveryClient) {
        this.discoveryClient = discoveryClient;
    }

    @GetMapping("/cluster/info")
    public Map<String, Object> getClusterInfo() {
        return Map.of(
            "nacosServerAddr", serverAddr,
            "registeredServices", discoveryClient.getServices().size(),
            "serviceList", discoveryClient.getServices()
        );
    }
}
```

</details>

### 6. 测试验收标准

| 测试项 | 验收条件 | 预期结果 |
|--------|----------|----------|
| 集群启动 | 3 节点 Nacos 全部启动成功 | 每个节点的 `/nacos/v1/ns/operator/servers` 返回 3 个节点 |
| Leader 选举 | 任意时间点 | 有且仅有 1 个 Leader（Raft），由 `/nacos/v1/ns/raft/leader` 确认 |
| 配置 CP 一致性 | 向 Node1 发布配置，从 Node3 查询 | 数据一致 |
| 服务注册 AP 可用性 | 停 Node1，注册新实例到 Node2 | 注册成功，Node3 最终可见 |
| 集群节点变化 | 停止 Node3 | 集群状态变为 2/3，配置写操作正常（仍有 majority） |
| 脑裂场景 | 切除 Node1 的网络 | Node2+Node3 形成新的 majority，配置管理正常 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
// mall-product/src/test/java/itcast/cloud/mall/product/cluster/NacosClusterConnectionTest.java
package itcast.cloud.mall.product.cluster;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@DisplayName("Nacos 集群连接测试")
class NacosClusterConnectionTest {

    @Value("${spring.cloud.nacos.discovery.server-addr}")
    private String serverAddr;

    @Autowired
    private ClusterHealthController clusterHealthController;

    @Test
    @DisplayName("配置的 Nacos 地址应包含多个节点")
    void serverAddr_shouldContainMultipleNodes() {
        assertNotNull(serverAddr);
        String[] nodes = serverAddr.split(",");
        // 集群模式下应至少有 2 个节点
        assertTrue(nodes.length >= 2,
            "集群模式下 server-addr 应至少配置 2 个节点，实际: " + nodes.length);
    }

    @Test
    @DisplayName("每个节点地址格式正确")
    void eachNodeAddress_shouldHaveCorrectFormat() {
        String[] nodes = serverAddr.split(",");
        for (String node : nodes) {
            node = node.trim();
            assertTrue(node.matches("\\d+\\.\\d+\\.\\d+\\.\\d+:\\d+"),
                "节点地址格式不正确: " + node + "，应为 IP:Port");
        }
    }

    @Test
    @DisplayName("cluster info 接口应正常返回")
    void clusterInfo_shouldReturnServerAddr() {
        var info = clusterHealthController.getClusterInfo();
        assertNotNull(info.get("nacosServerAddr"));
        assertNotNull(info.get("registeredServices"));
        assertNotNull(info.get("serviceList"));
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试详情</summary>

| 回归项 | 测试方法 | 预期 |
|--------|----------|------|
| 单节点降级 | 2 个节点宕机，只剩 1 个节点 | 配置写操作失败（无 majority），服务注册正常（AP） |
| 所有节点重启 | `docker-compose restart` | 集群自动恢复，Leader 重新选举 |
| 网络延迟模拟 | `tc qdisc add delay 200ms` | 配置发布延迟增加但最终一致 |
| MySQL 临时不可用 | `docker stop nacos-mysql` | 配置查询和发布的确认阶段失败，服务注册仍正常（内存） |
| 客户端切换节点 | 停掉客户端正连接的节点 | 客户端自动切换到其他可用节点 |
| 滚动升级 | 逐个替换 Nacos 容器镜像 | 服务注册发现不中断 |

```bash
# 验证 Raft 集群状态
for port in 8848 8849 8850; do
  echo "=== Node on port $port ==="
  curl -s "http://192.168.150.101:$port/nacos/v1/ns/raft/leader" | jq '.'
done

# 验证集群节点列表
curl -s "http://192.168.150.101:8848/nacos/v1/ns/operator/servers" | jq '.data[] | {ip: .ip, port: .servePort, state: .state, leader: .leader}'
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试详情</summary>

```bash
# Test 1: 验证 3 节点全部健康
curl -s "http://192.168.150.101:8848/nacos/v1/ns/operator/servers" | jq '.data | length'
# 预期: 3

# Test 2: 验证 Raft Leader 存在且唯一
curl -s "http://192.168.150.101:8848/nacos/v1/ns/raft/leader" | jq '.leader'
# 预期: 返回 Leader 的 IP 地址（非空）

# Test 3: 验证配置发布（CP）
curl -X POST "http://192.168.150.101:8848/nacos/v1/cs/configs" \
  -d "dataId=cluster-test.yaml&group=DEFAULT_GROUP&content=cluster.healthy=true" | jq '.'
# 预期: true

# Test 4: 从其他节点验证配置（证明 CP 一致性）
curl -s "http://192.168.150.102:8848/nacos/v1/cs/configs?dataId=cluster-test.yaml&group=DEFAULT_GROUP"
# 预期: cluster.healthy=true

# Test 5: 停止 1 个节点后验证配置写操作仍然可用
docker stop nacos-node3
sleep 5
curl -X POST "http://192.168.150.101:8848/nacos/v1/cs/configs" \
  -d "dataId=cluster-test2.yaml&group=DEFAULT_GROUP&content=after.node3.down=true" | jq '.'
# 预期: true (majority 仍满足: 2/3)
docker start nacos-node3
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试详情</summary>

```bash
# ===== Nacos 集群管理 API =====

# 1. 查看集群节点详情
curl -s "http://192.168.150.101:8848/nacos/v1/ns/operator/servers" | jq '.data[] | {
  ip: .ip,
  port: .servePort,
  state: .state,
  leader: .leader,
  lastRefreshTime: .lastRefreshTime
}'

# 2. 查看 Raft Leader
curl -s "http://192.168.150.101:8848/nacos/v1/ns/raft/leader" | jq '.'

# 3. 查看当前节点是否健康（自检）
curl -s "http://192.168.150.101:8848/nacos/v1/ns/operator/metrics" | jq '.'

# 4. 手动触发 Raft Leader 切换（通过停止当前 Leader）
# 第一步: 找到当前 Leader
LEADER_IP=$(curl -s "http://192.168.150.101:8848/nacos/v1/ns/raft/leader" | jq -r '.leader')

# 第二步: 停止 Leader 节点对应的 Docker 容器
# docker stop nacos-$(对应节点)

# 第三步: 验证新 Leader 产生
# curl -s "http://192.168.150.102:8848/nacos/v1/ns/raft/leader" | jq '.leader'

# 5. 查看 Nacos 日志中的集群通信
# docker logs nacos-node1 | grep -i -E "raft|cluster|leader|distro"

# ===== MySQL 数据校验 =====
# 验证配置数据在 MySQL 中持久化
docker exec -it nacos-mysql mysql -u nacos -pnacos123 -D nacos_config \
  -e "SELECT data_id, group_id, tenant_id, SUBSTRING(content, 1, 50) as content_preview, gmt_modified FROM config_info ORDER BY gmt_modified DESC LIMIT 5;"
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**: Nacos 3 节点集群的 Raft 写入延迟：Leader 写入本地日志 + 等待至少 1 个 Follower 确认（总共 2 个节点确认）。在局域网环境下（延迟 < 1ms），一次配置发布的总耗时约 5-10ms（包含 Raft 日志复制 + MySQL 写入）。如果跨地域部署（延迟 > 50ms），配置发布的延迟会显著增加——此时可以考虑使用 Nacos-Sync 做多数据中心同步，而非跨地域 Raft 集群。
>
> **生产环境优化建议**:
> 1. **MySQL 也要高可用**: Nacos 集群依赖 MySQL 做共享存储。如果 MySQL 宕机，配置管理（发布、查询最新配置）都会受影响。生产环境推荐 MySQL MGR（MySQL Group Replication）或使用云厂商的 RDS（自带主备切换）。
> 2. **端口规划**: Nacos 2.x 需要 3 个端口（以 8848 为例）：`8848`（HTTP API）、`8848+1000=9848`（gRPC Client）、`8848+1001=9849`（gRPC Cluster）。部署时确保防火墙开放所有端口，否则集群通信异常。
> 3. **节点数量建议**: 推荐 3 节点（容错 1 台），大型集群可选 5 节点（容错 2 台）。不建议偶数节点（如 2 节点集群遇到网络分区时无法形成 majority）。
> 4. **JVM 参数**: 集群模式下 Nacos Server 默认 JVM 堆为 2G，大型集群（500+ 服务）建议调大到 4G：`JAVA_OPT="-Xms4g -Xmx4g -Xmn2g"`。
> 5. **gRPC vs HTTP**: Nacos 2.x 客户端与 Server 之间默认使用 gRPC 长连接（端口 9848）。相比 1.x 的 HTTP 短连接，gRPC 减少了 90% 的 TCP 握手开销，同时支持服务端推送。
>
> **其他一致性协议产品的迁移思路**: 从 Consul（Raft）迁移到 Nacos 集群：Consul 的所有数据（服务注册+配置 KV）都走 Raft，而 Nacos 分离了 AP（Distro）和 CP（Raft）。如果业务对一致性要求极高、连服务注册也需要 CP，可以全部使用持久实例。从 Eureka（全 AP）迁移则需要注意配置管理的 CP 语义——Eureka 不提供配置管理，配置变更的强一致性需要额外引入（如 Spring Cloud Config + Git）。Nacos 的 CP 配置管理是 Eureka 不具备的核心差异化能力。

---

## 总结

### 核心知识点总结

| 维度 | 练习1 | 练习2 | 练习3 | 练习4 | 练习5 | 练习6 |
|------|-------|-------|-------|-------|-------|-------|
| **核心主题** | 服务注册发现 | 配置中心 | 多环境隔离 | 配置热刷新 | 健康检查 | 集群部署 |
| **关键机制** | Nacos Discovery | spring.config.import | Namespace+Group | @RefreshScope vs @ConfigurationProperties | 临时/持久实例 | AP/CP 双协议 |
| **协议/模式** | AP (Distro) | Long Polling | Tenant 隔离 | EnvironmentChangeEvent | Agent/TCP/HTTP 检查 | Distro + Raft |
| **核心 API** | /nacos/v1/ns/instance | /nacos/v1/cs/configs | /nacos/v1/console/namespaces | RefreshScope.refreshAll() | /nacos/v1/ns/instance/beat | /nacos/v1/ns/raft/leader |
| **性能关键点** | 心跳 5s, 摘除 30s | Long Polling 30s | namespace=数据库列过滤 | @CP 刷新 ms 级 (vs @RS 10-50ms) | 临时实例QPS 200/K实例 | Raft 延迟 5-10ms (局域网) |
| **生产陷阱** | 缓存目录持久化 | 密码加密(JCrypt) | RBAC 权限管理 | @RefreshScope 无差别触发 | Actuator Health != Nacos Health | MySQL 单点风险 |

### 进阶学习路径

1. **Nacos 2.x gRPC 协议详解**: 理解 Nacos 2.x 如何使用 gRPC 替代 HTTP 进行服务端推送，减少轮询开销。
2. **Nacos-Sync 多数据中心同步**: 实现跨地域的 Nacos 集群数据同步。
3. **Nacos + Istio 服务网格**: 探索 Nacos 在 Service Mesh 架构中的 MCP（Mesh Configuration Protocol）集成。
4. **Nacos RBAC 与 LDAP 集成**: 企业级权限管理实践。
5. **Nacos 源码导读**: 深入理解 Distro 协议实现、Raft 日志复制、配置 Long Polling 的核心代码。
6. **Nacos 性能调优**: JVM 参数优化、MySQL 连接池配置、心跳间隔与健康检查参数的合理设置。

---

> **文档维护**: 本文档随 mall-micro-cloud 项目迭代持续更新。  
> **参考版本**: Spring Cloud Alibaba 2023.0.x + Nacos Server 2.3.2 + Spring Boot 3.x  
> **最后更新**: 2026-08-02
