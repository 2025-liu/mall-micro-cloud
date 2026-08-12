package itcast.cloud.mall.api.order;

import itcast.cloud.mall.common.vo.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * @author Yjson
 * @date 2026/6/8 9:19
 */
@FeignClient(name = "mall-order-service", contextId = "order-feign")
public interface OrderFeignClient {
    @DeleteMapping("/order/remove/{orderId}")
    Result removeById(@PathVariable("orderId") Long orderId);
}
