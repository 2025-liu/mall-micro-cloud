package itcast.cloud.mall.services.test.service.impl;

import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.alibaba.csp.sentinel.slots.block.flow.FlowException;
import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.common.vo.Result;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class ProductSentinelHandler {

    /**
     * blockHandler：限流/熔断统一兜底
     * ★ 必须是 public static
     */
    // ★ blockHandler 方法：处理限流/熔断被拦截时的友好提示
    // 参数规则：原方法全部入参 + BlockException 放在最后
    public static Result<String> stockCheckBlockHandler(Long productId, BlockException ex) {
        if (ex instanceof FlowException) {
            log.warn("商品库存校验触发限流，商品ID:{}", productId);
            return Result.fail(429, "【限流保护】当前访问人数过多，请稍后重试");
        } else if (ex instanceof DegradeException) {
            log.warn("商品库存校验触发熔断，商品ID:{}", productId);
            return Result.fail(429, "【熔断降级】服务响应缓慢，临时关闭实时库存查询");
        } else {
            return Result.fail(429, "请求被Sentinel拦截，请稍后操作");
        }
    }

    /**
     * fallback：业务代码异常兜底
     * ★ 必须是 public static
     */
    // fallback 方法：处理业务异常
// 参数：原方法入参 + Throwable（可选）
    public static Result<String> stockCheckFallback(Long productId, Throwable t) {
        log.error("库存校验业务异常，商品ID:{}，异常：{}", productId, t.getMessage());
        // 返回缓存的兜底库存数据
        return Result.success("【兜底数据】商品ID:" + productId + " 库存：999件（缓存数据，可能不准）");
    }
}