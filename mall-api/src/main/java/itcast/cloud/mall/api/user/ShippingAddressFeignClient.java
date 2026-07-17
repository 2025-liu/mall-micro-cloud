package itcast.cloud.mall.api.user;

import itcast.cloud.mall.api.interceptor.HeaderInterceptor;
import itcast.cloud.mall.api.user.dto.ShippingAddressDTO;
import itcast.cloud.mall.api.user.fallback.ShippingAddressFallbackFactory;
import itcast.cloud.mall.common.vo.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

/**
 * 用户配送地址远程调用 Feign 客户端
 *
 * @author Yjson
 * @date 2026/7/14 8:56
 */
//同一服务下多个Feign客户端，通过contextId 解决冲突
@FeignClient(
        name = "mall-user-service",
        contextId = "shipping-address-feign",
        configuration = HeaderInterceptor.class,
        fallbackFactory = ShippingAddressFallbackFactory.class  // Sentinel 熔断降级
)
public interface ShippingAddressFeignClient {

    /**
     * 根据用户ID获取用户收货地址
     * 返回Result因为user服务有GlobalResponseAdvice统一包装
     */
    @GetMapping("/user/shippingAddress/{userId}")
    Result<List<ShippingAddressDTO>> listByUserId(@PathVariable("userId") String userId);

}