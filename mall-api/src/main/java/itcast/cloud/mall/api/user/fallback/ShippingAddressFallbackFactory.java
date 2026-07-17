package itcast.cloud.mall.api.user.fallback;

import itcast.cloud.mall.api.user.ShippingAddressFeignClient;
import itcast.cloud.mall.api.user.dto.ShippingAddressDTO;
import itcast.cloud.mall.common.vo.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 配送地址 Feign 远程调用熔断降级工厂
 *
 * FallbackFactory vs Fallback:
 * - Fallback: 无法获取远程调用失败的具体原因（Throwable），不推荐
 * - FallbackFactory: 可以拿到 Throwable cause，便于日志排查，推荐
 *
 * 触发条件:
 * 1. 远程服务不可用（宕机/网络不通）
 * 2. 远程调用超时
 * 3. 远程服务返回非 2xx 状态码（需配合 Sentinel 规则）
 *
 * 降级策略:
 * - 查询地址列表: 返回空列表 + 提示信息，不阻塞下单业务流程
 *
 * 配合配置: feign.sentinel.enabled=true
 */
@Slf4j
@Component
public class ShippingAddressFallbackFactory
        implements FallbackFactory<ShippingAddressFeignClient> {

    @Override
    public ShippingAddressFeignClient create(Throwable cause) {
        // 记录远程调用的真实异常信息，便于排查
        log.error("【熔断降级】用户服务远程调用失败: {}", cause.getMessage(), cause);

        // 返回 Feign 接口的匿名实现 → 降级兜底逻辑
        return new ShippingAddressFeignClient() {

            @Override
            public Result<List<ShippingAddressDTO>> listByUserId(String userId) {
                log.warn("【降级】查询用户地址失败，返回空列表 userId={}", userId);
                // 降级策略: 返回空列表，不阻塞下单等业务流程
                List<ShippingAddressDTO> fallbackList = new ArrayList<>();
                ShippingAddressDTO fallback = new ShippingAddressDTO();
                fallback.setId(0L);
                fallback.setShippingAddress("地址服务暂不可用，请稍后重试");
                fallback.setName("降级兜底-配送地址");
                fallbackList.add(fallback);
                return Result.success(fallbackList);
            }
        };
    }
}
