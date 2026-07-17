package itcast.cloud.mall.services.test.sentinel.handler;

import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowException;
import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.Map;

/**
 * Sentinel 统一 BlockHandler 处理类
 *
 * 设计要点:
 * 1. 所有方法必须是 public static —— BlockHandler 要求
 * 2. 方法参数 = 原方法参数 + BlockException（最后一个参数）
 * 3. 返回类型必须与原方法一致
 *
 * 触发条件: Sentinel 规则（限流/熔断/热点/授权）触发时
 * - FlowException: QPS 超限
 * - DegradeException: 熔断
 * - ParamFlowException: 热点参数限流
 * - AuthorityException: 黑白名单授权
 */
@Slf4j
public class SentinelBlockHandler {

    // ========================================
    // QPS 限流 + 熔断的通用 BlockHandler
    // ========================================

    /** 处理 queryProduct 的限流/熔断 */
    public static Map<String, Object> handleQueryBlock(Long productId, BlockException ex) {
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

    // ========================================
    // 慢调用熔断的 BlockHandler
    // ========================================

    public static Map<String, Object> handleSlowBlock(BlockException ex) {
        log.warn("【熔断】慢查询熔断触发");
        Map<String, Object> result = new HashMap<>();
        result.put("code", 429);
        result.put("message", "查询服务熔断中，请5秒后重试");
        result.put("tip", "原因: 超过50%请求响应>500ms");
        return result;
    }

    // ========================================
    // 异常率熔断的 BlockHandler（处理 Sentinel 规则触发）
    // ========================================

    public static Map<String, Object> handleRiskyBlock(BlockException ex) {
        log.warn("【熔断】异常率熔断触发");
        Map<String, Object> result = new HashMap<>();
        result.put("code", 429);
        result.put("message", "已触发熔断，接口异常率过高");
        return result;
    }

    // ========================================
    // 热点参数限流的 BlockHandler
    // ========================================

    public static Map<String, Object> handleHotBlock(
            Long productId, Long userId, BlockException ex) {
        log.warn("【热点限流】商品 {} 访问过于频繁, userId={}", productId, userId);
        Map<String, Object> result = new HashMap<>();
        result.put("code", 429);
        result.put("message", "该商品访问过于频繁，请稍后再试");
        result.put("productId", productId);
        return result;
    }

    // ========================================
    // 关联限流的 BlockHandler
    // ========================================

    public static Map<String, Object> handleQueryOrderBlock(BlockException ex) {
        log.warn("【关联限流】查询订单被限流：写操作过于频繁");
        Map<String, Object> result = new HashMap<>();
        result.put("code", 429);
        result.put("message", "订单更新高峰，查询暂时限流，请稍后");
        return result;
    }
}
