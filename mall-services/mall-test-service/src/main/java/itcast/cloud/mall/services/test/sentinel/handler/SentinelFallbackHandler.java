package itcast.cloud.mall.services.test.sentinel.handler;

import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.Map;

/**
 * Sentinel 统一 FallbackHandler 处理类
 *
 * 设计要点:
 * 1. 所有方法必须是 public static —— Fallback 要求（当用在 fallbackClass 中时）
 * 2. 方法参数 = 原方法参数 + Throwable（最后一个参数, 可选）
 * 3. 返回类型必须与原方法一致
 *
 * 触发条件: 业务代码抛出异常时（非 BlockException）
 * - RuntimeException: 业务异常
 * - IOException: IO 异常
 * - 任何其他 Throwable
 *
 * blockHandler vs fallback 关键区别:
 * ┌─────────────┬──────────────────────┬───────────────────┐
 * │             │ blockHandler         │ fallback           │
 * ├─────────────┼──────────────────────┼───────────────────┤
 * │ 触发条件    │ Sentinel 规则触发    │ 业务代码抛异常     │
 * │ 异常类型    │ BlockException       │ Throwable          │
 * │ 典型用途    │ "活动太火爆，请稍后" │ "系统异常，兜底数据"│
 * └─────────────┴──────────────────────┴───────────────────┘
 */
@Slf4j
public class SentinelFallbackHandler {

    /**
     * 业务异常兜底 — 返回缓存数据
     *
     * 触发示例:
     * - NPE（空指针）
     * - SQLException（数据库挂了）
     * - 自定义 BusinessException
     */
    public static Map<String, Object> handleRiskyFallback(Throwable t) {
        log.error("【降级】业务异常触发 fallback: {}", t.getMessage());
        Map<String, Object> result = new HashMap<>();
        result.put("code", 500);
        result.put("message", "查询失败，为您返回缓存兜底数据");
        result.put("cacheTime", System.currentTimeMillis());
        result.put("fallback", true);
        return result;
    }

    /**
     * 带参数的业务异常兜底
     */
    public static Map<String, Object> handleQueryFallback(Long productId, Throwable t) {
        log.error("【降级】商品查询失败: productId={}, error={}", productId, t.getMessage());
        Map<String, Object> result = new HashMap<>();
        result.put("code", 500);
        result.put("message", "商品查询失败，返回兜底数据");
        result.put("productId", productId);
        result.put("productName", "默认商品（缓存）");
        result.put("price", 0);
        result.put("fallback", true);
        return result;
    }
}
