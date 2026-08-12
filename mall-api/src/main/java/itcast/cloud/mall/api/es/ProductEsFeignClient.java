package itcast.cloud.mall.api.es;

import com.baomidou.mybatisplus.core.metadata.IPage;
import itcast.cloud.mall.api.es.dto.SkuInfoDTO;
import itcast.cloud.mall.api.product.dto.ProductQueryDTO;
import itcast.cloud.mall.common.vo.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

/**
 * @author Yjson
 * @date 2026/8/6 15:21
 */
@FeignClient(name = "mall-es-service",contextId = "product-es-feign")
public interface ProductEsFeignClient {

    @GetMapping("/product/page")
     Result<IPage> page(@RequestBody ProductQueryDTO queryDTO);
}
