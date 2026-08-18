# Sentinel Skill — 流量控制与熔断降级中间件

> **一句话定位**：Sentinel 是阿里巴巴开源的流量控制与熔断降级中间件，在 mall-micro-cloud 中承担 API 限流、熔断降级、热点防护、系统自适应保护等核心能力。
> **项目模块**：mall-gateway（网关限流）、mall-test-service（Sentinel 测试）、mall-seckill-service（秒杀限流）
> **版本**：Sentinel 1.8.6 / Spring Cloud Alibaba 2023.x

---

## 1. 核心概念

### 1.1 流量控制（Flow Control）
| 控制模式 | 说明 | 适用场景 |
|---------|------|---------|
| QPS 限流 | 每秒最大请求数 | API 接口限流 |
| 线程数限流 | 最大并发线程数 | 慢调用隔离 |
| 关联限流 | 资源 A 关联资源 B 的流量 | 读写分离场景 |
| 链路限流 | 按调用链路的入口限流 | 精确控制特定调用来源 |

### 1.2 熔断降级（Circuit Breaking）
| 降级策略 | 说明 | 触发条件 |
|---------|------|---------|
| 慢调用比例 | 响应时间超过阈值 | RT > 500ms 比例 > 50% |
| 异常比例 | 异常占通过量的比例 | 异常比例 > 20% |
| 异常数 | 每分钟异常数 | 异常数 > 5 |

### 1.3 流量整形
| 模式 | 说明 |
|------|------|
| 直接拒绝 | 超限直接抛出异常，默认 |
| Warm Up | 预加热模式，从配置值逐步增加到最大值 |
| 匀速排队 | 请求排队等待，突发流量平滑处理 |

### 1.4 核心机制
- **滑动窗口**：统计时间窗口内的请求量，精度到毫秒级
- **责任链模式**：ProcessorSlotChain 串联多个处理节点
- **动态规则**：规则可通过控制台/API 动态修改，实时生效

---

## 2. 配置模板

### 2.1 Spring Boot 配置
```yaml
spring:
  cloud:
    sentinel:
      transport:
        dashboard: 192.168.150.101:8858
      eager: true
      web-context-unify: false
      datasource:
        ds1:
          nacos:
            server-addr: 192.168.150.101:8848
            data-id: ${spring.application.name}-sentinel-rules
            group-id: SENTINEL_GROUP
            rule-type: flow

# Feign 集成 Sentinel
feign:
  sentinel:
    enabled: true
```

### 2.2 Sentinel Dashboard 配置
```yaml
# 控制台启动参数
-Dserver.port=8858
-Dcsp.sentinel.dashboard.server=localhost:8858
-Dproject.name=sentinel-dashboard
```

---

## 3. 代码示例

### 3.1 @SentinelResource 限流
```java
@RestController
@RequestMapping("/api")
public class ProductController {

    @GetMapping("/product/{id}")
    @SentinelResource(
        value = "queryProduct",
        blockHandler = "handleBlock",
        fallback = "handleFallback"
    )
    public Result<Product> queryProduct(@PathVariable Long id) {
        Product product = productService.getById(id);
        if (product == null) {
            throw new RuntimeException("商品不存在");
        }
        return Result.success(product);
    }

    /** 限流处理（返回类型必须与业务方法一致） */
    public Result<Product> handleBlock(Long id, BlockException e) {
        return Result.error(429, "请求太频繁，请稍后再试");
    }

    /** 熔断降级处理 */
    public Result<Product> handleFallback(Long id, Throwable t) {
        return Result.error(500, "服务繁忙，请稍后重试");
    }
}
```

### 3.2 Feign 熔断
```java
@FeignClient(
    name = "product-service",
    fallbackFactory = ProductFallbackFactory.class
)
public interface ProductFeignClient {
    @GetMapping("/api/product/{id}")
    Result<Product> getProduct(@PathVariable Long id);
}

@Component
@Slf4j
public class ProductFallbackFactory implements FallbackFactory<ProductFeignClient> {
    @Override
    public ProductFeignClient create(Throwable cause) {
        return id -> {
            log.error("调用商品服务失败 id={}, cause={}", id, cause.getMessage());
            return Result.error(500, "商品服务不可用");
        };
    }
}
```

### 3.3 热点参数限流
```java
@GetMapping("/search")
@SentinelResource(
    value = "searchProduct",
    blockHandler = "handleBlock"
)
public Result<List<Product>> search(
    @RequestParam String keyword,
    @RequestParam(defaultValue = "1") Integer page
) {
    // 热点参数限流：根据 keyword 参数值限流
    return Result.success(productService.search(keyword, page));
}
```

---

## 4. 场景实战

### 4.1 网关限流
```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: product-route
          uri: lb://product-service
          predicates:
            - Path=/api/product/**
          filters:
            - name: RequestRateLimiter
              args:
                key-resolver: "#{@remoteAddrKeyResolver}"
                redis-rate-limiter.replenishRate: 100
                redis-rate-limiter.burstCapacity: 200
```

### 4.2 秒杀接口限流
```
策略：
1. 入口 QPS 限流：5000/s
2. 热点参数限流：单个 skuId 限流 100/s
3. 系统自适应保护：CPU > 80% 自动降级
4. 熔断降级：库存服务异常比例 > 20% 熔断
```

### 4.3 规则动态配置（Nacos 持久化）
```json
[
  {
    "resource": "queryProduct",
    "limitApp": "default",
    "grade": 1,
    "count": 100,
    "strategy": 0,
    "controlBehavior": 0,
    "clusterMode": false
  }
]
```

---

## 5. 面试必备

| 问题 | 要点 |
|------|------|
| Sentinel vs Hystrix？ | Sentinel 无锁化滑动窗口、细粒度、动态规则、生态完善 |
| 滑动窗口原理？ | 将时间窗口分为多个格子，统计格子内的请求量，格子和时间精度可配置 |
| 限流算法有哪些？ | 计数器、滑动窗口、令牌桶、漏桶 |
| 熔断降级三种策略？ | 慢调用比例、异常比例、异常数 |
| 热点参数限流？ | 根据参数值单独限流，如某个 skuId 单独限流 |
| 规则持久化？ | 推模式（Nacos/ZK 配置中心，控制台 → 配置中心 → Sentinel）|
| 系统自适应保护？ | 根据 Load/CPU/RT/入口 QPS 动态调整 |
| 如何与 Feign 集成？ | feign.sentinel.enabled=true + FallbackFactory |
| 如何与 Gateway 集成？ | 过滤器 + RedisRateLimiter + Sentinel 适配 |
| 链路限流？ | 指定某个调用链路的入口资源限流 |

---

## 6. 故障排查

### 6.1 控制台查看
```bash
# 访问 Sentinel Dashboard
http://192.168.150.101:8858

# 查看实时监控：簇点链路 → 监控
# 查看已配置规则：流控规则 / 熔断规则 / 热点规则
```

### 6.2 日志分析
```bash
# Sentinel 日志目录
${user.home}/logs/csp/

# 限流日志
tail -f ~/logs/csp/sentinel-block.log
# 记录被限流的请求

# 业务日志
tail -f ~/logs/csp/sentinel-record.log
# 记录 sentinel 初始化、规则加载

# 优雅降级日志
tail -f ~/logs/csp/sentinel-degrade.log
```

### 6.3 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 规则不生效 | 检查 controlBehavior/grade 配置 | 重启控制台，确认规则推送 |
| 限流误拦截 | 查看 block.log 被限流的请求 | 调整阈值，QPS 改为线程数限流 |
| 控制台无数据 | 检查 transport.dashboard 配置 | 确认控制台版本与客户端匹配 |
| 规则配置丢失 | 使用 Nacos 持久化 | 配置 datasource.nacos 自动加载 |

---

## 7. 参考链接

- [Sentinel 官方文档](https://sentinelguard.io/zh-cn/docs/introduction.html)
- [Sentinel 控制台部署](https://sentinelguard.io/zh-cn/docs/dashboard.html)
- [Spring Cloud Sentinel](https://spring-cloud-alibaba-group.github.io/github-pages/hoxton/en-us/index.html)