# 库存扣减接口 — Sentinel 限流熔断规则与 JMeter 压测指南

> **目标**：针对 `mall-product-service` 的库存扣减接口（`/skuInfo/deductStock`），配置 Sentinel 限流和熔断规则，并通过 JMeter 压测验证效果。
>
> **前置条件**：
> - Nacos 注册中心已启动（`192.168.150.101:8848`）
> - Sentinel Dashboard 已启动（`192.168.150.101:8858`，默认账号/密码 `sentinel/sentinel`）
> - `mall-gateway` 网关已启动（端口 `9000`）
> - `mall-product-service` 已启动（端口 `9001`）
> - `mall-order-service` 已启动（端口 `9004`）
> - JMeter 5.6.3 已安装

---

## 目录

- [1. 调用链路分析](#1-调用链路分析)
- [2. Sentinel 规则配置](#2-sentinel-规则配置)
- [3. JMeter 压测准备](#3-jmeter-压测准备)
- [4. 压测场景一：限流规则验证](#4-压测场景一限流规则验证)
- [5. 压测场景二：熔断规则验证（慢调用比例）](#5-压测场景二熔断规则验证慢调用比例)
- [6. 压测场景三：Feign 熔断降级验证](#6-压测场景三feign-熔断降级验证)
- [7. 附录](#7-附录)

---

## 1. 调用链路分析

### 1.1 完整调用链

```
用户请求（通过网关）
    │
    ▼
┌──────────────────────────────────────────────────────┐
│ mall-gateway (端口 9000)                              │
│ 路由: /api/order/** → mall-order-service             │
│ 过滤器: AuthGatewayFilterFactory (Token 校验)         │
│ 白名单: /api/product/** 已移除 → 需要 Token 认证      │
└──────────────────────────────────────────────────────┘
    │
    ▼
┌──────────────────────────────────────────────────────┐
│ mall-order-service (端口 9004)                        │
│ POST /order/create                                    │
│  → OrderServiceImpl.create()                          │
│    → 1. 保存订单、订单明细                             │
│    → 2. skuInfoFeignClient.deductStock(deductMap)    │  ← Feign 远程调用
│    → 3. 删除购物车                                     │
└──────────────────────────────────────────────────────┘
    │
    ▼  (Feign + Sentinel 整合)
┌──────────────────────────────────────────────────────┐
│ mall-product-service (端口 9001)                      │
│ POST /skuInfo/deductStock                             │  ← Sentinel 保护资源
│  → SkuInfoController.deductStock()                   │
│    → SkuInfoServiceImpl.decreaseStock()              │
│      ├── 60% 概率: Thread.sleep(800ms)  [慢调用]     │
│      └── 40% 概率: Thread.sleep(100ms)  [正常]       │
│      → 查询库存 → 校验 → 扣减 → 批量更新             │
└──────────────────────────────────────────────────────┘
    │
    ▼  (Feign 熔断降级)
┌──────────────────────────────────────────────────────┐
│ SkuInfoFallbackFactory (Feign 熔断降级)               │
│ 返回: Result.fail("库存服务不可用，请稍后重试")       │
└──────────────────────────────────────────────────────┘
```

### 1.2 关键代码分析

**SkuInfoFeignClient**（`mall-api` 模块）：

```java
@FeignClient(
    name = "mall-product-service",
    contextId = "skuInfo-feign",
    configuration = HeaderInterceptor.class,
    fallbackFactory = SkuInfoFallbackFactory.class)
public interface SkuInfoFeignClient {
    @PostMapping("/skuInfo/deductStock")
    Result deductStock(@RequestBody Map<Long, Integer> deductMap);
}
```

**SkuInfoServiceImpl.decreaseStock()**（`mall-product-service` 模块）中的延迟模拟逻辑：

```java
public void decreaseStock(Map<Long, Integer> deductMap) throws InterruptedException {
    // 模拟 60% 概率慢调用（耗时 800ms），40% 概率正常（耗时 100ms）
    int rand = (int) (Math.random() * 10);
    if (rand < 6) {
        Thread.sleep(800);  // 超过 500ms 阈值 → 慢调用
        log.info("慢查询：耗时 800ms");
    } else {
        Thread.sleep(100);  // 不超过 500ms → 正常
        log.info("正常查询：耗时 100ms");
    }
    // ... 库存扣减逻辑
}
```

**SkuInfoFallbackFactory**（`mall-api` 模块）：

```java
@Slf4j
@Component
public class SkuInfoFallbackFactory implements FallbackFactory<SkuInfoFeignClient> {
    @Override
    public SkuInfoFeignClient create(Throwable cause) {
        log.error("【熔断降级】SKU库存服务远程调用失败: {}", cause.getMessage(), cause);
        return new SkuInfoFeignClient() {
            @Override
            public Result deductStock(Map<Long, Integer> deductMap) {
                log.warn("【降级】扣减库存失败，库存服务不可用，请求参数: {}", deductMap);
                return Result.fail(ResultCodeEnum.valueOf("库存服务不可用，请稍后重试"));
            }
        };
    }
}
```

### 1.3 现有 Sentinel 配置状态

| 服务 | Sentinel 配置来源 | Feign Sentinel 整合 |
|------|------------------|-------------------|
| `mall-product-service` | 通过 `application-dev.yml` 导入 `nacos:sentinel.yml` | 未显式开启 `feign.sentinel.enabled` |
| `mall-order-service` | 通过 `application-dev.yml` 导入 `nacos:sentinel.yml` | 未显式开启 `feign.sentinel.enabled` |
| `mall-test-service` | 本地 `application.yml` 中完整配置 | 已开启 `feign.sentinel.enabled: true` |

---

## 2. Sentinel 规则配置

### 2.1 限流规则（Flow Rule）

#### 规则 1：扣减库存接口 QPS 限流 — 直接限流

| 配置项 | 值 | 说明 |
|--------|-----|------|
| **资源名** | `/skuInfo/deductStock` | 自动注册的 URL 资源 |
| **阈值类型** | QPS | 每秒请求数 |
| **单机阈值** | **10** | 每秒最多处理 10 个扣减请求 |
| **流控模式** | 直接 | 仅对当前接口限流 |
| **流控效果** | 快速失败 | 超过阈值直接拒绝 |

**适用场景**：防止库存扣减接口被突发流量打垮，保证数据库写入的稳定性。

**在 Sentinel Dashboard 配置**：
1. 浏览器访问 `http://192.168.150.101:8858`
2. 左侧菜单 → 簇点链路
3. 找到 `/skuInfo/deductStock` 资源（先通过 `curl` 调用一次接口，让 Sentinel 发现资源）
4. 点击右侧「+流控」按钮
5. 按上表配置规则，点击「新增」

#### 规则 2：扣减库存接口并发线程数限流

| 配置项 | 值 | 说明 |
|--------|-----|------|
| **资源名** | `/skuInfo/deductStock` | 自动注册的 URL 资源 |
| **阈值类型** | 并发线程数 | 同时处理请求数 |
| **单机阈值** | **5** | 最多 5 个线程同时扣减库存 |
| **流控模式** | 直接 | 仅对当前接口限流 |
| **流控效果** | 快速失败 | 超过阈值直接拒绝 |

**适用场景**：库存扣减涉及数据库行锁，并发线程过多会导致锁竞争加剧、事务超时。

### 2.2 熔断规则（Degrade Rule）

#### 规则 3：慢调用比例熔断

| 配置项 | 值 | 说明 |
|--------|-----|------|
| **资源名** | `/skuInfo/deductStock` | 自动注册的 URL 资源 |
| **降级策略** | **慢调用比例** | 根据响应时间判断 |
| **最大 RT** | **500** ms | 超过 500ms 算慢调用 |
| **比例阈值** | **0.5** (50%) | 慢调用占比超过 50% 触发熔断 |
| **最小请求数** | **5** | 统计窗口内至少 5 个请求才触发判断 |
| **统计时长** | **1000** ms | 1 秒统计窗口 |
| **熔断时长** | **10** 秒 | 熔断持续 10 秒后进入 HALF-OPEN 状态 |

**为什么这么配置？**
- `decreaseStock()` 中 60% 的请求耗时 800ms，远超 500ms 阈值 → 慢调用比例大概率超过 50%
- 最小请求数 5：避免样本太少误判
- 熔断时长 10 秒：给下游足够的恢复时间

**在 Sentinel Dashboard 配置**：
1. 簇点链路 → 找到 `/skuInfo/deductStock` → 点击「+降级」
2. 按上表配置，点击「新增」

#### 规则 4：异常比例熔断（扩展防护）

| 配置项 | 值 | 说明 |
|--------|-----|------|
| **资源名** | `/skuInfo/deductStock` | 自动注册的 URL 资源 |
| **降级策略** | **异常比例** | 根据异常率判断 |
| **比例阈值** | **0.2** (20%) | 异常率超过 20% 触发熔断 |
| **最小请求数** | **5** | 统计窗口内至少 5 个请求 |
| **统计时长** | **1000** ms | 1 秒统计窗口 |
| **熔断时长** | **10** 秒 | 熔断持续 10 秒 |

**适用场景**：当库存扣减因数据库连接失败、主键冲突、事务回滚等异常频发时，自动熔断保护。

### 2.3 规则持久化到 Nacos

由于 `mall-product-service` 已通过 `nacos:sentinel.yml` 配置了 Nacos 数据源，规则会自动持久化。确认 Nacos 配置中心中 `mall-product-service` 的 `sentinel.yml` 包含以下内容：

```yaml
spring:
  cloud:
    sentinel:
      transport:
        dashboard: 192.168.150.101:8858
        port: 8719
      eager: true
      datasource:
        flow:
          nacos:
            server-addr: 192.168.150.101:8848
            data-id: ${spring.application.name}-flow-rules
            group: SENTINEL_GROUP
            rule-type: flow
        degrade:
          nacos:
            server-addr: 192.168.150.101:8848
            data-id: ${spring.application.name}-degrade-rules
            group: SENTINEL_GROUP
            rule-type: degrade
```

---

## 3. JMeter 压测准备

### 3.1 创建测试计划

1. 启动 JMeter：`{JMETER_HOME}/bin/jmeter.bat`
2. 右键「测试计划」→ 添加 → 线程（用户）→ 线程组

### 3.2 配置 HTTP 请求默认值

右键「测试计划」→ 添加 → 配置元件 → **HTTP 请求默认值**：

| 配置项 | 值 |
|--------|-----|
| 协议 | `http` |
| 服务器名称或 IP | `localhost` |
| 端口号 | `9000`（通过网关压测，模拟真实调用链） |
| 内容编码 | `UTF-8` |

> **压测入口选择说明**：
> - **方案 A（推荐）**：通过网关 `localhost:9000` 压测，覆盖完整链路（需 Token 认证）
> - **方案 B**：直连 `mall-product-service` `localhost:9001`，仅测试库存接口（需 X-Gateway-Secret 头）
> - **方案 C**：直连 `mall-order-service` `localhost:9004`，测试下单链路

### 3.3 配置 HTTP 请求取样器

#### 方案 A（推荐 — 通过网关压测完整链路，需 Token 认证）

右键「线程组」→ 添加 → 取样器 → **HTTP 请求**：

| 配置项 | 值 |
|--------|-----|
| 方法 | `POST` |
| 路径 | `/api/order/order/create` |
| **Body** | |


```json
{"orderItemsList":[{"skuId":10001,"quantity":1,"price":99.9}],"cartIds":["1"]}
```

#### 方案 B（直连 — 仅压测库存接口）

| 配置项 | 值 |
|--------|-----|
| 方法 | `POST` |
| 路径 | `/skuInfo/deductStock` |
| **Body** | |

```json
{"10001":1,"10002":1}
```

### 3.4 配置 HTTP 信息头管理器

右键「HTTP 请求」→ 添加 → 配置元件 → **HTTP 信息头管理器**：

**方案 A（通过网关，需 Token 认证）**：

| 名称 | 值 |
|------|-----|
| `Content-Type` | `application/json` |
| `Accept` | `application/json` |
| `Authorization` | `Bearer ${token}` |

**方案 B（直连 product-service，需网关密钥）**：

| 名称 | 值 |
|------|-----|
| `Content-Type` | `application/json` |
| `Accept` | `application/json` |
| `X-Gateway-Secret` | `mall-micro-8080` |

### 3.5 配置登录请求 + Token 提取（方案 A 需要）

#### 步骤 1：添加登录 HTTP 请求

右键「测试计划」→ 添加 → 线程组（命名为"登录获取Token"）→ 添加 → 取样器 → **HTTP 请求**：

| 配置项 | 值 |
|--------|-----|
| 协议 | `http` |
| 服务器名称或 IP | `localhost` |
| 端口号 | `9000` |
| 方法 | `POST` |
| 路径 | `/api/user/login` |
| **Body** | |

```json
{"username":"admin","password":"admin"}
```

#### 步骤 2：添加正则表达式提取器

右键「登录获取Token」线程组中的 HTTP 请求 → 添加 → 后置处理器 → **正则表达式提取器**：

| 配置项 | 值 |
|--------|-----|
| 要检查的响应字段 | **信息头** |
| 引用名称 | `token` |
| 正则表达式 | `Authorization:\s*(.+)$` |
| 模板 | `$1$` |
| 匹配数字 | `1` |
| 默认值 | `error` |

#### 步骤 3：在压测线程组中使用变量

在压测线程组的 **HTTP 信息头管理器** 中：

| 名称 | 值 |
|------|-----|
| `Authorization` | `Bearer ${token}` |

### 3.6 添加监听器

1. 右键线程组 → 添加 → 监听器 → **查看结果树**
2. 右键线程组 → 添加 → 监听器 → **聚合报告**
3. 右键线程组 → 添加 → 监听器 → **用表格查看结果**

---

## 4. 压测场景一：限流规则验证

### 4.1 场景说明

验证规则 1（QPS 限流，阈值 10）是否生效：发送远超阈值的并发请求，观察限流效果。

### 4.2 JMeter 配置步骤

#### Step 1：配置 Sentinel 限流规则

在 Dashboard 中为 `/skuInfo/deductStock` 配置规则 1（QPS=10，直接，快速失败）。

#### Step 2：创建 JMeter 线程组

| 配置项 | 值 | 说明 |
|--------|-----|------|
| 线程数 | **50** | 50 个并发用户 |
| Ramp-up 时间 | **1** | 1 秒内启动全部线程 |
| 循环次数 | **1** | 每个线程执行 1 次 |
| 总请求数 | 50 | 约 50 QPS（远超阈值 10） |

#### Step 3：添加 HTTP 请求

使用方案 B（直连 port 9001）：

| 配置项 | 值 |
|--------|-----|
| 方法 | `POST` |
| 路径 | `/skuInfo/deductStock` |
| Body | `{"10001":1,"10002":1}` |

#### Step 4：配置 HTTP 信息头管理器

| 名称 | 值 |
|------|-----|
| `Content-Type` | `application/json` |
| `X-Gateway-Secret` | `mall-micro-8080` |

#### Step 5：添加响应断言（可选）

右键「HTTP 请求」→ 添加 → 断言 → **响应断言**：

| 配置项 | 值 |
|--------|-----|
| 字段 | `Response Code` |
| 匹配规则 | `Equals` |
| 测试模式 | `200` |

**用途**：断言通过的请求 = 正常处理；断言失败的请求 = 被限流拦截。

#### Step 6：添加监听器

1. 右键「线程组」→ 添加 → 监听器 → **查看结果树**
2. 右键「线程组」→ 添加 → 监听器 → **聚合报告**

### 4.3 预期结果

| 指标 | 预期值 | 说明 |
|------|--------|------|
| 通过请求数 | ≈ 10 | 受 QPS=10 限制 |
| 被拦截请求数 | ≈ 40 | 50 - 10 |
| 聚合报告 Error% | ≈ 80% | 50 个请求中约 10 个通过 |
| 平均响应时间 | 低 | 被拦截的请求快速返回，拉低平均值 |
| 控制台日志 | 约 10 条 "扣减库存" 日志 | 只有通过的请求会执行方法体 |

**观察点**：
1. 查看结果树中，绿色的请求（断言通过，返回 200）和红色的请求（断言失败，被限流）
2. 被限流的请求响应体应包含 `Blocked by Sentinel (flow limiting)` 或自定义错误
3. Dashboard 实时监控中可以看到通过 QPS 和拒绝 QPS 的曲线

---

## 5. 压测场景二：熔断规则验证（慢调用比例）

### 5.1 场景说明

验证规则 3（慢调用比例熔断）是否生效。由于 `decreaseStock()` 中 60% 的请求耗时 800ms（超过 500ms 阈值），持续压测后慢调用比例应超过 50%，触发熔断。

### 5.2 JMeter 配置步骤

#### Step 1：配置 Sentinel 熔断规则

在 Dashboard 中为 `/skuInfo/deductStock` 配置规则 3（慢调用比例，RT=500ms，比例=50%，最小请求数=5，熔断时长=10s）。

#### Step 2：创建 JMeter 线程组

| 配置项 | 值 | 说明 |
|--------|-----|------|
| 线程数 | **20** | 20 个并发用户 |
| Ramp-up 时间 | **2** | 2 秒内启动 |
| 循环次数 | **2** | 每个线程执行 2 次 |
| 总请求数 | 40 | 足够触发熔断 |

#### Step 3：添加 HTTP 请求

同场景一（方案 B 直连 port 9001）：

| 配置项 | 值 |
|--------|-----|
| 方法 | `POST` |
| 路径 | `/skuInfo/deductStock` |
| Body | `{"10001":1,"10002":1}` |

#### Step 4：配置 HTTP 信息头管理器

| 名称 | 值 |
|------|-----|
| `Content-Type` | `application/json` |
| `X-Gateway-Secret` | `mall-micro-8080` |

#### Step 5：添加监听器

1. 右键「线程组」→ 添加 → 监听器 → **查看结果树**
2. 右键「线程组」→ 添加 → 监听器 → **聚合报告**

### 5.3 预期结果

**阶段一（熔断前 — 约前 5-10 个请求）**：

| 指标 | 预期值 |
|------|--------|
| 正常响应 | 约 40% 的请求正常返回（100ms） |
| 慢调用 | 约 60% 的请求正常返回但较慢（800ms） |
| 异常 | 无（熔断前所有请求都执行方法） |

**阶段二（熔断触发后）**：

| 指标 | 预期值 |
|------|--------|
| 熔断后请求 | 全部被拦截，不进 Controller |
| 控制台日志 | 熔断后不再打印日志 |
| 响应结果 | 直接返回 `Blocked by Sentinel (DegradeException)` |

**阶段三（10 秒后 HALF-OPEN 探测）**：

| 指标 | 预期值 |
|------|--------|
| 探测请求 | 1 个请求被放行，进入 Controller |
| 如果仍然慢 | 继续熔断 10 秒 |
| 如果恢复正常 | 熔断器关闭，恢复正常 |

**观察点**：
1. 查看结果树中，响应时间从混合（100ms/800ms）突然变为极短（被熔断拦截）
2. 控制台日志从有到无
3. Dashboard 降级规则页面显示熔断状态变化
4. 聚合报告中 Error% 逐步上升（熔断后请求全部被拦截）

---

## 6. 压测场景三：Feign 熔断降级验证

### 6.1 场景说明

验证 `mall-order-service` 通过 Feign 调用 `mall-product-service` 时，当 `mall-product-service` 不可用（停止服务），`SkuInfoFallbackFactory` 是否返回兜底数据。

### 6.2 JMeter 配置步骤

#### Step 1：停止 mall-product-service

```bash
# 在 IDE 中停止 mall-product-service 的运行
```

#### Step 2：确认 feign.sentinel.enabled 已开启

在 `mall-order-service` 的 `application-dev.yml` 中添加：

```yaml
feign:
  sentinel:
    enabled: true
```

#### Step 3：创建 JMeter 线程组

| 配置项 | 值 | 说明 |
|--------|-----|------|
| 线程数 | **10** | 10 个并发用户 |
| Ramp-up 时间 | **1** | 1 秒内启动 |
| 循环次数 | **1** | 每个线程执行 1 次 |

#### Step 4：添加 HTTP 请求（通过网关 + Token 认证）

使用方案 A（通过网关压测完整链路）：

| 配置项 | 值 |
|--------|-----|
| 方法 | `POST` |
| 路径 | `/api/order/order/create` |
| **Body** | |

```json
{"orderItemsList":[{"skuId":10001,"quantity":1,"price":99.9}],"cartIds":["1"]}
```

#### Step 5：配置 HTTP 信息头管理器

确保已配置登录请求 + Token 提取（参考 3.5 节）：

| 名称 | 值 |
|------|-----|
| `Content-Type` | `application/json` |
| `Accept` | `application/json` |
| `Authorization` | `Bearer ${token}` |

#### Step 6：添加监听器

1. 右键「线程组」→ 添加 → 监听器 → **查看结果树**
2. 右键「线程组」→ 添加 → 监听器 → **聚合报告**

### 6.3 预期结果

| 指标 | 预期值 | 说明 |
|------|--------|------|
| 响应状态码 | 200（非 500） | Feign 降级返回的是正常 Result（带错误码） |
| 响应体中的 code | 非 200 | 如 `Result.fail("库存服务不可用，请稍后重试")` |
| `mall-order-service` 控制台日志 | 打印熔断降级日志 | `【熔断降级】SKU库存服务远程调用失败` |
| 响应时间 | 极短（ms 级） | Feign 熔断后不等待超时，直接返回降级数据 |
| 线程不阻塞 | 全部请求快速返回 | 不会因连接超时等待 30 秒 |

**对比实验**：

| 场景 | 预期结果 |
|------|----------|
| `mall-product-service` 正常 + 不限流 | 下单成功，库存扣减正常 |
| `mall-product-service` 正常 + QPS 限流 | 部分请求被限流，降级返回 |
| `mall-product-service` 宕机 | 全部请求 Feign 熔断降级 |
| `mall-product-service` 恢复后 | 请求自动恢复正常 |

---

## 7. 附录

### 7.1 聚合报告解读

| 表头 | 含义 | 正常值范围 |
|------|------|-----------|
| `# Samples` | 总请求数 | 等于 线程数 × 循环次数 |
| `Average` | 平均响应时间 | 限流场景下被拦截请求会拉低平均值 |
| `Min` | 最小响应时间 | 被限流/熔断的请求通常极快（< 5ms） |
| `Max` | 最大响应时间 | 正常处理 + 慢调用的请求 |
| `Std. Dev.` | 标准差 | 值越大表示响应时间波动越大 |
| `Error %` | 错误率 | 限流场景下 ≈ 限流比例；熔断场景下逐步升高 |
| `Throughput` | 实际吞吐量 | 不应超过 Sentinel 配置的 QPS 阈值 |
| `Received KB/sec` | 接收速率 | 与响应体大小和吞吐量相关 |
| `Sent KB/sec` | 发送速率 | 与请求体大小和吞吐量相关 |

### 7.2 Sentinel Dashboard 操作速查

| 操作 | 路径 |
|------|------|
| 查看簇点链路 | 左侧菜单 → 簇点链路 |
| 新增流控规则 | 簇点链路 → 资源右侧「+流控」按钮 |
| 新增降级规则 | 簇点链路 → 资源右侧「+降级」按钮 |
| 查看实时监控 | 左侧菜单 → 实时监控 |
| 查看已配置规则 | 左侧菜单 → 流控规则 / 降级规则 |
| 删除/修改规则 | 规则列表 → 右侧「编辑」/「删除」按钮 |

### 7.3 常见问题

**Q1：为什么在 Dashboard 中看不到 `/skuInfo/deductStock` 资源？**

A：Sentinel 是懒加载的，必须先调用一次接口才会在簇点链路中显示。执行：

```bash
curl -X POST http://localhost:9001/skuInfo/deductStock \
  -H "Content-Type: application/json" \
  -H "X-Gateway-Secret: mall-micro-8080" \
  -d '{"10001":1}'
```

**Q2：限流配置后 Error% 为 0，限流未生效？**

A：检查以下几点：
1. 确认 `feign.sentinel.enabled: true` 已配置（如果通过 Feign 调用）
2. 确认 Sentinel 依赖已引入（`spring-cloud-starter-alibaba-sentinel`）
3. 确认 `application.yml` 中 `spring.cloud.sentinel.transport.dashboard` 配置正确
4. 检查 Dashboard 中规则是否确实已保存

**Q3：熔断触发后，10 秒后还没恢复？**

A：可能的原因：
1. 熔断时长还没到：从熔断触发那一刻开始计算 10 秒
2. 探测请求再次触发熔断：HALF-OPEN 状态放行的探测请求仍然是慢调用，重新触发熔断
3. 需要在 Dashboard 中查看熔断器当前状态

**Q4：直连 `mall-product-service` 能限流，但通过网关就不行？**

A：网关层面也可能有超时、重试等配置。确认：
1. `mall-gateway` 的 `application.yml` 中是否有 `spring.cloud.sentinel` 配置
2. 网关是否将 `Content-Type` 请求头正确转发
3. 网关 Auth 过滤器配置是否正确（`GATHER_LIST_TAIL_FLAG` 解析问题）

**Q5：如何通过网关直连 `mall-product-service` 的库存接口？**

A：通过网关访问路径为 `/api/product/skuInfo/deductStock`，需要先在网关配置中添加 Token 认证，或确认 `/api/product/**` 是否在白名单中。

**Q6：如何从 Nacos 查看已持久化的规则？**

A：登录 Nacos 控制台（`http://192.168.150.101:8848/nacos`）：
1. 左侧菜单 → 配置管理 → 配置列表
2. 搜索 Data ID：`mall-product-service-flow-rules` 或 `mall-product-service-degrade-rules`
3. Group：`SENTINEL_GROUP`
4. 查看规则 JSON 内容

---

> **文档版本**：v2.0
> **生成日期**：2026-07-28
> **适用项目**：mall-micro-cloud
> **涉及服务**：mall-product-service（9001）、mall-order-service（9004）、mall-gateway（9000）
> **涉及接口**：`POST /skuInfo/deductStock`（库存扣减）、`POST /order/create`（创建订单）
> **涉及规则**：QPS限流、慢调用比例熔断、异常比例熔断、Feign熔断降级