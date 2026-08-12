package itcast.cloud.mall.api.cart;

import itcast.cloud.mall.common.vo.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * @author Yjson
 * @date 2026/6/8 9:18
 */
@FeignClient(name="mall-cart-service",contextId = "cart-feign")
public interface CartFeignClient {

    @DeleteMapping("/cart/delete/{id}")
    public Result removeCart(@PathVariable String id);

    @DeleteMapping("/cart/deleteBatch")
    public Result removeCart(@RequestBody List<String> ids);


}
