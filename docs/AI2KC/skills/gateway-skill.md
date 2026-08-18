# Spring Cloud Gateway Skill — 网关中间件

> **一句话定位**：Spring Cloud Gateway 基于 WebFlux 的响应式 API 网关，在 mall-micro-cloud 中作为统一流量入口，承担路由转发、鉴权、限流、跨域等核心职责。
> **项目模块**：mall-gateway（网关模块，端口 9000）
> **版本**：Spring Cloud Gateway 4.x / Spring Boot 3.x / WebFlux

---

## 1. 核心概念

### 1.1 网关架构
```
Client → Gateway Handler Mapping → Predicate 匹配 → 
  [GlobalFilter × N + GatewayFilter × N] → Proxy Exchange → 后端服务
```

### 1.2 核心组件
| 组件 | 说明 |
|------|------|
| Route | 路由，由 ID、URI、Predicate、Filter 组成 |
| Predicate | 断言，匹配请求条件，决定是否转发 |
| GatewayFilter | 路由过滤器，作用于单个路由 |
| GlobalFilter | 全局过滤器，作用于所有路由 |

### 1.3 内置断言工厂
| 断言 | 说明 | 示例 |
|------|------|------|
| Path | 路径匹配 | - Path=/api/product/** |
| Method | HTTP 方法 | - Method=GET,POST |
| Header | 请求头 | - Header=X-Api-Version, v1 |
| Query | 查询参数 | - Query=page, \\d+ |
| Cookie | Cookie | - Cookie=token, \\w+ |
| Host | 主机名 | - Host=*.mall.com |
| RemoteAddr | 客户端 IP | - RemoteAddr=192.168.1.0/24 |
| Weight | 权重路由 | - Weight=group1, 80 |

---

## 2. 配置模板

### 2.1 基础路由配置
```yaml
spring:
  cloud:
    gateway:
      routes:
        - id: product-service
          uri: lb://mall-product-service
          predicates:
            - Path=/api/product/**
          filters:
            - StripPrefix=1
          order: 0

        - id: order-service
          uri: lb://mall-order-service
          predicates:
            - Path=/api/order/**
          filters:
            - StripPrefix=1
          order: 1
```

### 2.2 全局跨域配置
```yaml
spring:
  cloud:
    gateway:
      globalcors:
        cors-configurations:
          '[/**]':
            allowed-origins: "*"
            allowed-methods: "*"
            allowed-headers: "*"
            allow-credentials: true
            max-age: 3600
```

---

## 3. 代码示例

### 3.1 全局鉴权过滤器
```java
@Component
@Slf4j
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    private static final List<String> WHITE_LIST = Arrays.asList(
            "/api/user/login", "/api/user/register",
            "/api/product/search", "/favicon.ico"
    );

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();

        // 白名单直接放行
        if (WHITE_LIST.stream().anyMatch(path::startsWith)) {
            return chain.filter(exchange);
        }

        // 获取 Token
        String token = exchange.getRequest().getHeaders().getFirst("Authorization");
        if (token == null || !token.startsWith("Bearer ")) {
            return unauthorized(exchange, "Missing token");
        }

        // 验证 Token
        try {
            Claims claims = JwtUtil.parseToken(token.substring(7));
            // 传递用户信息到后端
            ServerWebExchange mutated = exchange.mutate()
                    .request(r -> r.header("X-User-Id", claims.get("userId").toString()))
                    .build();
            return chain.filter(mutated);
        } catch (Exception e) {
            return unauthorized(exchange, "Invalid token");
        }
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String msg) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        return exchange.getResponse().writeWith(
                Mono.just(exchange.getResponse().bufferFactory()
                        .wrap((msg).getBytes())));
    }

    @Override
    public int getOrder() {
        return -100; // 最高优先级
    }
}
```

### 3.2 自定义断言工厂
```java
@Component
public class VipRoutePredicateFactory
        extends AbstractRoutePredicateFactory<VipRoutePredicateFactory.Config> {

    public VipRoutePredicateFactory() {
        super(Config.class);
    }

    @Override
    public Predicate<ServerWebExchange> apply(Config config) {
        return exchange -> {
            String value = exchange.getRequest().getQueryParams().getFirst(config.getParam());
            return StringUtils.hasText(value) && value.equals(config.getValue());
        };
    }

    @Validated
    public static class Config {
        @NotEmpty private String param;
        @NotEmpty private String value;
    }
}
```

### 3.3 限流过滤器
```java
@Component
@RequiredArgsConstructor
public class RateLimiterFilter implements GlobalFilter, Ordered {

    private final RedisTemplate<String, String> redisTemplate;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String ip = exchange.getRequest().getRemoteAddress().getAddress().getHostAddress();
        String key = "gateway:rate:" + ip;

        Long count = redisTemplate.opsForValue().increment(key);
        if (count == 1) {
            redisTemplate.expire(key, 1, TimeUnit.SECONDS);
        }
        if (count > 100) { // 每秒最多 100 次
            exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
            return exchange.getResponse().setComplete();
        }
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() { return -50; }
}
```

---

## 4. 场景实战

### 4.1 统一鉴权
```
流程：
1. 请求进入网关
2. AuthGlobalFilter 拦截所有请求
3. 白名单直接放行（登录、注册、搜索）
4. 非白名单校验 JWT Token
5. 校验通过，将用户信息置入 Header 转发给后端
6. 校验失败，返回 401 未授权
```

### 4.2 灰度发布
```yaml
- id: product-service-v2
  uri: lb://mall-product-service-v2
  predicates:
    - Path=/api/product/**
    - Weight=gray, 10   # 10% 流量
  order: 0

- id: product-service-v1
  uri: lb://mall-product-service
  predicates:
    - Path=/api/product/**
    - Weight=gray, 90   # 90% 流量
  order: 1
```

### 4.3 路由优先级
路由按 order 从小到大匹配，未指定 order 按配置顺序匹配。

---

## 5. 面试必备

| 问题 | 要点 |
|------|------|
| Gateway vs Zuul 1.x？ | Gateway 基于 WebFlux 非阻塞，吞吐量高，官方推荐 |
| 路由匹配原理？ | Predicate 匹配 → 找到 Route → 执行 Filter 链 → 转发 |
| GatewayFilter vs GlobalFilter？ | 前者作用于单个路由，后者全局所有路由 |
| StripPrefix 作用？ | 去掉路径前缀，如 /api/product/1 → /product/1 |
| 跨域配置？ | globalcors.cors-configurations 配置跨域规则 |
| 限流实现？ | RedisRateLimiter 令牌桶算法 |
| 鉴权实现？ | GlobalFilter 校验 JWT/OAuth2 Token |
| 响应式编程？ | WebFlux + Reactor，Mono/Flux 非阻塞 |

---

## 6. 故障排查

### 6.1 路由失效
```bash
# 检查路由是否生效
curl http://localhost:9000/actuator/gateway/routes

# 查看路由详情
curl http://localhost:9000/actuator/gateway/routes/product-service
```

### 6.2 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 404 路由不匹配 | 检查 Predicate 路径 | 确认 Path 断言正确 |
| 鉴权失败 | 检查 Token 格式 | 确认 Authorization Header |
| 跨域错误 | 检查 CORS 配置 | 配置 allowed-origins |
| 超时 | 检查后端服务 | 增加超时时间 |

---

## 7. 参考链接

- [Spring Cloud Gateway 官方文档](https://docs.spring.io/spring-cloud-gateway/docs/current/reference/html/)
- [Spring WebFlux](https://docs.spring.io/spring-framework/reference/web/webflux.html)