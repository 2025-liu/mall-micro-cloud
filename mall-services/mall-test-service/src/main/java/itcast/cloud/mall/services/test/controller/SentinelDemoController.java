package itcast.cloud.mall.services.test.controller;

import com.alibaba.csp.sentinel.annotation.SentinelResource;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.services.test.sentinel.handler.SentinelBlockHandler;
import itcast.cloud.mall.services.test.sentinel.handler.SentinelFallbackHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Sentinel 限流熔断演示控制器
 *
 * 覆盖文档中的 6 大场景:
 * ┌────────┬──────────────────────┬─────────────────────────────────┐
 * │ 场景   │ 功能                 │ 关键注解                        │
 * ├────────┼──────────────────────┼─────────────────────────────────┤
 * │ 场景 1 │ QPS 限流             │ @SentinelResource + blockHandler│
 * │ 场景 2 │ 慢调用熔断           │ @SentinelResource + blockHandler│
 * │ 场景 3 │ 异常率熔断           │ blockHandler + fallback         │
 * │ 场景 4 │ 热点参数限流         │ @SentinelResource + blockHandler│
 * │ 场景 5 │ Feign 远程调用熔断   │ @FeignClient + fallbackFactory  │
 * │ 场景 6 │ 关联资源限流         │ @SentinelResource + blockHandler│
 * └────────┴──────────────────────┴─────────────────────────────────┘
 *
 * 测试前准备:
 * 1. 启动 Sentinel Dashboard（192.168.150.101:8858）
 * 2. 确保 Nacos 配置中心已配置 sentinel.yml 规则持久化
 * 3. 启动 mall-test-service 和 mall-user-service
 *
 * 测试方法:
 * 1. 浏览器访问 Sentinel 控制台: http://192.168.150.101:8858
 * 2. 在控制台实时配置规则，观察限流/熔断效果
 * 3. 使用 JMeter/Postman 做并发压力测试
 */
@Slf4j
@Tag(name = "Sentinel 限流熔断演示")
@RestController
@RequestMapping("/sentinel")
public class SentinelDemoController {

    // ============================================================
    // 场景 1: QPS 限流 + blockHandler
    //
    // Sentinel 控制台配置:
    //   资源名: queryProduct
    //   QPS 阈值: 2（方便测试，快速刷新浏览器即可触发）
    //   流控模式: 直接
    //   流控效果: 快速失败
    //
    // 测试: 浏览器快速刷新 http://localhost:9000/api/test/sentinel/query?productId=10001
    //       正常时返回商品信息，限流时返回 "当前查询人数太多"
    // ============================================================
    @Operation(summary = "场景1: QPS 限流 — 模拟商品查询")
    @GetMapping("/query")
    @SentinelResource(
            value = "queryProduct",
            blockHandler = "handleQueryBlock"
    )
    public Map<String, Object> queryProduct(
            @Parameter(description = "商品ID") @RequestParam Long productId) {
        log.info("【正常】执行商品查询: productId={}", productId);
        Map<String, Object> result = new HashMap<>();
        result.put("productId", productId);
        result.put("productName", "iPhone 17 Pro");
        result.put("price", 8999);
        result.put("message", "查询成功");
        result.put("fallback", false);
        return result;
    }

    /** 处理限流/熔断 */
    public Map<String, Object> handleQueryBlock(Long productId, BlockException ex) {
        if (ex instanceof FlowException) {
            log.warn("【限流】商品查询被限流: productId={}", productId);
            Map<String, Object> result = new HashMap<>();
            result.put("code", 429);
            result.put("message", "当前查询人数太多，请稍后再试");
            result.put("productId", productId);
            return result;
        }
        if (ex instanceof DegradeException) {
            log.warn("【熔断】商品查询被熔断: productId={}", productId);
            Map<String, Object> result = new HashMap<>();
            result.put("code", 429);
            result.put("message", "商品服务暂时熔断中，请使用缓存数据");
            result.put("productId", productId);
            return result;
        }
        Map<String, Object> result = new HashMap<>();
        result.put("code", 429);
        result.put("message", "服务被保护中");
        return result;
    }

    // ============================================================
    // 场景 2: 慢调用熔断 — 模拟慢查询
    //
    // Sentinel 控制台配置:
    //   资源名: slowQuery
    //   熔断策略: 慢调用比例
    //   最大 RT: 200ms
    //   比例阈值: 0.5（超过 50% 请求响应 > 200ms 则熔断）
    //   最小请求数: 5
    //   熔断时长: 5 秒
    //
    // 测试: 多次访问 http://localhost:9000/api/test/sentinel/slow-query
    //       60% 概率触发慢查询(800ms)，连续触发后触发熔断
    // ============================================================
    @Operation(summary = "场景2: 慢调用熔断 — 模拟慢查询")
    @GetMapping("/slow-query")
    @SentinelResource(
            value = "slowQuery",
            blockHandler = "handleSlowBlock"
    )
    public Map<String, Object> slowQuery() throws InterruptedException {
        // 60% 概率模拟慢查询 (800ms)
        if (Math.random() < 0.6) {
            TimeUnit.MILLISECONDS.sleep(800);
            log.warn("【慢查询】本次查询耗时 800ms");
        } else {
            TimeUnit.MILLISECONDS.sleep(100);
            log.info("【正常】本次查询耗时 100ms");
        }
        Map<String, Object> result = new HashMap<>();
        result.put("status", "ok");
        result.put("method", "slowQuery");
        return result;
    }

    public Map<String, Object> handleSlowBlock(BlockException ex) {
        log.warn("【熔断】慢查询熔断触发");
        Map<String, Object> result = new HashMap<>();
        result.put("code", 429);
        result.put("message", "查询服务熔断中，请5秒后重试");
        result.put("tip", "原因: 超过50%请求响应>200ms");
        return result;
    }

    // ============================================================
    // 场景 3: 异常率熔断 + fallback
    //
    // Sentinel 控制台配置:
    //   资源名: riskyQuery
    //   熔断策略: 异常比例
    //   比例阈值: 0.3（超过 30% 请求抛异常则熔断）
    //   最小请求数: 5
    //   熔断时长: 5 秒
    //
    // 关键: blockHandler 处理 Sentinel 规则 → fallback 处理业务异常
    // 测试: 多次访问 http://localhost:9000/api/test/sentinel/risky-query
    //       50% 概率抛异常 → 触发 fallback → 异常率 > 30% → 触发熔断 → blockHandler
    // ============================================================
    @Operation(summary = "场景3: 异常率熔断 + fallback — 模拟异常查询")
    @GetMapping("/risky-query")
    @SentinelResource(
            value = "riskyQuery",
            blockHandler = "handleRiskyBlock",
            fallback = "handleRiskyFallback"
    )
    public Map<String, Object> riskyQuery() {
        // 50% 概率模拟业务异常
        if (Math.random() < 0.5) {
            throw new RuntimeException("模拟数据库查询异常");
        }
        Map<String, Object> result = new HashMap<>();
        result.put("status", "ok");
        result.put("method", "riskyQuery");
        result.put("message", "正常返回");
        return result;
    }

    /** 处理 Sentinel 规则触发（限流/熔断） */
    public Map<String, Object> handleRiskyBlock(BlockException ex) {
        log.warn("【熔断】异常率熔断触发");
        Map<String, Object> result = new HashMap<>();
        result.put("code", 429);
        result.put("message", "已触发熔断，接口异常率过高");
        return result;
    }

    /** 处理业务异常（fallback） */
    public Map<String, Object> handleRiskyFallback(Throwable t) {
        log.error("【降级】业务异常触发 fallback: {}", t.getMessage());
        Map<String, Object> result = new HashMap<>();
        result.put("code", 500);
        result.put("message", "查询失败，为您返回缓存兜底数据");
        result.put("cacheTime", System.currentTimeMillis());
        result.put("fallback", true);
        return result;
    }

    // ============================================================
    // 场景 4: 热点参数限流
    //
    // Sentinel 控制台配置:
    //   资源名: hotProductDetail
    //   参数索引: 0（productId）
    //   单机阈值: 100000（普通商品不限制）
    //   热点规则: 参数值=10001 → QPS 阈值 3
    //   热点规则: 参数值=10002 → QPS 阈值 1
    //
    // 测试: 快速刷新 productId=10001 → 触发热点限流
    //       productId=99999 → 不限流
    // ============================================================
    @Operation(summary = "场景4: 热点参数限流 — 热门商品特殊限制")
    @GetMapping("/hot-detail")
    @SentinelResource(
            value = "hotProductDetail",
            blockHandler = "handleHotBlock"
    )
    public Map<String, Object> hotProductDetail(
            @Parameter(description = "商品ID") @RequestParam Long productId,
            @Parameter(description = "用户ID") @RequestParam Long userId) {
        log.info("【正常】商品详情查询: productId={}, userId={}", productId, userId);
        Map<String, Object> result = new HashMap<>();
        result.put("productId", productId);
        result.put("userId", userId);
        result.put("productName", "热门商品-" + productId);
        result.put("price", 5999);
        result.put("message", "查询成功");
        return result;
    }

    public Map<String, Object> handleHotBlock(
            Long productId, Long userId, BlockException ex) {
        log.warn("【热点限流】商品 {} 访问过于频繁, userId={}", productId, userId);
        Map<String, Object> result = new HashMap<>();
        result.put("code", 429);
        result.put("message", "该商品访问过于频繁，请稍后再试");
        result.put("productId", productId);
        return result;
    }

    // ============================================================
    // 场景 6: 关联资源限流
    //
    // Sentinel 控制台配置:
    //   资源: queryOrder（当前资源，读操作）
    //   流控模式: 关联
    //   关联资源: updateOrder（写操作）
    //   阈值: QPS=2
    //   效果: updateOrder QPS > 2 → queryOrder 被限流
    //
    // 测试:
    //   1. 先用 JMeter/脚本 疯狂调 POST /sentinel/update-order（触发写 QPS>2）
    //   2. 再调 GET /sentinel/query-order → 被关联限流
    // ============================================================
    @Operation(summary = "场景6a: 关联限流 — 读操作（被保护方）")
    @GetMapping("/query-order")
    @SentinelResource(
            value = "queryOrder",
            blockHandler = "handleQueryOrderBlock"
    )
    public Map<String, Object> queryOrder() {
        log.info("【正常】查询订单");
        Map<String, Object> result = new HashMap<>();
        result.put("status", "ok");
        result.put("type", "查询订单");
        return result;
    }

    public Map<String, Object> handleQueryOrderBlock(BlockException ex) {
        log.warn("【关联限流】查询订单被限流：写操作过于频繁");
        Map<String, Object> result = new HashMap<>();
        result.put("code", 429);
        result.put("message", "订单更新高峰，查询暂时限流，请稍后");
        return result;
    }

    @Operation(summary = "场景6b: 关联限流 — 写操作（触发方）")
    @PostMapping("/update-order")
    public Map<String, Object> updateOrder() {
        log.info("【正常】更新订单");
        Map<String, Object> result = new HashMap<>();
        result.put("status", "ok");
        result.put("type", "更新订单");
        return result;
    }
}