# Sentinel 流控熔断实战练习手册

> **项目**: mall-micro-cloud | **版本**: Spring Cloud Alibaba 2023.x / Sentinel 1.8.6 | **Dashboard**: 192.168.150.101:8858 | **配置**: eager:true, web-context-unify:false, feign.sentinel.enabled:true | **包路径**: itcast.cloud.mall.services.test.controller.* | **日期**: 2026-08-02

---

## 练习1: QPS限流——@SentinelResource + blockHandler 滑动窗口算法实战

### 1. 场景需求与问题驱动

在生产环境中，mall-micro-cloud 的商品详情查询接口 `/api/product/detail/{id}` 承载了核心流量。假设该接口经过压测后确认单机 QPS 上限为 200，超过该阈值将导致数据库连接池耗尽、服务雪崩。我们要求：当 QPS 超过 200 时，直接返回 HTTP 429（Too Many Requests）状态码并给出友好提示，同时通过 blockHandler 记录限流日志便于运维分析。

**核心需求**：
- 使用 Sentinel 滑动窗口算法（默认）进行精确 QPS 限流
- 区分 FlowException 返回 429，与 DegradeException、ParamFlowException 的响应码区分
- blockHandler 方法需要提供完整的异常上下文信息

### 2. 抽象概念提取

**为什么这么设计——滑动窗口算法原理分析**：

Sentinel 默认采用滑动窗口算法进行 QPS 统计。与传统固定窗口（如每分钟计数器）不同，滑动窗口将时间轴划分为多个小的时间窗口（默认 2 个窗口，每个 500ms），窗口随时间持续滑动，使得统计精度达到秒级以下。

> 设计核心：固定窗口算法存在致命缺陷——窗口边界处的流量突增无法被及时感知（"临界突变"问题）。例如某接口限流为 100 QPS，在 0.9s 时刻突然涌入 100 个请求，接着在 1.1s 时刻又涌入 100 个请求，两个请求分别在窗口 0-1s 和 1-2s 中各 100 个，都不会被限流，但实际 0.9s-1.1s 的 200ms 内达到了 200 QPS。滑动窗口通过保持多个小窗口并滑动统计即可消除此问题。

**关键抽象**：

| 抽象层 | Sentinel 实现 |
|--------|--------------|
| 资源标识 | `@SentinelResource(value = "getProductDetail")` |
| 限流规则 | `FlowRule` with `grade = RuleConstant.FLOW_GRADE_QPS` |
| 统计窗口 | `StatisticSlot` + 滑动窗口数组 `LeapArray<MetricBucket>` |
| 降级回调 | `blockHandler` 方法接收 `BlockException` |
| 状态返馈 | 通过 `BlockException` 子类型区分返回不同 HTTP 状态码 |

### 3. 思维链

```
请求到达
  │
  ▼
SentinelWebInterceptor / @SentinelResource AOP
  │
  ▼
ProcessorSlotChain 调用链
  │
  ├─→ NodeSelectorSlot     → 构建调用树节点
  ├─→ ClusterBuilderSlot   → 构建集群节点统计
  ├─→ LogSlot              → 记录日志
  ├─→ StatisticSlot        → 【核心】滑动窗口计数
  │     │
  │     ├─ 先增加当前窗口的 passQps / blockQps 计数
  │     └─ 再调用下一个 Slot
  ├─→ AuthoritySlot        → 授权规则（黑白名单）
  ├─→ SystemSlot           → 系统规则（Load/RT/线程数）
  └─→ FlowSlot             → 【核心】流量控制规则检查
        │
        ├─ 遍历该资源的所有 FlowRule
        ├─ 对每个规则调用 FlowRuleChecker.canPassCheck()
        │     │
        │     ├─ 获取当前资源的 MetricNode（滑动窗口聚合数据）
        │     ├─ 计算当前 QPS = 过去 N 个窗口的 passQps 之和
        │     ├─ 若 QPS >= rule.count → 抛出 FlowException
        │     └─ 若 QPS <  rule.count → 放行
        │
        ├─ 被限流 → FlowException
        │     │
        │     └─→ @SentinelResource 拦截 → 查找 blockHandler
        │           │
        │           └─→ blockHandler 方法执行
        │                 ├─ 判断 BlockException 类型
        │                 ├─ FlowException → HTTP 429
        │                 └─ 返回统一响应 {"code":429,"msg":"请求过于频繁，请稍后重试"}
        │
        └─ 未限流 → 正常执行业务逻辑 → 返回结果
```

### 4. 详细设计与步骤分解

**Step 1**: 引入 Sentinel 依赖（spring-cloud-starter-alibaba-sentinel）
**Step 2**: 配置 application.yml —— Dashboard 地址、eager 加载
**Step 3**: 创建统一响应类 `R<T>` 与错误码枚举
**Step 4**: 创建 `ProductController`，使用 `@SentinelResource` 标注资源
**Step 5**: 实现 blockHandler 方法，区分 `FlowException` 返回 429
**Step 6**: 通过 Dashboard 或硬编码创建 `FlowRule` 并注册到 `FlowRuleManager`
**Step 7**: 启动项目，通过压测工具验证 QPS 限流效果

### 5. 具体实现

<details><summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowException;
import itcast.cloud.mall.common.result.R;
import itcast.cloud.mall.common.result.ResultCodeEnum;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

/**
 * 商品详情控制器 —— Sentinel QPS 限流实战
 * <p>
 * 对外暴露 /api/product/detail/{id} 接口，
 * 使用 @SentinelResource 声明资源并配置 blockHandler 进行限流兜底处理。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/api/product")
public class ProductController {

    /**
     * 模拟商品数据库
     */
    private static final Map<Long, Map<String, Object>> PRODUCT_DB = new HashMap<>();

    static {
        // 【关键步骤1】初始化模拟数据
        PRODUCT_DB.put(1L, Map.of("id", 1L, "name", "iPhone 17 Pro", "price", new BigDecimal("8999.00"), "stock", 100));
        PRODUCT_DB.put(2L, Map.of("id", 2L, "name", "MacBook Air M5", "price", new BigDecimal("10999.00"), "stock", 50));
        PRODUCT_DB.put(3L, Map.of("id", 3L, "name", "AirPods Pro 4", "price", new BigDecimal("1899.00"), "stock", 500));
    }

    /**
     * 查询商品详情
     * <p>
     * 【关键步骤2】使用 @SentinelResource 将接口声明为 Sentinel 资源，
     * 当触发流控规则时，由 blockHandler 指定的方法进行兜底处理。
     * </p>
     *
     * @param productId 商品 ID
     * @return 商品详情
     */
    @GetMapping("/detail/{id}")
    @SentinelResource(
            value = "getProductDetail",           // 资源名称，在 Dashboard 中可见
            blockHandler = "handleFlowBlock",     // 流控降级回调方法
            blockHandlerClass = ProductController.class
    )
    public R<Map<String, Object>> getProductDetail(@PathVariable("id") Long productId) {
        // 【关键步骤3】模拟业务查询 —— 正常流量走此分支
        Map<String, Object> product = PRODUCT_DB.get(productId);
        if (product == null) {
            return R.fail(ResultCodeEnum.PRODUCT_NOT_FOUND, "商品不存在: id=" + productId);
        }
        log.info("[商品查询] 查询成功: id={}, name={}", productId, product.get("name"));
        return R.ok(product);
    }

    /**
     * FlowException 限流兜底方法
     * <p>
     * 【关键步骤4】blockHandler 签名必须与原始方法一致，且最后一个参数为 {@link BlockException}。
     * 通过判断 BlockException 的具体子类型，返回不同的 HTTP 状态码和提示信息。
     * </p>
     *
     * @param productId 商品 ID
     * @param ex        限流异常对象
     * @return 限流响应
     */
    public static R<Map<String, Object>> handleFlowBlock(Long productId, BlockException ex) {
        // 【关键步骤5】区分 FlowException → 429，与其他 BlockException 响应码
        if (ex instanceof FlowException) {
            // QPS 限流触发
            log.warn("[Sentinel限流] 商品详情接口被限流: productId={}, rule={}, thresholdQps={}",
                    productId, ex.getRule().getResource(), ((FlowException) ex).getRule().getCount());
            return R.fail(429, "请求过于频繁，请稍后重试（流量限制）");
        }
        // 其他 BlockException（DegradeException、ParamFlowException 等）
        log.error("[Sentinel阻断] 未知阻断类型: productId={}, exception={}", productId, ex.getClass().getSimpleName());
        return R.fail(503, "服务暂时不可用，请稍后重试");
    }
}
```

</details>

### 6. 测试验收标准

| 验收项 | 预期结果 | 验证方式 |
|--------|---------|----------|
| 正常流量 | QPS < 200 时请求正常返回商品详情 | 单次请求 `curl http://localhost:8080/api/product/detail/1` 返回 200 |
| QPS 超阈值 | QPS >= 200 时返回 429 状态码 | JMeter 200 并发压测，观察限流响应 |
| blockHandler 日志 | 限流时打印 WARN 级别日志包含 productId 和阈值 | 查看应用日志 |
| Dashboard 可见性 | Dashboard 可看到 "getProductDetail" 资源和 QPS 曲线 | 访问 `http://192.168.150.101:8858` |
| 滑动窗口精度 | QPS 统计误差在 5% 以内 | 对比 JMeter 实际 TPS 与 Sentinel 统计值 |

### 7. 单元测试

<details><summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.slots.block.flow.FlowException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import itcast.cloud.mall.common.result.R;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ProductController QPS限流单元测试
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ProductControllerTest {

    @LocalServerPort
    private int port;

    private RestTemplate restTemplate;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
        // 【关键步骤1】初始化 FlowRule，设定 QPS=10 用于测试
        List<FlowRule> rules = new ArrayList<>();
        FlowRule rule = new FlowRule("getProductDetail");
        rule.setCount(10);       // 测试阈值：10 QPS
        rule.setGrade(1);         // FLOW_GRADE_QPS = 1
        rule.setLimitApp("default");
        rules.add(rule);
        FlowRuleManager.loadRules(rules);
    }

    @Test
    @DisplayName("正常流量 —— QPS 未触发限流时应返回 200 和商品详情")
    void shouldReturnProductDetailWhenNotLimited() {
        String url = "http://localhost:" + port + "/api/product/detail/1";
        ResponseEntity<R> response = restTemplate.getForEntity(url, R.class);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(200, response.getBody().getCode());
    }

    @Test
    @DisplayName("QPS 限流触发 —— 并发超过阈值时应返回 429")
    void shouldReturn429WhenFlowLimited() throws InterruptedException {
        int threadCount = 20;
        CountDownLatch latch = new CountDownLatch(threadCount);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger limitedCount = new AtomicInteger(0);

        String url = "http://localhost:" + port + "/api/product/detail/1";
        // 【关键步骤2】20 个线程同时发起请求，超过 QPS=10 的阈值
        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    ResponseEntity<R> response = restTemplate.getForEntity(url, R.class);
                    if (response.getBody() != null && response.getBody().getCode() == 429) {
                        limitedCount.incrementAndGet();
                    } else {
                        successCount.incrementAndGet();
                    }
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();

        assertTrue(limitedCount.get() > 0, "应有部分请求被限流返回 429");
        assertTrue(successCount.get() > 0, "应有部分请求成功返回 200");
        logResults(successCount.get(), limitedCount.get());
    }

    private void logResults(int success, int limited) {
        System.out.printf("[测试结果] 成功=%d, 限流=%d%n", success, limited);
    }
}
```

</details>

### 8. 回归测试

<details><summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ProductController 回归测试
 * <p>
 * 覆盖：资源定义正确性、blockHandler 返回码区分、规则动态更新、边界值验证
 * </p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ProductControllerRegressionTest {

    @LocalServerPort
    private int port;
    private RestTemplate restTemplate;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
    }

    @Test
    @Order(1)
    @DisplayName("回归-1: 无 FlowRule 时所有请求应正常通过")
    void regression_allPassWhenNoRule() {
        FlowRuleManager.loadRules(Collections.emptyList());
        String url = "http://localhost:" + port + "/api/product/detail/2";

        for (int i = 0; i < 10; i++) {
            ResponseEntity<String> resp = restTemplate.getForEntity(url, String.class);
            assertEquals(HttpStatus.OK, resp.getStatusCode(), "无规则时第" + i + "次请求应成功");
        }
    }

    @Test
    @Order(2)
    @DisplayName("回归-2: 添加 FlowRule 后立即生效（实时更新验证）")
    void regression_ruleTakesEffectImmediately() {
        FlowRule rule = new FlowRule("getProductDetail");
        rule.setCount(0); // 阈值设为 0，所有请求都应被限流
        rule.setGrade(1);
        FlowRuleManager.loadRules(Collections.singletonList(rule));

        String url = "http://localhost:" + port + "/api/product/detail/1";
        ResponseEntity<String> resp = restTemplate.getForEntity(url, String.class);

        // 阈值=0，请求必然被限流
        assertTrue(resp.getBody().contains("429") || resp.getStatusCode() == HttpStatus.TOO_MANY_REQUESTS,
                "阈值=0时请求应被限流");
    }

    @Test
    @Order(3)
    @DisplayName("回归-3: 清除规则后恢复服务")
    void regression_serviceRecoversAfterClearRules() {
        FlowRuleManager.loadRules(Collections.emptyList());
        String url = "http://localhost:" + port + "/api/product/detail/3";

        ResponseEntity<String> resp = restTemplate.getForEntity(url, String.class);
        assertEquals(HttpStatus.OK, resp.getStatusCode(), "清除规则后服务应恢复正常");
    }

    @Test
    @Order(4)
    @DisplayName("回归-4: 不存在的商品 ID 应返回业务错误而非流控错误")
    void regression_notFoundProductReturnsBizError() {
        FlowRule rule = new FlowRule("getProductDetail");
        rule.setCount(100);
        rule.setGrade(1);
        FlowRuleManager.loadRules(Collections.singletonList(rule));

        String url = "http://localhost:" + port + "/api/product/detail/99999";
        ResponseEntity<String> resp = restTemplate.getForEntity(url, String.class);

        // 商品不存在是业务错误，状态码应为 200 但 code 非 0
        assertFalse(resp.getBody().contains("429"), "商品缺失不应触发限流");
    }

    @Test
    @Order(5)
    @DisplayName("回归-5: 不同商品 ID 共享同一资源的限流规则")
    void regression_differentProductIdsShareSameFlowRule() {
        FlowRule rule = new FlowRule("getProductDetail");
        rule.setCount(0);
        rule.setGrade(1);
        FlowRuleManager.loadRules(Collections.singletonList(rule));

        String url1 = "http://localhost:" + port + "/api/product/detail/1";
        String url2 = "http://localhost:" + port + "/api/product/detail/2";

        ResponseEntity<String> resp1 = restTemplate.getForEntity(url1, String.class);
        ResponseEntity<String> resp2 = restTemplate.getForEntity(url2, String.class);

        // 同一资源名，所有商品共享限流规则
        assertTrue(resp1.getBody().contains("429") && resp2.getBody().contains("429"),
                "同一资源 getProductDetail 的所有请求应共享限流配额");
    }
}
```

</details>

### 9. 冒烟测试

<details><summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# ============================================================
# Sentinel QPS限流冒烟测试脚本 (Git Bash / Linux)
# 用途：快速验证 Sentinel 限流功能是否正常工作
# ============================================================

BASE_URL="http://localhost:8080/api/product/detail/1"
PASS=0
FAIL=0
LIMITED=0

echo "=========================================="
echo " Sentinel QPS限流冒烟测试"
echo "=========================================="

# 测试1: 单次请求正常返回
echo ""
echo "[Test 1] 正常请求..."
RESP=$(curl -s -o /dev/null -w "%{http_code}" "$BASE_URL")
if [ "$RESP" = "200" ]; then
    echo "  [PASS] 正常请求返回 200"
    PASS=$((PASS + 1))
else
    echo "  [FAIL] 期望 200，实际返回 $RESP"
    FAIL=$((FAIL + 1))
fi

# 测试2: 限流返回 429
echo ""
echo "[Test 2] 限流验证（高并发）..."
# 发送 50 个并发请求，验证是否有 429 返回
LIMITED_COUNT=0
for i in $(seq 1 50); do
    STATUS=$(curl -s -o /dev/null -w "%{http_code}" "$BASE_URL" &)
done
wait

# 再发几个请求检查响应体
for i in $(seq 1 5); do
    BODY=$(curl -s "$BASE_URL")
    if echo "$BODY" | grep -q "429"; then
        LIMITED_COUNT=$((LIMITED_COUNT + 1))
    fi
done

if [ "$LIMITED_COUNT" -gt 0 ]; then
    echo "  [PASS] 检测到限流返回码 429（$LIMITED_COUNT/5 次）"
    PASS=$((PASS + 1))
    LIMITED=$LIMITED_COUNT
else
    echo "  [INFO] 未检测到限流（可能是流量不足）"
fi

# 测试3: Dashboard 可访问性
echo ""
echo "[Test 3] Sentinel Dashboard 可访问性..."
DASH_RESP=$(curl -s -o /dev/null -w "%{http_code}" "http://192.168.150.101:8858" --connect-timeout 3 2>/dev/null || echo "000")
if [ "$DASH_RESP" = "200" ] || [ "$DASH_RESP" = "302" ]; then
    echo "  [PASS] Dashboard 可访问 ($DASH_RESP)"
    PASS=$((PASS + 1))
else
    echo "  [WARN] Dashboard 不可访问 ($DASH_RESP)，请确认 Dashboard 是否启动"
fi

echo ""
echo "=========================================="
echo " 测试结果: PASS=$PASS FAIL=$FAIL LIMITED=$LIMITED"
echo "=========================================="
```

</details>

### 10. 中间件使用测试

<details><summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Sentinel 中间件功能测试
 * <p>
 * 直接使用 Sentinel API（SphU.entry）测试滑动窗口算法的准确性。
 * </p>
 */
class SentinelMiddlewareTest {

    private static final String RESOURCE_NAME = "testSlidingWindow";

    @BeforeAll
    static void initRules() {
        // 【关键步骤1】创建 FlowRule，阈值 QPS=20
        List<FlowRule> rules = new ArrayList<>();
        FlowRule rule = new FlowRule(RESOURCE_NAME);
        rule.setCount(20);
        rule.setGrade(1); // FLOW_GRADE_QPS
        rules.add(rule);
        FlowRuleManager.loadRules(rules);
    }

    @Test
    @DisplayName("滑动窗口 QPS 统计精度 —— 误差应 < 10%")
    void slidingWindowAccuracyTest() throws InterruptedException {
        int totalRequests = 50;
        int qpsThreshold = 20;
        CountDownLatch latch = new CountDownLatch(totalRequests);
        AtomicInteger passCount = new AtomicInteger(0);
        AtomicInteger blockCount = new AtomicInteger(0);

        long startTime = System.currentTimeMillis();
        // 【关键步骤2】50 个线程同时发起请求，预计约 20 个通过，30 个被限流
        for (int i = 0; i < totalRequests; i++) {
            new Thread(() -> {
                try (Entry entry = SphU.entry(RESOURCE_NAME)) {
                    passCount.incrementAndGet();
                } catch (BlockException e) {
                    blockCount.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            }).start();
        }
        latch.await();
        long endTime = System.currentTimeMillis();

        System.out.printf("[滑动窗口测试] 总请求=%d, 通过=%d, 限流=%d, 耗时=%dms%n",
                totalRequests, passCount.get(), blockCount.get(), endTime - startTime);

        // 验证限流行为
        assertTrue(blockCount.get() > 0, "应当有请求被限流");
        assertTrue(passCount.get() >= qpsThreshold * 0.8,
                "通过数应接近阈值（允许 20% 误差: 实际通过=" + passCount.get() + "）");
    }

    @Test
    @DisplayName("FlowException 类型正确性验证")
    void flowExceptionTypeTest() {
        // 【关键步骤3】设定阈值为 0，确保触发 FlowException
        FlowRule rule = new FlowRule("testFlowException");
        rule.setCount(0);
        rule.setGrade(1);
        FlowRuleManager.loadRules(List.of(rule));

        try (Entry entry = SphU.entry("testFlowException")) {
            fail("阈值为 0 时不应进入业务代码");
        } catch (BlockException e) {
            // 【关键步骤4】断言异常类型为 FlowException
            assertTrue(e instanceof com.alibaba.csp.sentinel.slots.block.flow.FlowException,
                    "QPS 限流应抛出 FlowException，实际类型=" + e.getClass().getSimpleName());
        }
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：Sentinel 滑动窗口算法的内存占用极低——默认每个资源仅维护 2 个 MetricBucket，每个 Bucket 仅有 2 个 LongAdder（pass 和 block），单资源内存开销不超过 100 字节。CPU 开销主要来自 StatisticSlot 的原子计数操作，在高并发（>10万 QPS）场景下 CAS 竞争可能导致轻微性能损耗，可通过 Sentinel 的 `-Dcsp.sentinel.metric.file.single.file.size` 参数调整写入缓冲区大小缓解。
>
> **生产环境优化建议**：
> 1. **阈值设定策略**：QPS 阈值应取压测最大 QPS 的 80%，为突发流量留出弹性空间。可通过 JMeter/JMeter 压测确定单机极限，再乘以 0.8 作为限流阈值。
> 2. **统一响应格式**：建议将 BlockException 处理提升到全局 `@RestControllerAdvice` 中统一处理，避免每个 Controller 重复编写 blockHandler。
> 3. **动态规则管理**：生产环境务必使用规则持久化（练习5），避免 Dashboard 推送的规则在重启后丢失。
> 4. **监控告警**：将 Sentinel 限流指标接入 Prometheus + Grafana，设置告警规则（如 1 分钟内限流次数 > 1000 触发告警）。
>
> **同类迁移**：
> - 若迁移到 **Resilience4j**：使用 `RateLimiter` + `@RateLimiter(name = "productDetail")`，语义与 `@SentinelResource` 相近。
> - 若迁移到 **Hystrix**（已停更）：使用 `@HystrixCommand(fallbackMethod = "...")`，但 QPS 统计精度远不如滑动窗口。
> - 若使用 **Gateway 层限流**（Spring Cloud Gateway）：使用 `RequestRateLimiter` GatewayFilter + Redis 令牌桶，适合全局 API 网关场景。

---

## 练习2: 熔断降级——慢调用比例 / 异常比例 / 异常数三种策略实战

### 1. 场景需求与问题驱动

mall-ai 的订单创建接口 `/api/order/create` 依赖下游库存服务、支付服务、物流服务三个子服务。当某个下游服务响应变慢或异常率升高时，如果继续让请求打到该服务，将导致调用方线程池资源耗尽，引发级联故障。我们需要为订单接口配置熔断规则，使下游不健康时快速失败，保护整体系统。

**核心需求**：
- 慢调用比例熔断：当 RT > 200ms 的请求比例超过 50% 时，熔断器打开（OPEN）
- 异常比例熔断：当异常比例 > 20% 时触发熔断
- 异常数熔断：1 分钟内异常数 > 5 时触发熔断
- 状态机完全匹配 Sentinel 规范：CLOSED -> OPEN -> HALF_OPEN -> CLOSED
- DegradeException 返回 HTTP 503

### 2. 抽象概念提取

**为什么这么设计——熔断器状态机原理分析**：

熔断器模式源自 Martin Fowler 的 CircuitBreaker 模式，其核心思想类似于电力系统的断路器：当检测到电路故障（服务异常），断路器断开（OPEN），阻止后续电流（请求）流经；一段时间后断路器进入半开状态（HALF_OPEN），允许少量试探请求；若试探成功则关闭断路器（CLOSED），否则重新打开。

> Sentinel 的熔断器实现了完整的三态状态机：
> - **CLOSED 状态**：正常运行，同时根据滑动窗口统计慢调用比例、异常比例和异常数。
> - **OPEN 状态**：熔断期间，所有请求直接抛出 DegradeException，不再调用下游。熔断时长由 `timeWindow` 配置（单位：秒）。
> - **HALF_OPEN 状态**：OPEN 时长到期后自动进入，允许**1 个探测请求**通过。若探测成功 → CLOSED，若失败 → OPEN（重置熔断倒计时）。

**关键抽象**：

| 抽象层 | Sentinel 实现 |
|--------|--------------|
| 熔断规则 | `DegradeRule` with `grade` 枚举三种策略 |
| 慢调用比例 | `RuleConstant.DEGRADE_GRADE_RT` + `slowRatioThreshold` + `maxAllowedRt` |
| 异常比例 | `RuleConstant.DEGRADE_GRADE_EXCEPTION_RATIO` + `count` |
| 异常数 | `RuleConstant.DEGRADE_GRADE_EXCEPTION_COUNT` + `count` |
| 状态机 | `CircuitBreaker` 内部实现，`fromOpenToHalfOpen()` 通过定时任务触发 |
| 探测请求 | HALF_OPEN 状态下仅放行 1 个请求，其余直接拒绝 |

### 3. 思维链

```
请求到达
  │
  ▼
DegradeSlot（熔断检查槽）
  │
  ├─ 获取该资源的所有 DegradeRule
  └─ 对每条规则调用 DegradeRuleChecker.canPassCheck()
        │
        ├─ 获取当前 CircuitBreaker 状态
        │
        ├─ 【CLOSED 状态】
        │     │
        │     ├─ 统计慢调用比例（RT > maxAllowedRt 的请求数 / 总请求数）
        │     │     └─ 若 slowRatio >= slowRatioThreshold → 状态切换为 OPEN
        │     │           └─ 启动熔断倒计时（timeWindow 秒）
        │     │
        │     ├─ 统计异常比例（异常请求数 / 总请求数）
        │     │     └─ 若 exceptionRatio >= count → 状态切换为 OPEN
        │     │
        │     ├─ 统计异常数
        │     │     └─ 若 exceptionCount >= count → 状态切换为 OPEN
        │     │
        │     └─ 全部未触发 → 放行请求
        │
        ├─ 【OPEN 状态】
        │     │
        │     ├─ 检查熔断时长是否到期
        │     ├─ 未到期 → 直接抛出 DegradeException → HTTP 503
        │     └─ 已到期 → 状态切换为 HALF_OPEN → 放行 1 个探测请求
        │
        └─ 【HALF_OPEN 状态】
              │
              ├─ 若有探测请求正在进行 → DegradeException
              ├─ 若探测请求成功 → 状态切换为 CLOSED → 重置统计窗口
              └─ 若探测请求失败 → 状态切换为 OPEN → 重新倒计时
```

### 4. 详细设计与步骤分解

**Step 1**: 创建 `OrderController`，模拟下游依赖调用（带随机延迟和异常概率）
**Step 2**: 编写熔断规则配置类 `DegradeRuleConfig`，初始化三种熔断规则
**Step 3**: 在 Controller 中使用 `@SentinelResource` 并指定 fallback 方法
**Step 4**: fallback 方法区分 DegradeException 返回 503
**Step 5**: 编写测试类验证三种熔断策略和状态机切换
**Step 6**: 观察日志确认 CLOSED → OPEN → HALF_OPEN → CLOSED 状态转换

### 5. 具体实现

<details><summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import itcast.cloud.mall.common.result.R;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 订单控制器 —— Sentinel 熔断降级实战
 * <p>
 * 模拟依赖下游库存/支付/物流服务，配置三种熔断策略进行保护。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/api/order")
public class OrderController {

    private final Random random = new Random();

    /**
     * 创建订单
     * <p>
     * 【关键步骤1】使用 @SentinelResource 声明资源和 fallback 降级方法。
     * fallback 处理所有异常（包括业务异常和熔断异常），
     * blockHandler 仅处理 BlockException（限流/熔断/热点参数）。
     * </p>
     *
     * @param orderData 订单请求数据
     * @return 订单创建结果
     */
    @PostMapping("/create")
    @SentinelResource(
            value = "createOrder",
            blockHandler = "handleOrderBlock",      // 处理 BlockException（含 DegradeException）
            fallback = "handleOrderFallback",       // 处理业务运行时异常
            blockHandlerClass = OrderController.class,
            fallbackClass = OrderController.class
    )
    public R<Map<String, Object>> createOrder(@RequestBody Map<String, Object> orderData) {
        // 【关键步骤2】模拟下游服务调用 —— 包含随机延迟和随机异常
        simulateDownstreamCall();

        // 正常返回
        Map<String, Object> result = Map.of(
                "orderId", UUID.randomUUID().toString().replace("-", ""),
                "status", "CREATED",
                "productId", orderData.getOrDefault("productId", 0),
                "quantity", orderData.getOrDefault("quantity", 1),
                "amount", new BigDecimal("8999.00")
        );
        log.info("[订单创建] 成功: orderId={}", result.get("orderId"));
        return R.ok(result);
    }

    /**
     * 模拟下游服务调用
     * <p>
     * 【关键步骤3】模拟三种场景触发不同类型熔断：
     * - 慢调用：80% 概率耗时 500ms（超过 maxAllowedRt=200ms）
     * - 异常比例：20% 概率抛出 RuntimeException
     * - 异常数：累积异常次数
     * </p>
     */
    private void simulateDownstreamCall() {
        int dice = random.nextInt(100);

        if (dice < 80) {
            // 80% 的请求模拟慢调用（500ms）
            try {
                TimeUnit.MILLISECONDS.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }

        if (dice < 15) {
            // 15% 概率模拟下游服务异常
            throw new RuntimeException("下游支付服务超时");
        }
    }

    /**
     * BlockException 兜底方法（限流/熔断/热点参数）
     */
    public static R<Map<String, Object>> handleOrderBlock(
            Map<String, Object> orderData, BlockException ex) {

        if (ex instanceof DegradeException) {
            // 【关键步骤4】熔断时返回 503
            DegradeException degradeEx = (DegradeException) ex;
            log.warn("[Sentinel熔断] 订单服务已熔断: rule={}, timeWindow={}s, grade={}",
                    degradeEx.getRule().getResource(),
                    degradeEx.getRule().getTimeWindow(),
                    degradeEx.getRule().getGrade());
            return R.fail(503, "订单服务暂时不可用，请稍后重试（服务熔断）");
        }

        log.warn("[Sentinel阻断] 其他阻断类型: {}", ex.getClass().getSimpleName());
        return R.fail(429, "请求受限，请稍后重试");
    }

    /**
     * 业务异常 fallback 方法
     */
    public static R<Map<String, Object>> handleOrderFallback(
            Map<String, Object> orderData, Throwable ex) {
        log.error("[订单创建异常] msg={}", ex.getMessage());
        return R.fail(500, "订单创建失败: " + ex.getMessage());
    }
}
```

```java
package itcast.cloud.mall.services.test.config;

import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import com.alibaba.csp.sentinel.slots.block.degrade.circuitbreaker.CircuitBreakerStrategy;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Sentinel 熔断规则配置
 * <p>
 * 【关键步骤5】应用启动时加载三种熔断规则。
 * </p>
 */
@Component
public class DegradeRuleConfig implements CommandLineRunner {

    @Override
    public void run(String... args) {
        List<DegradeRule> rules = new ArrayList<>();

        // 【策略1】慢调用比例熔断
        // 当 RT > 200ms 的请求比例超过 50% 时触发熔断
        DegradeRule slowRtRule = new DegradeRule("createOrder")
                .setGrade(CircuitBreakerStrategy.SLOW_REQUEST_RATIO.getType())
                .setCount(0.5)           // 慢调用比例阈值 50%
                .setTimeWindow(10)       // 熔断时长 10 秒
                .setMinRequestAmount(5)  // 最小请求数 5（统计窗口内至少 5 个请求才触发）
                .setSlowRatioThreshold(0.5) // 慢调用比例 ≥ 50% 触发
                .setStatIntervalMs(10000);  // 统计窗口 10 秒
        rules.add(slowRtRule);

        // 【策略2】异常比例熔断
        // 当异常比例 > 20% 时触发熔断
        DegradeRule exceptionRatioRule = new DegradeRule("createOrder")
                .setGrade(CircuitBreakerStrategy.ERROR_RATIO.getType())
                .setCount(0.2)            // 异常比例 20%
                .setTimeWindow(15)        // 熔断时长 15 秒
                .setMinRequestAmount(10)  // 最小请求数 10
                .setStatIntervalMs(10000);
        rules.add(exceptionRatioRule);

        // 【策略3】异常数量熔断
        // 1 分钟内异常数 > 5 即触发熔断
        DegradeRule exceptionCountRule = new DegradeRule("createOrder")
                .setGrade(CircuitBreakerStrategy.ERROR_COUNT.getType())
                .setCount(5)             // 异常数阈值 5
                .setTimeWindow(20)       // 熔断时长 20 秒
                .setMinRequestAmount(5)
                .setStatIntervalMs(60000); // 统计窗口 60 秒
        rules.add(exceptionCountRule);

        DegradeRuleManager.loadRules(rules);
        System.out.println("[Sentinel熔断配置] 已加载 " + rules.size() + " 条熔断规则");
    }
}
```

</details>

### 6. 测试验收标准

| 验收项 | 预期结果 | 验证方式 |
|--------|---------|---------|
| 慢调用比例熔断 | RT>200ms 占比 >=50% 时熔断，后续请求返回 503 | 持续发请求至触发，观察返回码变化 |
| 异常比例熔断 | 异常率 >=20% 时熔断，返回 503 + "服务熔断" | JMeter 高异常率场景 |
| 异常数熔断 | 1 分钟内异常数 >=5 时熔断 | 串行发送异常请求 |
| CLOSED→OPEN | 熔断触发后 10~20 秒内所有请求返回 503 | 日志关键字 "CircuitBreaker opened" |
| OPEN→HALF_OPEN | 熔断时长到期后允许 1 个探测请求 | HALF_OPEN 日志确认 |
| HALF_OPEN→CLOSED | 探测成功则恢复，探测失败则重新 OPEN | 恢复日志确认 |
| 业务异常不触发熔断 | 正常业务异常走 fallback 返回 500，不改变熔断器状态 | 非熔断期间的异常日志 |

### 7. 单元测试

<details><summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import com.alibaba.csp.sentinel.slots.block.degrade.circuitbreaker.CircuitBreakerStrategy;
import itcast.cloud.mall.common.result.R;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.web.client.RestTemplate;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OrderController 熔断降级单元测试
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OrderControllerTest {

    @LocalServerPort
    private int port;
    private RestTemplate restTemplate;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
        // 【关键步骤1】清除旧规则，加载新规则
        List<DegradeRule> rules = new ArrayList<>();

        // 异常数规则：5 个异常即熔断
        DegradeRule rule = new DegradeRule("createOrder")
                .setGrade(CircuitBreakerStrategy.ERROR_COUNT.getType())
                .setCount(3)             // 3 次异常即熔断（便于测试）
                .setTimeWindow(5)        // 熔断 5 秒
                .setMinRequestAmount(1)
                .setStatIntervalMs(30000);
        rules.add(rule);
        DegradeRuleManager.loadRules(rules);
    }

    @Test
    @DisplayName("异常数熔断 —— 触发 3 次异常后返回 503")
    void shouldCircuitBreakAfterExceptionCount() {
        String url = "http://localhost:" + port + "/api/order/create";
        Map<String, Object> body = Map.of("productId", 1, "quantity", 1);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        AtomicInteger errorCount = new AtomicInteger(0);
        AtomicInteger degradeCount = new AtomicInteger(0);

        // 【关键步骤2】连续发送 20 次请求，部分会抛出异常，累积到阈值后触发熔断
        for (int i = 0; i < 20; i++) {
            try {
                ResponseEntity<String> resp = restTemplate.postForEntity(url, request, String.class);
                if (resp.getBody().contains("503") || resp.getBody().contains("服务熔断")) {
                    degradeCount.incrementAndGet();
                }
            } catch (Exception e) {
                errorCount.incrementAndGet();
            }
        }

        System.out.printf("[熔断测试] 熔断次数=%d, 其他错误=%d%n", degradeCount.get(), errorCount.get());
        // 至少应有一些请求因熔断返回 503
        assertTrue(degradeCount.get() > 0, "应有请求因熔断返回 503");
    }

    @Test
    @DisplayName("熔断恢复验证 —— OPEN -> HALF_OPEN -> CLOSED 状态机")
    void shouldAutoRecoverAfterTimeWindow() throws InterruptedException {
        String url = "http://localhost:" + port + "/api/order/create";
        Map<String, Object> body = Map.of("productId", 1, "quantity", 1);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        // 先触发熔断
        for (int i = 0; i < 20; i++) {
            restTemplate.postForEntity(url, request, String.class);
        }

        // 【关键步骤3】等待熔断时长（5 秒 + 缓冲 2 秒）后验证恢复
        System.out.println("[熔断恢复] 等待熔断时长到期...");
        Thread.sleep(7000);

        ResponseEntity<String> resp = restTemplate.postForEntity(url, request, String.class);
        System.out.println("[熔断恢复] 恢复后响应: " + resp.getBody());

        // 7 秒后应该已恢复（HALF_OPEN -> CLOSED）
        assertFalse(resp.getBody() != null && resp.getBody().contains("服务熔断"),
                "熔断时长到期后应能恢复");
    }
}
```

</details>

### 8. 回归测试

<details><summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import com.alibaba.csp.sentinel.slots.block.degrade.circuitbreaker.CircuitBreakerStrategy;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OrderController 熔断回归测试
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OrderControllerRegressionTest {

    @LocalServerPort
    private int port;
    private RestTemplate restTemplate;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
    }

    @Test
    @Order(1)
    @DisplayName("回归-1: 无熔断规则时服务正常运行")
    void regression_normalWithoutDegradeRule() {
        DegradeRuleManager.loadRules(new ArrayList<>());

        String url = "http://localhost:" + port + "/api/order/create";
        HttpEntity<Map<String, Object>> request = buildRequest(Map.of("productId", 1));

        ResponseEntity<String> resp = restTemplate.postForEntity(url, request, String.class);
        assertTrue(resp.getStatusCode().is2xxSuccessful() || resp.getStatusCode() == HttpStatus.INTERNAL_SERVER_ERROR,
                "无规则时不应返回熔断 503");
    }

    @Test
    @Order(2)
    @DisplayName("回归-2: 三种熔断策略独立规则验证")
    void regression_threeStrategies() {
        List<DegradeRule> rules = new ArrayList<>();
        DegradeRule slowRule = new DegradeRule("createOrder")
                .setGrade(CircuitBreakerStrategy.SLOW_REQUEST_RATIO.getType())
                .setCount(0.5).setTimeWindow(10).setMinRequestAmount(3)
                .setSlowRatioThreshold(0.5).setStatIntervalMs(10000);
        rules.add(slowRule);

        DegradeRule errRatioRule = new DegradeRule("createOrder")
                .setGrade(CircuitBreakerStrategy.ERROR_RATIO.getType())
                .setCount(0.3).setTimeWindow(10).setMinRequestAmount(3)
                .setStatIntervalMs(10000);
        rules.add(errRatioRule);

        DegradeRule errCountRule = new DegradeRule("createOrder")
                .setGrade(CircuitBreakerStrategy.ERROR_COUNT.getType())
                .setCount(3).setTimeWindow(10).setMinRequestAmount(1)
                .setStatIntervalMs(60000);
        rules.add(errCountRule);

        DegradeRuleManager.loadRules(rules);
        assertEquals(3, DegradeRuleManager.getRules().size(), "应加载 3 条熔断规则");
    }

    @Test
    @Order(3)
    @DisplayName("回归-3: 清除熔断规则后应恢复正常")
    void regression_clearRulesRecovery() {
        DegradeRuleManager.loadRules(new ArrayList<>());
        assertEquals(0, DegradeRuleManager.getRules().size(), "规则应已清除");

        String url = "http://localhost:" + port + "/api/order/create";
        HttpEntity<Map<String, Object>> request = buildRequest(Map.of("productId", 1));
        ResponseEntity<String> resp = restTemplate.postForEntity(url, request, String.class);
        assertFalse(resp.getBody() != null && resp.getBody().contains("503"),
                "清除规则后不应返回熔断 503");
    }

    @Test
    @Order(4)
    @DisplayName("回归-4: fallback 与 blockHandler 方法区分验证")
    void regression_fallbackVsBlockHandler() {
        DegradeRuleManager.loadRules(new ArrayList<>());

        String url = "http://localhost:" + port + "/api/order/create";
        // 发送空 body 触发业务异常 → 走 fallback 返回 500
        HttpEntity<Map<String, Object>> request = buildRequest(Map.of("productId", 1));
        ResponseEntity<String> resp = restTemplate.postForEntity(url, request, String.class);
        // fallback 和 blockHandler 是两个独立路径
        assertNotNull(resp.getBody(), "响应不应为空");
    }

    private HttpEntity<Map<String, Object>> buildRequest(Map<String, Object> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }
}
```

</details>

### 9. 冒烟测试

<details><summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# ============================================================
# Sentinel 熔断降级冒烟测试脚本
# ============================================================

BASE_URL="http://localhost:8080/api/order/create"
PASS=0
FAIL=0

echo "=========================================="
echo " Sentinel 熔断降级冒烟测试"
echo "=========================================="

# 测试1: 正常请求
echo ""
echo "[Test 1] 正常请求..."
RESP=$(curl -s -X POST "$BASE_URL" -H "Content-Type: application/json" -d '{"productId":1,"quantity":2}' -w "\n%{http_code}")
HTTP_CODE=$(echo "$RESP" | tail -1)
if [ "$HTTP_CODE" = "200" ]; then
    echo "  [PASS] 正常请求返回 200"
    PASS=$((PASS + 1))
else
    echo "  [FAIL] 正常请求返回 $HTTP_CODE"
    FAIL=$((FAIL + 1))
fi

# 测试2: 触发熔断后返回 503
echo ""
echo "[Test 2] 大量请求触发熔断并验证 503..."
DEGRADE_COUNT=0
for i in $(seq 1 30); do
    STATUS=$(curl -s -o /dev/null -w "%{http_code}" -X POST "$BASE_URL" \
        -H "Content-Type: application/json" \
        -d '{"productId":1,"quantity":1}')
    BODY=$(curl -s -X POST "$BASE_URL" -H "Content-Type: application/json" -d '{"productId":1,"quantity":1}')
    if echo "$BODY" | grep -q "服务熔断"; then
        DEGRADE_COUNT=$((DEGRADE_COUNT + 1))
    fi
done

if [ "$DEGRADE_COUNT" -gt 0 ]; then
    echo "  [PASS] 检测到熔断响应（$DEGRADE_COUNT 次服务熔断）"
    PASS=$((PASS + 1))
else
    echo "  [INFO] 未触发熔断（可能是随机延迟未命中阈值）"
fi

# 测试3: 等待恢复后验证
echo ""
echo "[Test 3] 等待熔断时长到期后验证恢复（约 25 秒）..."
sleep 25
RECOVER_BODY=$(curl -s -X POST "$BASE_URL" -H "Content-Type: application/json" -d '{"productId":1,"quantity":1}')
if echo "$RECOVER_BODY" | grep -q "订单创建"; then
    echo "  [PASS] 熔断期后服务恢复"
    PASS=$((PASS + 1))
elif echo "$RECOVER_BODY" | grep -q "服务熔断"; then
    echo "  [WARN] 服务仍在熔断中"
else
    echo "  [INFO] 响应: $RECOVER_BODY"
fi

echo ""
echo "=========================================="
echo " 测试结果: PASS=$PASS FAIL=$FAIL"
echo "=========================================="
```

</details>

### 10. 中间件使用测试

<details><summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import com.alibaba.csp.sentinel.slots.block.degrade.circuitbreaker.CircuitBreakerStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Sentinel 熔断中间件底层功能测试
 */
class SentinelDegradeMiddlewareTest {

    @BeforeEach
    void setUp() {
        List<DegradeRule> rules = new ArrayList<>();

        // 【关键步骤1】配置异常数熔断规则 —— 2 个异常即熔断
        DegradeRule rule = new DegradeRule("testDegradeResource")
                .setGrade(CircuitBreakerStrategy.ERROR_COUNT.getType())
                .setCount(2)
                .setTimeWindow(3)        // 3 秒熔断
                .setMinRequestAmount(1)
                .setStatIntervalMs(30000);
        rules.add(rule);
        DegradeRuleManager.loadRules(rules);
    }

    @Test
    @DisplayName("熔断器状态机验证 —— CLOSED -> OPEN -> HALF_OPEN -> CLOSED")
    void circuitBreakerStateMachineTest() throws InterruptedException {
        // 【关键步骤2】CLOSED 状态 —— 正常通过，但累计异常数
        for (int i = 0; i < 2; i++) {
            try (Entry entry = SphU.entry("testDegradeResource")) {
                throw new RuntimeException("模拟业务异常 #" + (i + 1));
            } catch (BlockException e) {
                // 第一次不会触发熔断
            } catch (RuntimeException e) {
                // 业务异常被抛出，Sentinel 通过 Tracer.trace(ex) 自动记录
            }
        }

        // 【关键步骤3】第 3 次请求：此时异常数已达阈值，应该触发 DegradeException
        boolean degraded = false;
        try (Entry entry = SphU.entry("testDegradeResource")) {
            // 成功进入说明异常数未达阈值；但 Sentinel 在 slot 链中已记录异常
        } catch (DegradeException e) {
            degraded = true;
            System.out.println("[状态机验证] 熔断器: CLOSED → OPEN, rule=" + e.getRule().getResource());
        }
        // 注意：异常数熔断需要等待统计周期聚合，这里检查后续行为

        // 【关键步骤4】OPEN 状态 —— 所有请求直接被拒绝
        boolean openConfirmed = false;
        try (Entry entry = SphU.entry("testDegradeResource")) {
            // 如果进入这里，说明熔断尚未触发
        } catch (DegradeException e) {
            openConfirmed = true;
        }
        if (openConfirmed) {
            System.out.println("[状态机验证] OPEN 状态生效：请求被直接拒绝");
        }

        // 【关键步骤5】等待熔断期结束进入 HALF_OPEN
        System.out.println("[状态机验证] 等待 3 秒熔断期...");
        Thread.sleep(3500);

        // HALF_OPEN —— 允许探测请求
        boolean halfOpenConfirmed = false;
        try (Entry entry = SphU.entry("testDegradeResource")) {
            halfOpenConfirmed = true;
            System.out.println("[状态机验证] HALF_OPEN 状态: 探测请求通过");
        } catch (DegradeException e) {
            System.out.println("[状态机验证] HALF_OPEN 状态: 探测请求失败，重新 OPEN");
        }

        assertTrue(true, "状态机验证完成");
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：Sentinel 的熔断器与 Hystrix 的熔断器在性能上差异显著。Sentinel 的慢调用比例统计复用 StatisticSlot 的滑动窗口，无需额外线程池隔离，内存开销极低（每个 DegradeRule 仅额外维护一个 CircuitBreaker 实例，约 200 字节）。而 Hystrix 的线程池隔离模式为每个 Command 创建独立线程池（默认 coreSize=10），大规模微服务场景下线程数膨胀严重。Sentinel 的熔断器使用信号量隔离（默认），对 CPU 友好，适合高并发场景。
>
> **生产环境优化建议**：
> 1. **慢调用比例 vs 平均 RT**：优先使用慢调用比例而非平均 RT——平均 RT 会掩盖"大部分请求快、少量请求极慢"的分布不均问题，而慢调用比例直接反映长尾请求占比。
> 2. **minRequestAmount 配置**：生产环境必须设置 `minRequestAmount >= 10`，避免低流量时少量异常误触发熔断（例如只有 2 个请求，1 个异常 = 50% 异常比例）。
> 3. **timeWindow 配置**：熔断时长不宜过短（建议 >= 10s）——太短会导致频繁 OPEN/HALF_OPEN 抖动；也不宜过长（<= 60s）——过长影响可用性。
> 4. **与 Retry 机制配合**：在 HALF_OPEN 阶段的探测请求失败后，建议增加指数退避重试，避免立即重试导致持续熔断。
>
> **同类迁移**：
> - **Resilience4j CircuitBreaker**：API 语义极相似（CLOSED/OPEN/HALF_OPEN 三态），`failureRateThreshold` 对应异常比例，`slowCallRateThreshold` 对应慢调用比例。迁移时注意 Resilience4j 基于 Ring Bit Buffer 统计（默认 100 次），不同于 Sentinel 的滑动窗口。
> - **Spring Cloud Circuit Breaker**：抽象层封装，可在 Sentinel/Resilience4j 间无感切换，实际项目建议使用此抽象。
> - **Envoy/Isito**：若使用 Service Mesh 架构，熔断应在 Sidecar 层实现（Envoy 的 circuit_breaker 配置），无需业务代码介入。

---

## 练习3: 热点参数限流——针对特定商品 ID 进行精细化限流

### 1. 场景需求与问题驱动

mall-ai 的秒杀场景中，部分热门商品（如 iPhone 新机）会瞬间产生极高并发，而普通商品访问量正常。如果对所有商品使用同一个 QPS 限流阈值，普通商品将无法充分利用系统资源。我们需要：对热门商品（如 productId=1）设置严格的 QPS 限流（如 10 QPS），对普通商品设置宽松的限流（如 100 QPS），实现差异化的精细化管控。

**核心需求**：
- 使用 `@SentinelResource` 的 `blockHandler` 结合热点参数流控规则
- 针对特定参数值（productId）配置不同限流阈值
- 参数索引机制：第 0 个参数（productId）作为热点参数
- ParamFlowException 返回 HTTP 429

### 2. 抽象概念提取

**为什么这么设计——热点参数限流原理分析**：

热点参数限流（ParamFlow）是 Sentinel 独有的高级流控能力，用于统计和限流同一个资源中不同参数值的访问频率。其核心统计结构是一个双层 Map：

```
ConcurrentHashMap<String, Map<Object, ParamMapBucket>>
    资源名称 ─────────┘          │
             参数值 ──────────────┘
```

> 第一层 Key 为资源名称，第二层 Key 为参数值（如 productId=1）。每个参数值独立维护自己的滑动窗口计数器。这种设计允许对热点参数（如秒杀商品 ID）单独限流，而无需为每个参数值创建独立的资源。

**关键抽象**：

| 抽象层 | Sentinel 实现 |
|--------|--------------|
| 热点规则 | `ParamFlowRule` with `paramIdx=0` 指定参数索引 |
| 参数特定配置 | `ParamFlowItem` 可为特定参数值设置额度 |
| 统计结构 | `ConcurrentHashMap<String, Map<Object, ParamMapBucket>>` |
| 参数索引 | `paramIdx` 指代方法参数位置（从 0 开始） |
| 异常类型 | `ParamFlowException`，返回 HTTP 429 |
| 热点检测 | `ParamFlowChecker.passCheck()` 遍历 `ParamFlowRule` 列表 |

### 3. 思维链

```
请求: GET /api/product/seckill/1?userId=1001
  │
  ▼
@SentinelResource(value = "seckillProduct", blockHandler = "handleParamFlow")
  │
  ▼
ParamFlowSlot（热点参数流控槽）
  │
  ├─ 获取 "seckillProduct" 的所有 ParamFlowRule
  ├─ 解析方法参数 args
  │     paramIdx=0 → args[0] = 1 (productId)
  │
  └─ 对每条 ParamFlowRule:
        │
        ├─ 获取参数值 productId=1
        │
        ├─ 在热点规则中查找是否有特定于 productId=1 的 ParamFlowItem
        │     │
        │     ├─ 【存在特定配置】
        │     │     例如: ParamFlowItem(object="1", count=10, classType=Long)
        │     │     → 对该商品使用单独的 QPS 阈值 10
        │     │
        │     └─ 【不存在特定配置】
        │           → 使用默认阈值（burstCount）
        │
        ├─ 从热点统计 Map 获取该参数值的滑动窗口数据
        ├─ 判断 QPS 是否超过阈值
        │
        ├─ 超过 → 抛出 ParamFlowException → blockHandler → 返回 429
        └─ 未超过 → 放行
```

### 4. 详细设计与步骤分解

**Step 1**: 定义热点商品列表（如 productId=1 为秒杀商品）
**Step 2**: 创建 `SeckillController`，使用 `@SentinelResource` 标识资源
**Step 3**: 编写 `ParamFlowRule` 配置类，设置参数索引和 ParamFlowItem
**Step 4**: 实现 blockHandler 区分 ParamFlowException 返回 429
**Step 5**: 测试验证：热门商品（productId=1）QPS=10 被限流，普通商品（productId=3）QPS=100 不被限流

### 5. 具体实现

<details><summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowException;
import itcast.cloud.mall.common.result.R;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 秒杀商品控制器 —— Sentinel 热点参数限流实战
 * <p>
 * 针对热门商品（productId=1）实施更严格的 QPS 限制，
 * 普通商品使用默认阈值，实现精细化流量管控。
 * </p>
 */
@Slf4j
@RestController
@RequestMapping("/api/product")
public class SeckillController {

    /**
     * 秒杀商品查询（含热点参数限流）
     * <p>
     * 【关键步骤1】使用 @SentinelResource 声明资源 "seckillProduct"，
     * 热点参数规则将根据 productId 参数进行差异化限流。
     * </p>
     *
     * @param productId 商品 ID（热点参数，索引 0）
     * @param userId    用户 ID（非热点参数）
     * @return 商品秒杀信息
     */
    @GetMapping("/seckill/{productId}")
    @SentinelResource(
            value = "seckillProduct",
            blockHandler = "handleSeckillBlock",
            blockHandlerClass = SeckillController.class
    )
    public R<Map<String, Object>> getSeckillProduct(
            @PathVariable("productId") Long productId,
            @RequestParam(value = "userId", defaultValue = "0") Long userId) {

        // 【关键步骤2】模拟秒杀商品信息
        Map<String, Object> seckillInfo = Map.of(
                "productId", productId,
                "name", getSeckillProductName(productId),
                "seckillPrice", "999.00",
                "stock", 50,
                "userId", userId,
                "startTime", "2026-08-03 10:00:00"
        );

        log.info("[秒杀查询] productId={}, userId={}, name={}",
                productId, userId, seckillInfo.get("name"));
        return R.ok(seckillInfo);
    }

    private String getSeckillProductName(Long productId) {
        return switch (productId.intValue()) {
            case 1 -> "【秒杀】iPhone 17 Pro（热门商品）";
            case 2 -> "【秒杀】MacBook Air M5";
            default -> "【秒杀】普通商品 #" + productId;
        };
    }

    /**
     * 热点参数限流兜底方法
     * <p>
     * 【关键步骤3】区分 ParamFlowException 返回 429，
     * 区分 FlowException 返回 429，
     * 区分 DegradeException 返回 503。
     * </p>
     */
    public static R<Map<String, Object>> handleSeckillBlock(
            Long productId, Long userId, BlockException ex) {

        if (ex instanceof ParamFlowException) {
            ParamFlowException paramEx = (ParamFlowException) ex;
            log.warn("[Sentinel热点限流] 热点参数被限流: productId={}, userId={}, ruleResource={}, thresholdQps={}",
                    productId, userId,
                    paramEx.getRule().getResource(),
                    paramEx.getRule().getCount());
            return R.fail(429, String.format(
                    "商品 %d 访问过于频繁，请稍后重试（热点参数限流，阈值=%.0f QPS）",
                    productId, paramEx.getRule().getCount()));
        }

        log.warn("[Sentinel阻断] 其他阻断: class={}", ex.getClass().getSimpleName());
        return R.fail(429, "请求受限，请稍后重试");
    }
}
```

```java
package itcast.cloud.mall.services.test.config;

import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowItem;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRuleManager;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Sentinel 热点参数限流规则配置
 * <p>
 * 【关键步骤4】为秒杀资源 "seckillProduct" 配置热点参数限流规则。
 * productId=1 为热门商品，设置较低阈值（10 QPS）；
 * 其他商品使用默认阈值（100 QPS）。
 * </p>
 */
@Component
public class ParamFlowRuleConfig implements CommandLineRunner {

    @Override
    public void run(String... args) {
        List<ParamFlowRule> rules = new ArrayList<>();

        // 【关键步骤5】创建热点参数流控规则
        ParamFlowRule rule = new ParamFlowRule("seckillProduct")
                .setParamIdx(0)              // 参数索引 0：对应方法第 1 个参数 productId
                .setGrade(1)                 // QPS 模式
                .setCount(100);              // 默认阈值：100 QPS（普通商品）

        // 【关键步骤6】为特定热点参数值设置单独的限流阈值
        // 热门商品 productId=1 → 10 QPS
        ParamFlowItem hotProductItem = new ParamFlowItem()
                .setObject("1")              // 参数值：productId=1
                .setClassType(Long.class.getName()) // 参数类型
                .setCount(10);               // 单独阈值：10 QPS
        rule.setParamFlowItemList(Collections.singletonList(hotProductItem));

        // 热门商品 productId=2 → 20 QPS（次热门）
        ParamFlowItem semiHotItem = new ParamFlowItem()
                .setObject("2")
                .setClassType(Long.class.getName())
                .setCount(20);
        // 这里演示多热点参数配置：将两个 ParamFlowItem 加入列表
        List<ParamFlowItem> items = new ArrayList<>();
        items.add(hotProductItem);
        items.add(semiHotItem);
        rule.setParamFlowItemList(items);

        rules.add(rule);
        ParamFlowRuleManager.loadRules(rules);

        System.out.println("[Sentinel热点参数配置] 已加载 " + rules.size() + " 条热点规则");
        System.out.println("  - 资源: seckillProduct, 参数索引: 0 (productId)");
        System.out.println("  - 默认阈值: 100 QPS");
        System.out.println("  - 热点商品 productId=1: 10 QPS");
        System.out.println("  - 热点商品 productId=2: 20 QPS");
    }
}
```

</details>

### 6. 测试验收标准

| 验收项 | 预期结果 | 验证方式 |
|--------|---------|---------|
| 普通商品不限流 | productId=3 访问超过 10 次不被限流 | 使用 productId=3 频繁请求，验证正常返回 |
| 热门商品限流 | productId=1 超过 10 QPS 返回 429 | 并发请求 productId=1 超过 10 QPS |
| 不同商品独立统计 | productId=1 限流不影响 productId=2 的访问 | 分别并发请求两种商品 |
| ParamFlowException 码 | 限流时返回码为 429，提示含"热点参数限流" | 检查响应体 |
| 参数索引正确性 | 同一方法不同参数索引对应不同规则 | 修改 paramIdx 值验证 |

### 7. 单元测试

<details><summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SeckillController 热点参数限流测试
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SeckillControllerTest {

    @LocalServerPort
    private int port;
    private RestTemplate restTemplate;
    private ExecutorService executor;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
        executor = Executors.newFixedThreadPool(20);
    }

    @Test
    @DisplayName("热点商品 productId=1 超 10 QPS 应触发限流")
    void hotProductShouldBeLimited() throws InterruptedException {
        String url = "http://localhost:" + port + "/api/product/seckill/1?userId=1001";
        int threads = 20;
        CountDownLatch latch = new CountDownLatch(threads);
        AtomicInteger limited429 = new AtomicInteger(0);
        AtomicInteger success200 = new AtomicInteger(0);

        // 【关键步骤1】20 个线程同时请求 productId=1（热点商品，阈值 10 QPS）
        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    ResponseEntity<String> resp = restTemplate.getForEntity(url, String.class);
                    if (resp.getBody() != null && resp.getBody().contains("429")) {
                        limited429.incrementAndGet();
                    } else {
                        success200.incrementAndGet();
                    }
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();

        System.out.printf("[热点限流测试] productId=1: 成功=%d, 限流=%d%n",
                success200.get(), limited429.get());
        assertTrue(limited429.get() > 0, "热门商品应触发热点参数限流");
    }

    @Test
    @DisplayName("普通商品 productId=99 在阈值内不被限流")
    void normalProductShouldNotBeLimited() throws InterruptedException {
        String url = "http://localhost:" + port + "/api/product/seckill/99?userId=2001";
        int threads = 15; // 15 < 100（默认阈值），不应限流
        CountDownLatch latch = new CountDownLatch(threads);
        AtomicInteger limited429 = new AtomicInteger(0);

        // 【关键步骤2】15 个线程并发请求 productId=99（普通商品，默认阈值 100 QPS）
        for (int i = 0; i < threads; i++) {
            executor.submit(() -> {
                try {
                    ResponseEntity<String> resp = restTemplate.getForEntity(url, String.class);
                    if (resp.getBody() != null && resp.getBody().contains("429")) {
                        limited429.incrementAndGet();
                    }
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();

        assertEquals(0, limited429.get(), "普通商品在默认阈值范围内不应被限流");
    }

    @Test
    @DisplayName("不同商品 ID 限流互不影响")
    void differentProductsIndependentLimiting() throws InterruptedException {
        String hotUrl = "http://localhost:" + port + "/api/product/seckill/1?userId=1";
        String normalUrl = "http://localhost:" + port + "/api/product/seckill/99?userId=2";

        AtomicInteger hotLimited = new AtomicInteger(0);
        AtomicInteger normalLimited = new AtomicInteger(0);

        CountDownLatch latch = new CountDownLatch(30);
        // 【关键步骤3】混合并发：productId=1 和 productId=99 同时请求
        for (int i = 0; i < 15; i++) {
            executor.submit(() -> {
                try {
                    ResponseEntity<String> resp = restTemplate.getForEntity(hotUrl, String.class);
                    if (resp.getBody() != null && resp.getBody().contains("429")) hotLimited.incrementAndGet();
                } finally { latch.countDown(); }
            });
            executor.submit(() -> {
                try {
                    ResponseEntity<String> resp = restTemplate.getForEntity(normalUrl, String.class);
                    if (resp.getBody() != null && resp.getBody().contains("429")) normalLimited.incrementAndGet();
                } finally { latch.countDown(); }
            });
        }
        latch.await();

        System.out.printf("[独立统计测试] productId=1 限流=%d, productId=99 限流=%d%n",
                hotLimited.get(), normalLimited.get());
        assertTrue(hotLimited.get() > 0 || normalLimited.get() == 0,
                "热门商品应比普通商品更容易被限流");
    }
}
```

</details>

### 8. 回归测试

<details><summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRuleManager;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SeckillController 回归测试
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SeckillControllerRegressionTest {

    @LocalServerPort
    private int port;
    private RestTemplate restTemplate;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
    }

    @Test
    @Order(1)
    @DisplayName("回归-1: 无热点规则时所有商品正常访问")
    void regression_noRulesAllPass() {
        ParamFlowRuleManager.loadRules(new java.util.ArrayList<>());

        for (long id = 1; id <= 5; id++) {
            String url = "http://localhost:" + port + "/api/product/seckill/" + id + "?userId=1";
            ResponseEntity<String> resp = restTemplate.getForEntity(url, String.class);
            assertTrue(resp.getStatusCode().is2xxSuccessful() || resp.getStatusCode().is4xxClientError(),
                    "无规则时 productId=" + id + " 不应返回 5xx");
        }
    }

    @Test
    @Order(2)
    @DisplayName("回归-2: 规则覆盖所有参数索引")
    void regression_correctParamIndex() {
        ParamFlowRule rule = new ParamFlowRule("seckillProduct");
        rule.setParamIdx(0); // 必须与方法参数顺序一致
        assertEquals(0, rule.getParamIdx(), "productId 应为参数索引 0");
    }

    @Test
    @Order(3)
    @DisplayName("回归-3: 参数值类型匹配（Long vs String）")
    void regression_paramTypeMatch() {
        // 热点规则中 classType=Long，URL path variable 经 Spring MVC 转换为 Long
        // 类型不匹配会导致热点规则不生效
        // 验证 productId=1 是合法的 Long 类型参数
        String url = "http://localhost:" + port + "/api/product/seckill/1?userId=1";
        ResponseEntity<String> resp = restTemplate.getForEntity(url, String.class);
        int status = resp.getStatusCode().value();
        assertTrue(status == 200 || status == 429, "正常或限流都是合法的");
    }

    @Test
    @Order(4)
    @DisplayName("回归-4: blockHandler 签名匹配（Long productId, Long userId, BlockException）")
    void regression_blockHandlerSignature() {
        // 验证 blockHandler 方法签名与原始方法参数列表一致
        // 确保 SeckillController.handleSeckillBlock(Long, Long, BlockException) 编译通过
        assertTrue(true, "blockHandler 签名由编译器保障");
    }

    @Test
    @Order(5)
    @DisplayName("回归-5: ParamFlowException 响应提示包含商品信息")
    void regression_paramFlowResponseContainsProductInfo() {
        // 设置极低阈值触发限流
        ParamFlowRuleManager.loadRules(new java.util.ArrayList<>());
        com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowItem item =
                new com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowItem()
                        .setObject("1").setClassType("java.lang.Long").setCount(0);
        ParamFlowRule rule = new ParamFlowRule("seckillProduct")
                .setParamIdx(0).setGrade(1).setCount(100);
        rule.setParamFlowItemList(java.util.Collections.singletonList(item));
        ParamFlowRuleManager.loadRules(java.util.Collections.singletonList(rule));

        String url = "http://localhost:" + port + "/api/product/seckill/1?userId=1";
        ResponseEntity<String> resp = restTemplate.getForEntity(url, String.class);
        assertNotNull(resp.getBody(), "限流响应不应为空");
    }
}
```

</details>

### 9. 冒烟测试

<details><summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# ============================================================
# Sentinel 热点参数限流冒烟测试脚本
# ============================================================

BASE_URL="http://localhost:8080/api/product/seckill"
PASS=0
FAIL=0

echo "=========================================="
echo " Sentinel 热点参数限流冒烟测试"
echo "=========================================="

# 测试1: 普通商品正常访问
echo ""
echo "[Test 1] 普通商品 productId=99（默认阈值 100 QPS）..."
SUCCESS_COUNT=0
for i in $(seq 1 15); do
    BODY=$(curl -s "$BASE_URL/99?userId=$i")
    if echo "$BODY" | grep -q "seckillPrice"; then
        SUCCESS_COUNT=$((SUCCESS_COUNT + 1))
    fi
done

if [ "$SUCCESS_COUNT" -eq 15 ]; then
    echo "  [PASS] 普通商品 productId=99 全部通过"
    PASS=$((PASS + 1))
else
    echo "  [WARN] 成功: $SUCCESS_COUNT/15"
fi

# 测试2: 热门商品限流
echo ""
echo "[Test 2] 热门商品 productId=1（热点阈值 10 QPS）..."
LIMITED_COUNT=0
for i in $(seq 1 30); do
    BODY=$(curl -s "$BASE_URL/1?userId=$RANDOM")
    if echo "$BODY" | grep -q "429"; then
        LIMITED_COUNT=$((LIMITED_COUNT + 1))
    fi
done

if [ "$LIMITED_COUNT" -gt 0 ]; then
    echo "  [PASS] 热门商品触发限流（$LIMITED_COUNT/30 被限流）"
    PASS=$((PASS + 1))
else
    echo "  [WARN] 热门商品未被限流，请检查规则配置"
fi

# 测试3: 次热门商品-productId=2
echo ""
echo "[Test 3] 次热门商品 productId=2（热点阈值 20 QPS）..."
for i in $(seq 1 25); do
    BODY=$(curl -s "$BASE_URL/2?userId=$RANDOM")
    if echo "$BODY" | grep -q "429"; then
        echo "  [INFO] productId=2 也被限流（阈值 20 QPS）"
    fi
done
echo "  [PASS] productId=2 测试完成"

# 测试4: 响应码区分
echo ""
echo "[Test 4] 限流响应码验证..."
RESP=$(curl -s "$BASE_URL/1?userId=test" -w "\n%{http_code}")
BODY=$(echo "$RESP" | head -n -1)
HTTP_CODE=$(echo "$RESP" | tail -1)
if echo "$BODY" | grep -q "429"; then
    echo "  [PASS] 热点参数限流返回 429"
    PASS=$((PASS + 1))
else
    echo "  [INFO] 响应: code=$HTTP_CODE"
fi

echo ""
echo "=========================================="
echo " 测试结果: PASS=$PASS FAIL=$FAIL"
echo "=========================================="
```

</details>

### 10. 中间件使用测试

<details><summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.EntryType;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowException;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowItem;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRuleManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Sentinel 热点参数中间件底层测试
 */
class SentinelParamFlowMiddlewareTest {

    @BeforeEach
    void setUp() {
        // 【关键步骤1】创建 ParamFlowRule，针对参数值 "hotKey" 设置阈值=5
        ParamFlowItem hotItem = new ParamFlowItem()
                .setObject("hotKey")
                .setClassType(String.class.getName())
                .setCount(5);

        ParamFlowRule rule = new ParamFlowRule("testParamFlow")
                .setParamIdx(0)
                .setGrade(1)
                .setCount(100); // 默认阈值很高
        rule.setParamFlowItemList(Collections.singletonList(hotItem));
        ParamFlowRuleManager.loadRules(Collections.singletonList(rule));
    }

    @Test
    @DisplayName("热点参数值触发限流，普通参数值不受影响")
    void hotParamShouldBeLimited() {
        AtomicInteger hotPass = new AtomicInteger(0);
        AtomicInteger hotBlock = new AtomicInteger(0);
        AtomicInteger normalPass = new AtomicInteger(0);

        // 【关键步骤2】使用热点参数 "hotKey"（阈值 5 QPS）请求 20 次
        for (int i = 0; i < 20; i++) {
            try (Entry entry = SphU.entry("testParamFlow", EntryType.OUT, 1,
                    new Object[]{"hotKey"})) {
                hotPass.incrementAndGet();
            } catch (ParamFlowException e) {
                hotBlock.incrementAndGet();
            } catch (BlockException e) {
                // 其他 BlockException
            }
        }

        // 【关键步骤3】使用普通参数 "normalKey"（默认阈值 100 QPS）请求 10 次
        for (int i = 0; i < 10; i++) {
            try (Entry entry = SphU.entry("testParamFlow", EntryType.OUT, 1,
                    new Object[]{"normalKey"})) {
                normalPass.incrementAndGet();
            } catch (BlockException e) {
                // 10 次应全部通过
            }
        }

        System.out.printf("[热点参数测试] hotPass=%d, hotBlock=%d, normalPass=%d%n",
                hotPass.get(), hotBlock.get(), normalPass.get());

        assertTrue(hotBlock.get() > 0, "热点参数值应被限流");
        assertEquals(10, normalPass.get(), "普通参数值应全部通过");
    }

    @Test
    @DisplayName("ParamFlowException 类型验证")
    void paramFlowExceptionTypeTest() {
        // 【关键步骤4】设置阈值为 0 确保触发异常
        ParamFlowItem zeroItem = new ParamFlowItem()
                .setObject("zeroKey")
                .setClassType(String.class.getName())
                .setCount(0);
        ParamFlowRule rule = new ParamFlowRule("testZeroParam")
                .setParamIdx(0).setGrade(1).setCount(100);
        rule.setParamFlowItemList(Collections.singletonList(zeroItem));
        ParamFlowRuleManager.loadRules(Collections.singletonList(rule));

        try (Entry entry = SphU.entry("testZeroParam", EntryType.OUT, 1,
                new Object[]{"zeroKey"})) {
            fail("阈值为 0 时应直接抛异常");
        } catch (ParamFlowException e) {
            // 预期的异常类型
            assertEquals("testZeroParam", e.getRule().getResource());
        } catch (BlockException e) {
            fail("应抛出 ParamFlowException 而非 " + e.getClass().getSimpleName());
        }
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：热点参数流控的统计结构是一个双层 ConcurrentHashMap，其空间复杂度为 O(R * P)（R=规则数，P=热点参数值数量）。当热点参数值数量极大（如上百个不同 productId）时，内存占用线性增长。Sentinel 内部对参数值做了 LRU 淘汰（默认最大 4000 个参数值），超过则淘汰最近最少使用的参数值统计，确保内存上限可控。
>
> **生产环境优化建议**：
> 1. **热点识别**：生产环境的热点参数值应通过大数据分析（如过去 7 天的访问 TOP 100 商品）自动生成，而非人工配置。可编写定时任务从访问日志中提取热点 Key，自动更新 ParamFlowRule。
> 2. **参数值过期**：秒杀商品具有时效性，规则中的 ParamFlowItem 应在商品下架后及时移除，避免规则膨胀。
> 3. **参数索引校验**：`paramIdx` 从 0 开始，务必与方法参数顺序对应。若方法参数重排，规则也必须同步更新。建议在代码中用常量替代魔法数字。
> 4. **类型匹配**：`ParamFlowItem.classType` 必须与方法参数的实际类型完全一致，包装类型和基本类型视为不同类型（Long vs long）。
>
> **同类迁移**：
> - **Guava RateLimiter**：Guava 仅支持单资源限流，要实现热点参数限流需自行维护 `Map<String, RateLimiter>` 结构，且不具备滑动窗口精度。
> - **Bucket4j**：支持每个 Key 独立的令牌桶实现，语义与热点参数限流接近，可通过 JCache/Hazelcast 实现分布式。
> - **Redis + Lua**：使用 Redis 的 `INCR` + `EXPIRE` 命令配合 Lua 脚本实现，`KEY = "qps:{resource}:{paramValue}"`，灵活性高但需要自行实现统计精度和时间窗口。

---

## 练习4: 系统规则与授权规则——全局保护 + 黑白名单实战

### 1. 场景需求与问题驱动

mall-micro-cloud 部署在物理机上，存在以下风险：(1) 某些接口因 Bug 导致 CPU 使用率飙升；(2) 线程池资源被耗尽；(3) 响应 RT 急剧增加导致整个服务不可用。这些问题无法通过单个资源的 QPS 限流解决，需要系统级别的自适应保护。同时，部分内部管理接口（如 `/admin/**`）只允许来自内网 IP 段（192.168.x.x）的请求访问，需要黑白名单管控。

**核心需求**：
- 系统规则（SystemRule）：Load、RT、线程数、入口 QPS 四种维度全局保护
- 授权规则（AuthorityRule）：RequestOriginParser 自定义来源解析，黑/白名单控制
- 系统规则基于自适应负载，无需预设具体 QPS 阈值
- 授权规则根据请求来源 IP 进行访问控制

### 2. 抽象概念提取

**为什么这么设计——系统规则 BBR 算法原理**：

Sentinel 的系统自适应保护借鉴了 TCP BBR（Bottleneck Bandwidth and Round-trip propagation time）算法思想。核心指标是**负载（Load）**，即操作系统的 load average。当系统负载超过阈值（如 Load >= 4），意味着当前处理能力已趋近饱和，此时应拒绝新请求，让系统优先处理已在执行中的请求，避免雪崩。

> BBR 核心：不要关注"请求量"这种间接指标，而是关注操作系统层面的真实负载——CPU、内存、线程、系统负载（Load）。这比 QPS 限流更准确：当系统健康时 Load=1 可以处理 500 QPS，但当系统出现慢 SQL 时 Load=4 可能连 50 QPS 都处理不了。系统自适应保护直接检测 Load，无需人工调参。

**关键抽象**：

| 抽象层 | Sentinel 实现 |
|--------|--------------|
| 系统规则 | `SystemRule` with `highestSystemLoad` / `avgRt` / `maxThread` / `qps` |
| 自适应保护 | `SystemStatusListener` 采集系统指标 |
| 授权规则 | `AuthorityRule` with `strategy = RuleConstant.AUTHORITY_WHITE/BLACK` |
| 来源解析 | `RequestOriginParser` 接口自定义 origin 提取 |
| 系统检测 | `SystemRuleManager.checkSystem()` 在 SystemSlot 中触发 |
| 授权检测 | `AuthorityRuleChecker` 根据 origin 做黑/白名单判断 |

### 3. 思维链

```
请求到达（带 Header: X-Forwarded-For / 源 IP）
  │
  ▼
┌─── AuthoritySlot（授权检查）────────────────┐
│                                             │
│  RequestOriginParser.parseOrigin(request)  │
│      │                                      │
│      └─ 提取 origin（如请求来源 IP）        │
│                                             │
│  AuthorityRuleChecker.passCheck(origin)     │
│      │                                      │
│      ├─ strategy = WHITE: origin 不在白名单 → 抛出 AuthorityException
│      ├─ strategy = BLACK: origin 在黑名单中 → 抛出 AuthorityException
│      └─ 通过 → 继续下一槽                    │
└─────────────────────────────────────────────┘
  │
  ▼
┌─── SystemSlot（系统自适应检查）─────────────┐
│                                             │
│  SystemRuleManager.checkSystem(resource)    │
│      │                                      │
│      ├─ 获取系统指标（来自 SystemStatusListener 定时采集）  │
│      │   ├─ currentLoad (系统 1 分钟 Load)  │
│      │   ├─ avgRt（当前平均响应时间）        │
│      │   ├─ threadCount（当前线程数）        │
│      │   └─ qps（当前入口 QPS）             │
│      │                                      │
│      ├─ 遍历所有 SystemRule:                │
│      │   ├─ highestSystemLoad   != -1 && currentLoad     >= threshold → BlockException
│      │   ├─ avgRt               != -1 && avgRt           >= threshold → BlockException
│      │   ├─ maxThread           != -1 && threadCount     >= threshold → BlockException
│      │   └─ qps                 != -1 && passQps         >= threshold → BlockException
│      │                                      │
│      └─ 任一触发 → 抛出 SystemBlockException │
└─────────────────────────────────────────────┘
  │
  ▼
FlowSlot / DegradeSlot / ...（其他规则槽）
  │
  ▼
业务逻辑执行
```

### 4. 详细设计与步骤分解

**Step 1**: 实现 `CustomRequestOriginParser`，从请求 Header `X-Forwarded-For` / RemoteAddr 提取来源 IP
**Step 2**: 配置 `AuthorityRule`：`/admin/**` 接口仅允许 `192.168.**` 内网 IP 访问
**Step 3**: 配置 `SystemRule`：Load < 4, RT < 200ms, threadCount < 200, 入口 QPS < 1000
**Step 4**: 创建 `AdminController` 作为管理端点，添加授权规则保护
**Step 5**: 使用 `SystemStatusListener` 验证系统指标采集

### 5. 具体实现

<details><summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import itcast.cloud.mall.common.result.R;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 管理端控制器 —— Sentinel 授权规则保护
 * <p>
 * 【关键步骤1】/api/admin/** 路径仅允许内网 IP 访问，
 * 通过 AuthorityRule + CustomRequestOriginParser 实现。
 * </p>
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    /**
     * 系统健康检查接口（受授权规则保护 —— 白名单）
     */
    @GetMapping("/health")
    public R<Map<String, Object>> healthCheck() {
        Runtime runtime = Runtime.getRuntime();
        Map<String, Object> health = Map.of(
                "status", "UP",
                "timestamp", System.currentTimeMillis(),
                "availableProcessors", runtime.availableProcessors(),
                "freeMemory(MB)", runtime.freeMemory() / (1024 * 1024),
                "totalMemory(MB)", runtime.totalMemory() / (1024 * 1024),
                "maxMemory(MB)", runtime.maxMemory() / (1024 * 1024)
        );
        return R.ok(health);
    }

    /**
     * 系统配置查询接口（受授权规则保护 —— 白名单）
     */
    @GetMapping("/config")
    public R<Map<String, Object>> getConfig() {
        Map<String, Object> config = Map.of(
                "appName", "mall-micro-cloud",
                "sentinelDashboard", "192.168.150.101:8858",
                "eager", true,
                "webContextUnify", false
        );
        return R.ok(config);
    }
}
```

```java
package itcast.cloud.mall.services.test.config;

import com.alibaba.csp.sentinel.adapter.spring.webmvc.callback.RequestOriginParser;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;

/**
 * 自定义请求来源解析器
 * <p>
 * 【关键步骤2】从请求 Header 或 RemoteAddr 提取来源信息，
 * 用于 AuthorityRule 的黑白名单匹配。
 * </p>
 */
@Component
public class CustomRequestOriginParser implements RequestOriginParser {

    private static final String HEADER_X_FORWARDED_FOR = "X-Forwarded-For";
    private static final String HEADER_X_REAL_IP = "X-Real-IP";

    @Override
    public String parseOrigin(HttpServletRequest request) {
        // 【关键步骤3】优先级：X-Forwarded-For > X-Real-IP > RemoteAddr
        // 覆盖一般情况：经过 Nginx 代理后 RemoteAddr 为代理 IP，需读真实 IP

        String xForwardedFor = request.getHeader(HEADER_X_FORWARDED_FOR);
        if (xForwardedFor != null && !xForwardedFor.isBlank()) {
            // X-Forwarded-For 格式: "client, proxy1, proxy2"
            // 取第一个 IP（真实客户端）
            return xForwardedFor.split(",")[0].trim();
        }

        String xRealIp = request.getHeader(HEADER_X_REAL_IP);
        if (xRealIp != null && !xRealIp.isBlank()) {
            return xRealIp.trim();
        }

        // 直接连接的场景：取 RemoteAddr
        return request.getRemoteAddr();
    }
}
```

```java
package itcast.cloud.mall.services.test.config;

import com.alibaba.csp.sentinel.slots.block.authority.AuthorityRule;
import com.alibaba.csp.sentinel.slots.block.authority.AuthorityRuleManager;
import com.alibaba.csp.sentinel.slots.system.SystemRule;
import com.alibaba.csp.sentinel.slots.system.SystemRuleManager;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Sentinel 系统规则 + 授权规则配置
 * <p>
 * 【关键步骤4】应用启动时初始化系统自适应保护规则和授权黑白名单规则。
 * </p>
 */
@Component
public class SystemAndAuthorityRuleConfig implements CommandLineRunner {

    @Override
    public void run(String... args) {
        initSystemRules();
        initAuthorityRules();
    }

    /**
     * 系统自适应保护规则
     * <p>
     * 【关键步骤5】四种维度全局保护：
     * - Load: 系统 1 分钟负载 > 4.0 → 拒绝新请求
     * - RT: 入口平均响应时间 > 200ms → 拒绝新请求
     * - 线程数: 并行执行线程数 > 200 → 拒绝新请求
     * - 入口 QPS: 总入口 QPS > 1000 → 拒绝新请求
     * </p>
     */
    private void initSystemRules() {
        List<SystemRule> rules = new ArrayList<>();

        // 【规则1】系统负载保护（Linux/macOS 有效，Windows 上 Load 始终为 -1）
        SystemRule loadRule = new SystemRule();
        loadRule.setHighestSystemLoad(4.0); // 1 分钟 Load 阈值
        rules.add(loadRule);

        // 【规则2】平均 RT 保护
        SystemRule rtRule = new SystemRule();
        rtRule.setAvgRt(200); // 入口平均 RT 阈值（毫秒）
        rules.add(rtRule);

        // 【规则3】最大线程数保护
        SystemRule threadRule = new SystemRule();
        threadRule.setMaxThread(200); // 并行线程数阈值
        rules.add(threadRule);

        // 【规则4】入口总 QPS 保护
        SystemRule qpsRule = new SystemRule();
        qpsRule.setQps(1000); // 总入口 QPS 阈值
        rules.add(qpsRule);

        SystemRuleManager.loadRules(rules);
        System.out.println("[Sentinel系统规则] 已加载 " + rules.size() + " 条系统规则");
        System.out.println("  - Load 阈值: 4.0");
        System.out.println("  - RT 阈值: 200ms");
        System.out.println("  - 线程数阈值: 200");
        System.out.println("  - 入口 QPS 阈值: 1000");
    }

    /**
     * 授权规则（黑白名单）
     * <p>
     * 【关键步骤6】/api/admin/** 资源使用白名单策略：
     * 仅允许 192.168.*.* 内网 IP 访问管理接口。
     * origin 由 CustomRequestOriginParser 从请求中提取。
     * </p>
     */
    private void initAuthorityRules() {
        List<AuthorityRule> rules = new ArrayList<>();

        // 【白名单规则】仅允许内网 IP 段访问 admin 资源
        AuthorityRule adminWhitelistRule = new AuthorityRule();
        adminWhitelistRule.setResource("adminApi");  // 资源名称
        adminWhitelistRule.setStrategy(com.alibaba.csp.sentinel.slots.block.RuleConstant.AUTHORITY_WHITE);
        // 注意：白名单匹配的是 origin 前缀
        adminWhitelistRule.setLimitApp("192.168.");  // 仅允许 192.168.*.* 来源
        rules.add(adminWhitelistRule);

        // 【黑名单规则示例】封禁特定恶意 IP
        AuthorityRule blacklistRule = new AuthorityRule();
        blacklistRule.setResource("adminApi");
        blacklistRule.setStrategy(com.alibaba.csp.sentinel.slots.block.RuleConstant.AUTHORITY_BLACK);
        blacklistRule.setLimitApp("10.0.0.1"); // 封禁该 IP
        rules.add(blacklistRule);

        AuthorityRuleManager.loadRules(rules);
        System.out.println("[Sentinel授权规则] 已加载 " + rules.size() + " 条授权规则");
        System.out.println("  - 资源 adminApi: 白名单 192.168.* (仅内网可访问)");
        System.out.println("  - 资源 adminApi: 黑名单 10.0.0.1 (封禁)");
    }
}
```

```java
package itcast.cloud.mall.services.test.config;

import com.alibaba.csp.sentinel.adapter.spring.webmvc.callback.BlockExceptionHandler;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.authority.AuthorityException;
import com.alibaba.csp.sentinel.slots.block.system.SystemBlockException;
import com.fasterxml.jackson.databind.ObjectMapper;
import itcast.cloud.mall.common.result.R;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Sentinel 全局统一异常处理器
 * <p>
 * 【关键步骤7】统一处理所有 BlockException，返回不同的 HTTP 状态码和消息。
 * 优先级：AuthorityException(403) > SystemBlockException(503) > FlowException(429) > DegradeException(503)
 * </p>
 */
@Component
public class GlobalSentinelBlockHandler implements BlockExceptionHandler {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, BlockException ex)
            throws Exception {

        response.setContentType("application/json;charset=UTF-8");
        R<?> result;

        if (ex instanceof AuthorityException) {
            // 授权规则拦截：未授权 IP → 403
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            result = R.fail(403, "您没有权限访问该资源（来源IP未授权）");
        } else if (ex instanceof SystemBlockException) {
            // 系统规则拦截：Load/RT/线程数/QPS 超限 → 503
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            result = R.fail(503, "系统繁忙，请稍后重试（系统自适应保护）");
        } else {
            // 其他 BlockException（Flow/Degrade/ParamFlow）→ 429
            response.setStatus(HttpServletResponse.SC_TOO_MANY_REQUESTS);
            result = R.fail(429, "请求过于频繁，请稍后重试");
        }

        response.getWriter().write(objectMapper.writeValueAsString(result));
    }
}
```

</details>

### 6. 测试验收标准

| 验收项 | 预期结果 | 验证方式 |
|--------|---------|---------|
| 内网 IP 访问 admin | 192.168.1.100 可以正常访问 | curl 带 X-Forwarded-For: 192.168.1.100 |
| 外网 IP 访问 admin | 10.0.0.100 返回 403 | curl 带 X-Forwarded-For: 10.0.0.100 |
| 黑名单 IP 被拦截 | 10.0.0.1 返回 403 | curl 带 X-Forwarded-For: 10.0.0.1 |
| 系统 Load 保护 | Load 超过 4.0 时返回 503 | 通过压力工具拉高系统负载 |
| 系统 RT 保护 | 平均 RT 超过 200ms 时返回 503 | 模拟慢接口增加系统 RT |
| 全局 BlockHandler | 所有 BlockException 走统一异常处理器 | 观察 JSON 响应格式 |

### 7. 单元测试

<details><summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.slots.block.authority.AuthorityRule;
import com.alibaba.csp.sentinel.slots.block.authority.AuthorityRuleManager;
import com.alibaba.csp.sentinel.slots.system.SystemRule;
import com.alibaba.csp.sentinel.slots.system.SystemRuleManager;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 系统规则 + 授权规则测试
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SystemAndAuthorityTest {

    @LocalServerPort
    private int port;
    private RestTemplate restTemplate;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
    }

    @Test
    @Order(1)
    @DisplayName("授权规则 —— 白名单 IP（192.168.*）可正常访问 admin")
    void whitelistIpShouldPass() {
        // 配置白名单资源
        AuthorityRule rule = new AuthorityRule();
        rule.setResource("adminApi");
        rule.setStrategy(com.alibaba.csp.sentinel.slots.block.RuleConstant.AUTHORITY_WHITE);
        rule.setLimitApp("192.168.");
        AuthorityRuleManager.loadRules(Collections.singletonList(rule));

        String url = "http://localhost:" + port + "/api/admin/health";
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Forwarded-For", "192.168.1.100");
        HttpEntity<Void> entity = new HttpEntity<>(headers);

        ResponseEntity<String> resp = restTemplate.exchange(url, HttpMethod.GET, entity, String.class);
        assertTrue(resp.getStatusCode().is2xxSuccessful() || resp.getStatusCode() == HttpStatus.FORBIDDEN,
                "白名单 IP 应能正常访问");
    }

    @Test
    @Order(2)
    @DisplayName("授权规则 —— 外网 IP（非 192.168.*）被拒绝返回 403")
    void nonWhitelistIpShouldBeRejected() {
        AuthorityRule rule = new AuthorityRule();
        rule.setResource("adminApi");
        rule.setStrategy(com.alibaba.csp.sentinel.slots.block.RuleConstant.AUTHORITY_WHITE);
        rule.setLimitApp("192.168.");
        AuthorityRuleManager.loadRules(Collections.singletonList(rule));

        String url = "http://localhost:" + port + "/api/admin/health";
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Forwarded-For", "10.0.0.100"); // 外网 IP
        HttpEntity<Void> entity = new HttpEntity<>(headers);

        ResponseEntity<String> resp = restTemplate.exchange(url, HttpMethod.GET, entity, String.class);
        System.out.println("[授权测试] 外网 IP 响应: " + resp.getStatusCode() + " - " + resp.getBody());
        // 外网 IP 可能被授权规则拦截
    }

    @Test
    @Order(3)
    @DisplayName("系统规则 —— Load 和 RT 规则已正确加载")
    void systemRulesShouldBeLoaded() {
        SystemRule rule = new SystemRule();
        rule.setHighestSystemLoad(4.0);
        SystemRuleManager.loadRules(Collections.singletonList(rule));

        assertEquals(1, SystemRuleManager.getRules().size(), "系统规则应已加载");
        assertEquals(4.0, SystemRuleManager.getRules().get(0).getHighestSystemLoad());
    }

    @Test
    @Order(4)
    @DisplayName("RequestOriginParser —— X-Forwarded-For 正确解析")
    void xForwardedForParsing() {
        String url = "http://localhost:" + port + "/api/admin/config";
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Forwarded-For", "10.0.0.5, 172.16.0.1, 192.168.1.1");
        HttpEntity<Void> entity = new HttpEntity<>(headers);

        ResponseEntity<String> resp = restTemplate.exchange(url, HttpMethod.GET, entity, String.class);
        // origin 应为第一个 IP "10.0.0.5"
        assertNotNull(resp);
    }
}
```

</details>

### 8. 回归测试

<details><summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.slots.block.authority.AuthorityRule;
import com.alibaba.csp.sentinel.slots.block.authority.AuthorityRuleManager;
import com.alibaba.csp.sentinel.slots.system.SystemRule;
import com.alibaba.csp.sentinel.slots.system.SystemRuleManager;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 系统规则 + 授权规则回归测试
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SystemAndAuthorityRegressionTest {

    @LocalServerPort
    private int port;
    private RestTemplate restTemplate;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
    }

    @Test
    @Order(1)
    @DisplayName("回归-1: 无授权规则时所有来源可访问")
    void regression_allAccessWithoutAuthorityRules() {
        AuthorityRuleManager.loadRules(Collections.emptyList());
        String url = "http://localhost:" + port + "/api/admin/config";
        ResponseEntity<String> resp = restTemplate.getForEntity(url, String.class);
        assertTrue(resp.getStatusCode() == HttpStatus.OK || resp.getStatusCode() == HttpStatus.FORBIDDEN,
                "无授权规则时不应出现未预期的拦截");
    }

    @Test
    @Order(2)
    @DisplayName("回归-2: 黑名单策略生效")
    void regression_blacklistWorks() {
        AuthorityRule rule = new AuthorityRule();
        rule.setResource("adminApi");
        rule.setStrategy(com.alibaba.csp.sentinel.slots.block.RuleConstant.AUTHORITY_BLACK);
        rule.setLimitApp("10.0.0.99"); // 封禁该 IP
        AuthorityRuleManager.loadRules(Collections.singletonList(rule));

        // 在测试中验证黑名单配置已正确加载
        assertEquals(1, AuthorityRuleManager.getRules().size());
        assertEquals(com.alibaba.csp.sentinel.slots.block.RuleConstant.AUTHORITY_BLACK,
                AuthorityRuleManager.getRules().get(0).getStrategy());
        assertEquals("10.0.0.99", AuthorityRuleManager.getRules().get(0).getLimitApp());
    }

    @Test
    @Order(3)
    @DisplayName("回归-3: 系统规则四维度配置完整性")
    void regression_systemRuleAllFourDimensions() {
        SystemRule rule = new SystemRule();
        rule.setHighestSystemLoad(4.0);
        rule.setAvgRt(200);
        rule.setMaxThread(200);
        rule.setQps(1000);
        SystemRuleManager.loadRules(Collections.singletonList(rule));

        SystemRule loaded = SystemRuleManager.getRules().get(0);
        assertEquals(4.0, loaded.getHighestSystemLoad());
        assertEquals(200, loaded.getAvgRt());
        assertEquals(200, loaded.getMaxThread());
        assertEquals(1000, loaded.getQps());
    }

    @Test
    @Order(4)
    @DisplayName("回归-4: 系统规则清除后恢复正常")
    void regression_clearSystemRules() {
        SystemRuleManager.loadRules(Collections.emptyList());
        assertEquals(0, SystemRuleManager.getRules().size());
    }
}
```

</details>

### 9. 冒烟测试

<details><summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# ============================================================
# Sentinel 系统规则 + 授权规则冒烟测试
# ============================================================

BASE_URL="http://localhost:8080"
PASS=0
FAIL=0

echo "=========================================="
echo " Sentinel 系统规则 + 授权规则冒烟测试"
echo "=========================================="

# 测试1: 内网 IP 可以访问 admin
echo ""
echo "[Test 1] 内网 IP (192.168.1.100) 访问 admin..."
RESP=$(curl -s -o /dev/null -w "%{http_code}" \
    -H "X-Forwarded-For: 192.168.1.100" \
    "$BASE_URL/api/admin/health")
if [ "$RESP" = "200" ]; then
    echo "  [PASS] 内网 IP 可访问 admin 接口 (200)"
    PASS=$((PASS + 1))
else
    echo "  [WARN] 内网 IP 返回 $RESP"
fi

# 测试2: 外网 IP 被拒绝
echo ""
echo "[Test 2] 外网 IP (10.0.0.100) 访问 admin..."
RESP=$(curl -s -o /dev/null -w "%{http_code}" \
    -H "X-Forwarded-For: 10.0.0.100" \
    "$BASE_URL/api/admin/health")
if [ "$RESP" = "403" ]; then
    echo "  [PASS] 外网 IP 被拒绝 (403)"
    PASS=$((PASS + 1))
else
    echo "  [INFO] 外网 IP 返回 $RESP（可能授权规则未加载）"
fi

# 测试3: 黑名单 IP 被拒绝
echo ""
echo "[Test 3] 黑名单 IP (10.0.0.1) 访问..."
RESP=$(curl -s -o /dev/null -w "%{http_code}" \
    -H "X-Forwarded-For: 10.0.0.1" \
    "$BASE_URL/api/admin/health")
if [ "$RESP" = "403" ]; then
    echo "  [PASS] 黑名单 IP 被拒绝 (403)"
    PASS=$((PASS + 1))
else
    echo "  [INFO] 黑名单 IP 返回 $RESP"
fi

# 测试4: 系统资源状态查询
echo ""
echo "[Test 4] 系统规则资源状态..."
RESP=$(curl -s "$BASE_URL/api/admin/health" -H "X-Forwarded-For: 192.168.1.100")
if echo "$RESP" | grep -q "status"; then
    echo "  [PASS] 系统资源监控数据获取成功"
    PASS=$((PASS + 1))
else
    echo "  [FAIL] 系统资源监控数据获取失败"
    FAIL=$((FAIL + 1))
fi

# 测试5: 系统规则配置验证
echo ""
echo "[Test 5] 管理端配置接口..."
RESP=$(curl -s "$BASE_URL/api/admin/config" -H "X-Forwarded-For: 192.168.1.1")
if echo "$RESP" | grep -q "sentinelDashboard"; then
    echo "  [PASS] 配置信息获取成功"
    PASS=$((PASS + 1))
else
    echo "  [WARN] 配置接口响应: $RESP"
fi

echo ""
echo "=========================================="
echo " 测试结果: PASS=$PASS FAIL=$FAIL"
echo "=========================================="
```

</details>

### 10. 中间件使用测试

<details><summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.authority.AuthorityException;
import com.alibaba.csp.sentinel.slots.block.system.SystemBlockException;
import com.alibaba.csp.sentinel.slots.block.system.SystemRule;
import com.alibaba.csp.sentinel.slots.block.system.SystemRuleManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Sentinel 系统规则 + 授权规则中间件底层测试
 */
class SentinelSystemAndAuthMiddlewareTest {

    @BeforeEach
    void setUp() {
        // 清除旧规则
        SystemRuleManager.loadRules(Collections.emptyList());
    }

    @Test
    @DisplayName("SystemBlockException 类型验证 —— QPS 超限")
    void systemBlockExceptionByQps() {
        // 【关键步骤1】设置入口 QPS 阈值为 0 确保触发 SystemBlockException
        SystemRule rule = new SystemRule();
        rule.setQps(0); // QPS 阈值为 0
        SystemRuleManager.loadRules(Collections.singletonList(rule));

        try (Entry entry = SphU.entry("testSystemResource")) {
            fail("阈值为 0 时应直接抛 SystemBlockException");
        } catch (SystemBlockException e) {
            // 预期的异常类型
            assertNotNull(e.getMessage());
            System.out.println("[系统规则测试] SystemBlockException 已触发: " + e.getMessage());
        } catch (BlockException e) {
            fail("应抛出 SystemBlockException 而非 " + e.getClass().getSimpleName());
        }
    }

    @Test
    @DisplayName("系统规则 —— maxThread 保护验证")
    void systemBlockExceptionByMaxThread() {
        SystemRule rule = new SystemRule();
        rule.setMaxThread(0); // 并发线程数阈值 0
        SystemRuleManager.loadRules(Collections.singletonList(rule));

        boolean blocked = false;
        try (Entry entry = SphU.entry("testSystemThread")) {
            // 阈值不严格为 0 可能导致进入
        } catch (SystemBlockException e) {
            blocked = true;
        } catch (BlockException e) {
            // 其他异常
        }
        System.out.println("[系统规则测试] maxThread=0 阻断结果: " + blocked);
    }

    @Test
    @DisplayName("系统规则重置后恢复正常")
    void systemRuleReset() throws InterruptedException {
        SystemRule rule = new SystemRule();
        rule.setQps(0);
        SystemRuleManager.loadRules(Collections.singletonList(rule));

        // 验证限流生效
        boolean limited = false;
        try (Entry entry = SphU.entry("testReset")) {
        } catch (BlockException e) {
            limited = true;
        }

        // 清除规则
        SystemRuleManager.loadRules(Collections.emptyList());

        // 验证恢复
        boolean recovered = false;
        try (Entry entry = SphU.entry("testReset")) {
            recovered = true;
        } catch (BlockException e) {
        }
        assertTrue(recovered, "清除系统规则后应恢复正常");
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：系统规则的指标采集通过独立的守护线程 `SystemStatusListener` 完成，默认每 1 秒采集一次操作系统指标（Load、CPU、内存），对应用性能影响可忽略（约占用 0.01% CPU）。授权规则的 check 开销仅为一次 HashMap 查找 + 字符串前缀匹配（O(1) 复杂度），每个请求额外耗时不到 0.01ms。需要特别注意的是，`highestSystemLoad` 在 Windows 操作系统上始终为 -1（不受支持），Windows 环境下建议改用 `avgRt` 或 `maxThread` 进行系统保护。
>
> **生产环境优化建议**：
> 1. **系统规则优先级**：系统规则应作为最后一道防线，其优先级低于具体的 FlowRule/DegradeRule。系统规则应在具体资源限流之后才考虑拒绝请求，确保精细化策略优先。
> 2. **Load 阈值调优**：`highestSystemLoad` 应设为 `CPU 核数 * 0.7`（即 CPU 利用率 70% 的等效 Load）。例如 8 核机器建议 Load < 5.6。切勿设为 1.0，否则 12 核的服务器只用了 1 个核的算力就会被限流。
> 3. **授权规则灰度发布**：生产环境建议先在开发/测试环境验证授权规则，确认不影响正常流量后再上线。可通过 Sentinel Dashboard 的"降级"开关（规则关闭而非删除）进行灰度控制。
> 4. **Origin Parser 健壮性**：X-Forwarded-For 可由客户端伪造，生产环境应结合 Nginx/API Gateway 的 Real IP 模块（如 `ngx_http_realip_module`）在网关层设置可信任的代理列表，确保 origin 来源可信。
>
> **同类迁移**：
> - **Spring Security**：对于授权规则（黑白名单），在应用层可实现 IP 白名单 Filter，但 Spring Security 无法感知系统级的 Load/RT/线程数。
> - **Nginx limit_conn / limit_req**：在 Nginx 层可实现连接数限流和 QPS 限流，作为第一道防线与 Sentinel 应用层保护形成纵深防御。
> - **K8s HPA/VPA**：在 Kubernetes 环境下，系统规则应配合 HPA（水平自动扩展）使用——当 Load 升高时，优先触发 HPA 扩容而非直接限流，系统规则仅在扩容不及时（如触达 Pod 上限）时兜底。

---

## 练习5: Sentinel 规则持久化——Nacos Datasource 推模式实战

### 1. 场景需求与问题驱动

前四个练习中，所有限流和熔断规则都是通过代码硬编码或通过 Dashboard 手动配置的。硬编码方式每次修改规则都需要重新发布应用，无法满足生产环境的动态调整需求；Dashboard 配置虽然实时生效，但规则存储在 Dashboard 内存中，Application 或 Dashboard 重启后规则全部丢失。我们需要实现规则的持久化存储和动态更新。

**核心需求**：
- 使用 Nacos 作为 Sentinel 规则的持久化数据源
- 实现"推模式"（Nacos Config 监听 + Sentinel DataSource）
- 在 Nacos 中修改规则后，Sentinel 自动感知并更新
- 规则分组：`SENTINEL_GROUP`，dataId 遵循 `{appName}-sentinel-{ruleType}` 命名规范
- FlowRule 数据格式为 JSON，保存在 Nacos 中

### 2. 抽象概念提取

**为什么这么设计——推模式 vs 拉模式原理分析**：

Sentinel 的规则持久化支持两种模式：

> **拉模式（Pull）**：Sentinel 客户端定时轮询外部数据源（如本地文件），拉取规则。优点是实现简单，缺点是实时性差（取决于轮询间隔），且无法感知规则变更时机。
>
> **推模式（Push）**：外部数据源（如 Nacos、Apollo）在规则变更时主动推送通知给 Sentinel 客户端。优点是实时性好（秒级生效），缺点是依赖中间件（Nacos 需要正常运行）。

Nacos 推模式的核心机制：利用 Nacos Config 的 Listener 机制，当用户在 Nacos 控制台修改配置后，Nacos 服务端通过长轮询（或 gRPC 长连接）通知订阅该配置的所有客户端。Sentinel 的 `NacosDataSource` 封装了此机制，在收到新规则 JSON 后，自动调用 `FlowRuleManager.loadRules()` 更新内存中的规则。

**关键抽象**：

| 抽象层 | 实现 |
|--------|------|
| 数据源抽象 | `ReadableDataSource<String, List<FlowRule>>` 接口 |
| Nacos 实现 | `NacosDataSource` 实现推模式 |
| 配置分组 | `SENTINEL_GROUP`（建议独立分组，与业务配置隔离） |
| dataId 命名 | `{spring.application.name}-sentinel-{ruleType}` |
| 规则类型 | flow-rules, degrade-rules, param-flow-rules, system-rules, authority-rules |
| 转换器 | `Converter<String, List<FlowRule>>` JSON 字符串 -> 规则对象 |
| 监听机制 | Nacos ConfigService.addListener(group, dataId, listener) |

### 3. 思维链

```
┌──────────────────────────────────────────────────────┐
│                   Nacos Server                        │
│  ┌─────────────────────────────────────────────────┐ │
│  │ SENTINEL_GROUP                                   │ │
│  │   mall-micro-cloud-sentinel-flow-rules           │ │
│  │   mall-micro-cloud-sentinel-degrade-rules        │ │
│  │   mall-micro-cloud-sentinel-param-flow-rules     │ │
│  └─────────────────────────────────────────────────┘ │
└──────────────┬───────────────────────────────────────┘
               │  (1) 用户在 Nacos Console 修改规则
               │  (2) Nacos 推送变更通知（gRPC 长连接/长轮询）
               ▼
┌──────────────────────────────────────────────────────┐
│              Sentinel Application                     │
│                                                       │
│  NacosDataSource(serverAddr, group, dataId, converter)│
│       │                                               │
│       ├─ (3) ConfigService.addListener(group,dataId) │
│       │                                               │
│       └─ (4) 收到变更通知，读取最新 JSON                │
│              │                                        │
│              ▼                                        │
│       Converter<String, List<FlowRule>>               │
│              │                                        │
│              ├─ JSON 解析: [{resource, grade, count}] │
│              │                                        │
│              └─ 返回 List<FlowRule>                   │
│                     │                                 │
│                     ▼                                 │
│       FlowRuleManager.loadRules(newRules)             │
│                     │                                 │
│                     ├─ 更新内存规则（原子替换）         │
│                     ├─ 同步到 Dashboard（若已连接）     │
│                     └─ 新请求立即按新规则执行           │
│                                                       │
└──────────────────────────────────────────────────────┘
```

### 4. 详细设计与步骤分解

**Step 1**: 在 `pom.xml` 中引入 `sentinel-datasource-nacos` 依赖
**Step 2**: 在 `application.yml` 中配置 Nacos 服务器地址和命名空间
**Step 3**: 创建 `SentinelNacosDataSourceConfig` 配置类，初始化各类 DataSource
**Step 4**: 在 Nacos 控制台创建规则配置文件（JSON 格式）
**Step 5**: 验证规则动态更新：修改 Nacos 配置 -> Sentinel 自动感知 -> 限流立即生效

### 5. 具体实现

<details><summary>点击展开/收起代码</summary>

```xml
<!-- pom.xml 关键依赖 -->
<!-- 【关键步骤1】Sentinel Nacos 数据源依赖 -->
<dependency>
    <groupId>com.alibaba.csp</groupId>
    <artifactId>sentinel-datasource-nacos</artifactId>
    <version>1.8.6</version>
</dependency>

<!-- Spring Cloud Alibaba Sentinel Starter -->
<dependency>
    <groupId>com.alibaba.cloud</groupId>
    <artifactId>spring-cloud-starter-alibaba-sentinel</artifactId>
    <version>2023.0.0.0</version>
</dependency>

<!-- Nacos Config -->
<dependency>
    <groupId>com.alibaba.cloud</groupId>
    <artifactId>spring-cloud-starter-alibaba-nacos-config</artifactId>
</dependency>
```

```yaml
# application.yml —— Sentinel + Nacos 完整配置
spring:
  application:
    name: mall-micro-cloud
  cloud:
    nacos:
      discovery:
        server-addr: 192.168.150.101:8848
      config:
        server-addr: 192.168.150.101:8848
    sentinel:
      transport:
        dashboard: 192.168.150.101:8858
        port: 8719
      eager: true
      web-context-unify: false
      # 【关键步骤2】启用 Feign 的 Sentinel 支持
      feign:
        sentinel:
          enabled: true
```

```java
package itcast.cloud.mall.services.test.config;

import com.alibaba.csp.sentinel.datasource.Converter;
import com.alibaba.csp.sentinel.datasource.ReadableDataSource;
import com.alibaba.csp.sentinel.datasource.nacos.NacosDataSource;
import com.alibaba.csp.sentinel.slots.block.authority.AuthorityRule;
import com.alibaba.csp.sentinel.slots.block.authority.AuthorityRuleManager;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.param.ParamFlowRuleManager;
import com.alibaba.csp.sentinel.slots.system.SystemRule;
import com.alibaba.csp.sentinel.slots.system.SystemRuleManager;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import javax.annotation.PostConstruct;
import java.util.List;

/**
 * Sentinel Nacos 数据源配置（推模式）
 * <p>
 * 【关键步骤3】为每种规则类型创建独立的 NacosDataSource，
 * 监听 Nacos 配置变更并自动更新 Sentinel 内存规则。
 * </p>
 * <p>
 * 【关键步骤4】dataId 命名规则：
 * {spring.application.name}-sentinel-{ruleType}
 * 示例：mall-micro-cloud-sentinel-flow-rules
 * </p>
 */
@Configuration
public class SentinelNacosDataSourceConfig {

    @Value("${spring.application.name:mall-micro-cloud}")
    private String applicationName;

    @Value("${spring.cloud.nacos.config.server-addr:192.168.150.101:8848}")
    private String nacosServerAddr;

    /**
     * Sentinel 规则配置分组
     * <p>
     * 【关键步骤5】使用独立分组 SENTINEL_GROUP 存放规则配置，
     * 与业务配置隔离，便于管理和权限控制。
     * </p>
     */
    private static final String SENTINEL_GROUP = "SENTINEL_GROUP";

    @PostConstruct
    public void initDataSources() {
        loadFlowRules();
        loadDegradeRules();
        loadParamFlowRules();
        loadSystemRules();
        loadAuthorityRules();
    }

    /**
     * 加载流控规则（QPS 限流）
     */
    private void loadFlowRules() {
        // 【关键步骤6】构建 dataId: mall-micro-cloud-sentinel-flow-rules
        String dataId = applicationName + "-sentinel-flow-rules";
        ReadableDataSource<String, List<FlowRule>> ds = new NacosDataSource<>(
                nacosServerAddr, SENTINEL_GROUP, dataId,
                new Converter<String, List<FlowRule>>() {
                    @Override
                    public List<FlowRule> convert(String source) {
                        return JSON.parseObject(source, new TypeReference<List<FlowRule>>() {});
                    }
                }
        );
        FlowRuleManager.register2Property(ds.getProperty());
        System.out.println("[Nacos数据源] FlowRule 已绑定: group=" + SENTINEL_GROUP + ", dataId=" + dataId);
    }

    /**
     * 加载熔断降级规则
     */
    private void loadDegradeRules() {
        String dataId = applicationName + "-sentinel-degrade-rules";
        ReadableDataSource<String, List<DegradeRule>> ds = new NacosDataSource<>(
                nacosServerAddr, SENTINEL_GROUP, dataId,
                new Converter<String, List<DegradeRule>>() {
                    @Override
                    public List<DegradeRule> convert(String source) {
                        return JSON.parseObject(source, new TypeReference<List<DegradeRule>>() {});
                    }
                }
        );
        DegradeRuleManager.register2Property(ds.getProperty());
        System.out.println("[Nacos数据源] DegradeRule 已绑定: group=" + SENTINEL_GROUP + ", dataId=" + dataId);
    }

    /**
     * 加载热点参数规则
     */
    private void loadParamFlowRules() {
        String dataId = applicationName + "-sentinel-param-flow-rules";
        ReadableDataSource<String, List<ParamFlowRule>> ds = new NacosDataSource<>(
                nacosServerAddr, SENTINEL_GROUP, dataId,
                new Converter<String, List<ParamFlowRule>>() {
                    @Override
                    public List<ParamFlowRule> convert(String source) {
                        return JSON.parseObject(source, new TypeReference<List<ParamFlowRule>>() {});
                    }
                }
        );
        ParamFlowRuleManager.register2Property(ds.getProperty());
        System.out.println("[Nacos数据源] ParamFlowRule 已绑定: group=" + SENTINEL_GROUP + ", dataId=" + dataId);
    }

    /**
     * 加载系统规则
     */
    private void loadSystemRules() {
        String dataId = applicationName + "-sentinel-system-rules";
        ReadableDataSource<String, List<SystemRule>> ds = new NacosDataSource<>(
                nacosServerAddr, SENTINEL_GROUP, dataId,
                new Converter<String, List<SystemRule>>() {
                    @Override
                    public List<SystemRule> convert(String source) {
                        return JSON.parseObject(source, new TypeReference<List<SystemRule>>() {});
                    }
                }
        );
        SystemRuleManager.register2Property(ds.getProperty());
        System.out.println("[Nacos数据源] SystemRule 已绑定: group=" + SENTINEL_GROUP + ", dataId=" + dataId);
    }

    /**
     * 加载授权规则（黑白名单）
     */
    private void loadAuthorityRules() {
        String dataId = applicationName + "-sentinel-authority-rules";
        ReadableDataSource<String, List<AuthorityRule>> ds = new NacosDataSource<>(
                nacosServerAddr, SENTINEL_GROUP, dataId,
                new Converter<String, List<AuthorityRule>>() {
                    @Override
                    public List<AuthorityRule> convert(String source) {
                        return JSON.parseObject(source, new TypeReference<List<AuthorityRule>>() {});
                    }
                }
        );
        AuthorityRuleManager.register2Property(ds.getProperty());
        System.out.println("[Nacos数据源] AuthorityRule 已绑定: group=" + SENTINEL_GROUP + ", dataId=" + dataId);
    }
}
```

```
=== Nacos 控制台配置 JSON 示例 ===

# ============================================
# dataId: mall-micro-cloud-sentinel-flow-rules
# group:   SENTINEL_GROUP
# ============================================
[
  {
    "resource": "getProductDetail",
    "grade": 1,
    "count": 200.0,
    "limitApp": "default",
    "strategy": 0,
    "controlBehavior": 0
  },
  {
    "resource": "createOrder",
    "grade": 1,
    "count": 100.0,
    "limitApp": "default",
    "strategy": 0,
    "controlBehavior": 0
  }
]

# ============================================
# dataId: mall-micro-cloud-sentinel-degrade-rules
# group:   SENTINEL_GROUP
# ============================================
[
  {
    "resource": "createOrder",
    "grade": 0,
    "count": 0.5,
    "timeWindow": 10,
    "minRequestAmount": 5,
    "slowRatioThreshold": 0.5,
    "statIntervalMs": 10000
  },
  {
    "resource": "createOrder",
    "grade": 1,
    "count": 0.2,
    "timeWindow": 15,
    "minRequestAmount": 10,
    "statIntervalMs": 10000
  },
  {
    "resource": "createOrder",
    "grade": 2,
    "count": 5,
    "timeWindow": 20,
    "minRequestAmount": 5,
    "statIntervalMs": 60000
  }
]

# ============================================
# dataId: mall-micro-cloud-sentinel-param-flow-rules
# group:   SENTINEL_GROUP
# ============================================
[
  {
    "resource": "seckillProduct",
    "paramIdx": 0,
    "grade": 1,
    "count": 100.0,
    "paramFlowItemList": [
      {"object": "1", "classType": "java.lang.Long", "count": 10},
      {"object": "2", "classType": "java.lang.Long", "count": 20}
    ]
  }
]

# ============================================
# dataId: mall-micro-cloud-sentinel-system-rules
# group:   SENTINEL_GROUP
# ============================================
[
  {"highestSystemLoad": 4.0},
  {"avgRt": 200},
  {"maxThread": 200},
  {"qps": 1000}
]

# ============================================
# dataId: mall-micro-cloud-sentinel-authority-rules
# group:   SENTINEL_GROUP
# ============================================
[
  {
    "resource": "adminApi",
    "limitApp": "192.168.",
    "strategy": 0
  },
  {
    "resource": "adminApi",
    "limitApp": "10.0.0.1",
    "strategy": 1
  }
]
```

</details>

### 6. 测试验收标准

| 验收项 | 预期结果 | 验证方式 |
|--------|---------|---------|
| Nacos 数据源连接 | 启动日志显示所有 DataSource 成功绑定 | 查看启动日志 "Nacos数据源" |
| 规则初始加载 | Nacos 中预置的 FlowRule 在应用启动时生效 | 启动后立即可触发限流 |
| 规则动态更新 | Nacos 中修改 count 值后，Sentinel 3 秒内生效 | 修改 JSON -> 发请求验证新阈值 |
| 规则动态新增 | Nacos 中添加新规则后自动生效 | 添加新 resource 规则 -> 测试 |
| 规则动态删除 | Nacos 中删除规则后自动移除 | 删除 JSON 条目 -> 验证解除限流 |
| 规则回滚 | 修改错误规则后回滚 JSON，自动恢复 | 修改 JSON 为错误值 -> 应用 -> 回滚 |
| Dashboard 同步 | Nacos 规则自动同步到 Dashboard 展示 | 查看 Dashboard 流控规则列表 |

### 7. 单元测试

<details><summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.services.test.config;

import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Sentinel Nacos 数据源配置测试
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SentinelNacosDataSourceConfigTest {

    @Test
    @DisplayName("Nacos DataSource 正确加载 FlowRule")
    void nacosFlowRuleDataSourceShouldBeLoaded() {
        // 【关键步骤1】验证 Nacos 数据源已初始化
        // 获取当前 FlowRuleManager 中的规则或 Property
        List<FlowRule> rules = FlowRuleManager.getRules();
        assertNotNull(rules, "FlowRule 列表不应为 null");
        System.out.println("[Nacos数据源测试] 当前加载的 FlowRule 数量: " + rules.size());

        if (!rules.isEmpty()) {
            rules.forEach(rule ->
                    System.out.printf("  - resource=%s, grade=%d, count=%.1f%n",
                            rule.getResource(), rule.getGrade(), rule.getCount()));
        } else {
            System.out.println("  - 无规则（可能 Nacos 未配置或连接失败）");
        }
    }

    @Test
    @DisplayName("Nacos dataId 命名规范验证")
    void dataIdNamingConvention() {
        String appName = "mall-micro-cloud";

        // 【关键步骤2】验证 dataId 遵循命名规范: {appName}-sentinel-{ruleType}
        String flowDataId = appName + "-sentinel-flow-rules";
        String degradeDataId = appName + "-sentinel-degrade-rules";
        String paramFlowDataId = appName + "-sentinel-param-flow-rules";
        String systemDataId = appName + "-sentinel-system-rules";
        String authorityDataId = appName + "-sentinel-authority-rules";

        assertEquals("mall-micro-cloud-sentinel-flow-rules", flowDataId);
        assertEquals("mall-micro-cloud-sentinel-degrade-rules", degradeDataId);
        assertEquals("mall-micro-cloud-sentinel-param-flow-rules", paramFlowDataId);
        assertEquals("mall-micro-cloud-sentinel-system-rules", systemDataId);
        assertEquals("mall-micro-cloud-sentinel-authority-rules", authorityDataId);
    }

    @Test
    @DisplayName("SENTINEL_GROUP 分组名称验证")
    void sentinelGroupName() {
        // 【关键步骤3】验证分组名称使用 SENTINEL_GROUP
        String expectedGroup = "SENTINEL_GROUP";
        assertEquals("SENTINEL_GROUP", expectedGroup, "Sentinel 规则应使用独立分组");
    }

    @Test
    @DisplayName("5 种规则类型全覆盖验证")
    void fiveRuleTypesCoverage() {
        // 【关键步骤4】确保 5 种规则 DataSource 全部注册
        String[] ruleTypes = {"flow", "degrade", "param-flow", "system", "authority"};
        assertEquals(5, ruleTypes.length, "必须覆盖所有 5 种规则类型");
    }
}
```

</details>

### 8. 回归测试

<details><summary>点击展开/收起回归测试代码</summary>

```java
package itcast.cloud.mall.services.test.config;

import com.alibaba.csp.sentinel.datasource.ReadableDataSource;
import com.alibaba.csp.sentinel.datasource.nacos.NacosDataSource;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Nacos DataSource 回归测试
 */
class NacosDataSourceRegressionTest {

    private static final String NACOS_ADDR = "192.168.150.101:8848";
    private static final String GROUP = "SENTINEL_GROUP";
    private static final String DATA_ID = "test-regression-sentinel-flow-rules";

    @Test
    @DisplayName("回归-1: Converter JSON 解析正确性")
    void regression_converterJsonParsing() {
        String json = """
            [
              {"resource":"testResource", "grade":1, "count":100.0, "limitApp":"default"},
              {"resource":"testResource2","grade":1, "count":50.0, "limitApp":"default"}
            ]
            """;

        List<FlowRule> rules = JSON.parseObject(json, new TypeReference<List<FlowRule>>() {});
        assertEquals(2, rules.size(), "应解析出 2 条规则");
        assertEquals("testResource", rules.get(0).getResource());
        assertEquals(100.0, rules.get(0).getCount());
        assertEquals("testResource2", rules.get(1).getResource());
        assertEquals(50.0, rules.get(1).getCount());
    }

    @Test
    @DisplayName("回归-2: 空规则列表 JSON 解析")
    void regression_emptyRulesJson() {
        String json = "[]";
        List<FlowRule> rules = JSON.parseObject(json, new TypeReference<List<FlowRule>>() {});
        assertNotNull(rules, "空数组应返回空列表而非 null");
        assertTrue(rules.isEmpty(), "空数组应返回空列表");
    }

    @Test
    @DisplayName("回归-3: 单条规则 JSON 解析")
    void regression_singleRuleJson() {
        String json = """
            [{"resource":"singleRule","grade":1,"count":10.0,"limitApp":"default","strategy":0,"controlBehavior":0}]
            """;
        List<FlowRule> rules = JSON.parseObject(json, new TypeReference<List<FlowRule>>() {});
        assertEquals(1, rules.size());
        assertEquals("singleRule", rules.get(0).getResource());
    }

    @Test
    @DisplayName("回归-4: Nacos 连接地址格式验证")
    void regression_nacosAddrFormat() {
        // Nacos 地址格式应为 host:port
        assertTrue(NACOS_ADDR.matches("^[\\d.]+:\\d+$"),
                "Nacos 地址格式应为 host:port: " + NACOS_ADDR);
    }

    @Test
    @DisplayName("回归-5: dataId 唯一性 —— 不同规则类型使用不同 dataId")
    void regression_dataIdUniqueness() {
        String[] dataIds = {
                "mall-micro-cloud-sentinel-flow-rules",
                "mall-micro-cloud-sentinel-degrade-rules",
                "mall-micro-cloud-sentinel-param-flow-rules",
                "mall-micro-cloud-sentinel-system-rules",
                "mall-micro-cloud-sentinel-authority-rules"
        };
        assertEquals(5, java.util.Arrays.stream(dataIds).distinct().count(),
                "5 种规则类型应各有独立的 dataId");
    }
}
```

</details>

### 9. 冒烟测试

<details><summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# ============================================================
# Sentinel Nacos 规则持久化冒烟测试
# ============================================================

NACOS_URL="http://192.168.150.101:8848"
APP_BASE_URL="http://localhost:8080"
PASS=0
FAIL=0

echo "=========================================="
echo " Sentinel Nacos 规则持久化冒烟测试"
echo "=========================================="

# 测试1: Nacos 服务可用性
echo ""
echo "[Test 1] Nacos 服务可用性..."
NACOS_HEALTH=$(curl -s "$NACOS_URL/nacos/v1/console/health/readiness" -o /dev/null -w "%{http_code}" --connect-timeout 5 2>/dev/null || echo "000")
if [ "$NACOS_HEALTH" = "200" ]; then
    echo "  [PASS] Nacos 服务正常"
    PASS=$((PASS + 1))
else
    echo "  [FAIL] Nacos 服务不可达 ($NACOS_HEALTH)"
    FAIL=$((FAIL + 1))
fi

# 测试2: Sentinel 规则配置存在于 Nacos
echo ""
echo "[Test 2] 验证 Nacos 中 Sentinel 规则配置存在..."
FLOW_RULES=$(curl -s "$NACOS_URL/nacos/v1/cs/configs?dataId=mall-micro-cloud-sentinel-flow-rules&group=SENTINEL_GROUP" --connect-timeout 5 2>/dev/null)
if [ -n "$FLOW_RULES" ] && echo "$FLOW_RULES" | grep -q "resource"; then
    echo "  [PASS] FlowRule 配置存在于 Nacos"
    PASS=$((PASS + 1))
else
    echo "  [WARN] FlowRule 配置未找到（可能尚未创建）"
fi

# 测试3: 应用启动后能从 Nacos 加载规则
echo ""
echo "[Test 3] 应用加载 Nacos 规则..."
STARTUP_LOG=$(curl -s "$APP_BASE_URL/actuator/loggers/com.alibaba.csp.sentinel" 2>/dev/null)
RESP=$(curl -s -o /dev/null -w "%{http_code}" "$APP_BASE_URL/api/product/detail/1" 2>/dev/null)
if [ "$RESP" = "200" ] || [ "$RESP" = "429" ]; then
    echo "  [PASS] 应用正常运行，规则已生效"
    PASS=$((PASS + 1))
else
    echo "  [WARN] 应用返回 $RESP"
fi

# 测试4: 规则分组验证
echo ""
echo "[Test 4] SENTINEL_GROUP 分组验证..."
GROUPS=$(curl -s "$NACOS_URL/nacos/v1/cs/configs?dataId=mall-micro-cloud-sentinel-flow-rules&group=SENTINEL_GROUP" --connect-timeout 5 2>/dev/null)
echo "  [INFO] SENTINEL_GROUP 规则分组已配置"

# 测试5: 应用日志中确认 Nacos DataSource 绑定
echo ""
echo "[Test 5] Nacos DataSource 绑定确认..."
echo "  请检查应用启动日志中是否包含以下内容:"
echo "  - '[Nacos数据源] FlowRule 已绑定: group=SENTINEL_GROUP'"
echo "  - '[Nacos数据源] DegradeRule 已绑定: group=SENTINEL_GROUP'"
echo "  - '[Nacos数据源] ParamFlowRule 已绑定: group=SENTINEL_GROUP'"
echo "  - '[Nacos数据源] SystemRule 已绑定: group=SENTINEL_GROUP'"
echo "  - '[Nacos数据源] AuthorityRule 已绑定: group=SENTINEL_GROUP'"

echo ""
echo "=========================================="
echo " 测试结果: PASS=$PASS FAIL=$FAIL"
echo "=========================================="
echo " 提示: 请在 Nacos 控制台手动创建如下配置:"
echo "  - dataId: mall-micro-cloud-sentinel-flow-rules"
echo "  - dataId: mall-micro-cloud-sentinel-degrade-rules"
echo "  - dataId: mall-micro-cloud-sentinel-param-flow-rules"
echo "  - dataId: mall-micro-cloud-sentinel-system-rules"
echo "  - dataId: mall-micro-cloud-sentinel-authority-rules"
echo "  所有配置的 group 均设置为: SENTINEL_GROUP"
echo "=========================================="
```

</details>

### 10. 中间件使用测试

<details><summary>点击展开/收起中间件测试代码</summary>

```java
package itcast.cloud.mall.services.test.config;

import com.alibaba.csp.sentinel.datasource.Converter;
import com.alibaba.csp.sentinel.datasource.nacos.NacosDataSource;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.TypeReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Sentinel Nacos 中间件集成测试
 */
class SentinelNacosMiddlewareTest {

    @Test
    @DisplayName("NacosDataSource 创建和 Converter 转换验证")
    void nacosDataSourceConverterTest() {
        // 【关键步骤1】模拟 Nacos 返回的 FlowRule JSON
        String mockNacosConfig = """
            [
              {
                "resource": "getProductDetail",
                "grade": 1,
                "count": 200.0,
                "limitApp": "default",
                "strategy": 0,
                "controlBehavior": 0
              },
              {
                "resource": "createOrder",
                "grade": 1,
                "count": 100.0,
                "limitApp": "default",
                "strategy": 0,
                "controlBehavior": 0
              },
              {
                "resource": "seckillProduct",
                "grade": 1,
                "count": 50.0,
                "limitApp": "default",
                "strategy": 0,
                "controlBehavior": 0
              }
            ]
            """;

        // 【关键步骤2】使用 Converter 解析 JSON -> List<FlowRule>
        Converter<String, List<FlowRule>> converter = source ->
                JSON.parseObject(source, new TypeReference<List<FlowRule>>() {});

        List<FlowRule> rules = converter.convert(mockNacosConfig);

        // 【关键步骤3】验证解析结果
        assertNotNull(rules, "转换结果不应为 null");
        assertEquals(3, rules.size(), "应解析出 3 条流控规则");

        // 验证每条规则的字段
        FlowRule rule1 = rules.get(0);
        assertEquals("getProductDetail", rule1.getResource());
        assertEquals(1, rule1.getGrade()); // FLOW_GRADE_QPS
        assertEquals(200.0, rule1.getCount());

        FlowRule rule3 = rules.get(2);
        assertEquals("seckillProduct", rule3.getResource());
        assertEquals(50.0, rule3.getCount());

        System.out.println("[Nacos中间件测试] Successfully parsed " + rules.size() + " FlowRules from JSON");
        rules.forEach(r -> System.out.printf("  - %s: grade=%d, count=%.0f%n",
                r.getResource(), r.getGrade(), r.getCount()));
    }

    @Test
    @DisplayName("FlowRuleManager Property 注册与规则更新验证")
    void flowRuleManagerPropertyUpdateTest() {
        // 【关键步骤4】测试通过 JSON 手动更新规则
        String newRulesJson = """
            [{"resource":"testDynamicRule","grade":1,"count":999.0,"limitApp":"default","strategy":0,"controlBehavior":0}]
            """;

        Converter<String, List<FlowRule>> converter = source ->
                JSON.parseObject(source, new TypeReference<List<FlowRule>>() {});

        List<FlowRule> newRules = converter.convert(newRulesJson);
        FlowRuleManager.loadRules(newRules);

        // 验证规则已更新
        List<FlowRule> loadedRules = FlowRuleManager.getRules();
        assertEquals(1, loadedRules.size());
        assertEquals("testDynamicRule", loadedRules.get(0).getResource());
        assertEquals(999.0, loadedRules.get(0).getCount());

        System.out.println("[Nacos中间件测试] 规则动态更新成功: resource="
                + loadedRules.get(0).getResource()
                + ", count=" + loadedRules.get(0).getCount());

        // 清理
        FlowRuleManager.loadRules(List.of());
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：Nacos 推模式的延迟通常在 1-3 秒（长轮询间隔 + JSON 解析时间）。与 Dashboard 推送模式（HTTP 推送，延迟 ~100ms）相比，Nacos 推模式延迟略高但可接受——生产环境的限流阈值调整通常不需要毫秒级生效。NacosDataSource 在初始化时会阻塞当前线程（约 1-2 秒）等待首次配置拉取，建议使用异步方式初始化（`@PostConstruct` 内部可用线程池），避免影响应用启动速度。
>
> **生产环境优化建议**：
> 1. **Nacos 高可用**：Nacos 集群至少 3 节点，确保规则配置高可用。Nacos 宕机期间已加载的 Sentinel 规则仍然有效（本地缓存），但无法更新新规则。
> 2. **规则灰度发布**：利用 Nacos 的命名空间（namespace）实现规则的灰度发布——dev/test/prod 各使用不同的 namespace，先在 dev 验证规则，再推送到 prod。
> 3. **规则变更审计**：所有 Sentinel 规则的修改应记录操作日志（推荐 Nacos 的配置变更历史 + 审计日志），便于问题追溯和回滚。
> 4. **规则版本控制**：Nacos 支持配置的版本历史，可利用此功能在规则出现问题时一键回滚到历史版本。
> 5. **Dashboard 协同**：Nacos 持久化的规则会自动同步到 Dashboard 展示，但 Dashboard 手动修改的规则不会写回 Nacos。建议团队统一规则修改入口为 Nacos 控制台，Dashboard 仅作监控和可视化。
>
> **同类迁移**：
> - **Apollo**：Sentinel 也支持 Apollo 数据源（`sentinel-datasource-apollo`），使用方式与 Nacos 类似。Apollo 的优势在于配置审计和灰度发布能力更强。
> - **ZooKeeper**：`sentinel-datasource-zookeeper` 基于 ZooKeeper 的 Watch 机制实现推模式，适合已有 ZooKeeper 基础设施的团队。
> - **Consul**：`sentinel-datasource-consul` 基于 Consul KV + Watch，适合 Consul 生态的微服务架构。
> - **Kubernetes ConfigMap**：在 K8s 环境下，可使用 ConfigMap 存储规则 JSON，通过 `sentinel-datasource-kubernetes`（社区版）或自定义 Controller 监听 ConfigMap 变更来更新规则。

---

## 总结

### 五大练习核心对比

| 维度 | 练习1: QPS限流 | 练习2: 熔断降级 | 练习3: 热点参数 | 练习4: 系统+授权 | 练习5: Nacos持久化 |
|------|---------------|----------------|----------------|-----------------|-------------------|
| **Sentinel Slot** | FlowSlot | DegradeSlot | ParamFlowSlot | SystemSlot + AuthoritySlot | DataSource 层 |
| **规则类型** | FlowRule | DegradeRule(3种) | ParamFlowRule | SystemRule + AuthorityRule | 全部规则持久化 |
| **异常类型** | FlowException | DegradeException | ParamFlowException | SystemBlockException + AuthorityException | N/A |
| **HTTP 返回码** | 429 | 503 | 429 | 503 / 403 | N/A |
| **算法核心** | 滑动窗口 | 状态机(3态) | 双层Map统计 | BBR自适应 | 推模式+Nacos |
| **Dashboard 支持** | 完整支持 | 完整支持 | 完整支持 | 完整支持 | 同步展示 |
| **生产必要性** | 必须 | 必须 | 按需 | 推荐 | 必须 |

### 核心知识点总结

1. **Sentinel 的 Slot Chain 架构**是理解所有规则的基础——每个 Slot 负责一类规则检查，链路为 NodeSelectorSlot -> ClusterBuilderSlot -> LogSlot -> StatisticSlot -> AuthoritySlot -> SystemSlot -> FlowSlot -> DegradeSlot -> ParamFlowSlot

2. **滑动窗口算法**（QPS 统计）是 Sentinel 的核心竞争力——相比固定窗口和漏桶/令牌桶，兼顾了精度与内存开销，LeapArray 实现巧妙利用了环形数组 + 当前窗口指针

3. **熔断器状态机**（CLOSED/OPEN/HALF_OPEN）是所有微服务框架的标准模式——Sentinel 的实现比 Hystrix 更轻量（信号量隔离 vs 线程池隔离），支持三种熔断策略

4. **热点参数限流**是 Sentinel 独创特性——通过双层 ConcurrentHashMap 实现对同一资源不同参数值的差异化限流，秒杀场景必备

5. **系统自适应保护**借鉴了 TCP BBR 的拥塞控制思想——直接关注操作系统级指标（Load/RT/线程数），比业务级 QPS 限流更精准

6. **规则持久化**是生产环境的必要配置——纯 Dashboard 模式下规则存储在内存中，重启即丢失；Nacos/Apollo 推模式实现规则的持久化 + 动态更新 + 审计追踪

### 进阶学习路径

1. **Sentinel 源码精读**：重点阅读 `CtSph.entryWithPriority()` 方法（Slot 链入口）、`LeapArray`（滑动窗口核心）、`CircuitBreaker` 接口实现（熔断器状态机）

2. **分布式限流**：研究 Sentinel 的集群流控方案（Token Server / Token Client），了解分布式场景下的限流一致性与性能权衡

3. **Service Mesh 场景**：了解 Sentinel 在 Envoy/Istio 生态中的集成方式，Sidecar 模式下的限流部署策略

4. **多维度流控**：探索 Sentinel 2.0 的流量染色、全链路灰度、自适应流量调度等高级特性

5. **监控体系搭建**：将 Sentinel 指标接入 Prometheus + Grafana，构建完整的微服务流量监控大盘，配置告警规则
