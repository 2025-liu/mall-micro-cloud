package itcast.cloud.mall.api.product;

import itcast.cloud.mall.api.interceptor.HeaderInterceptor;
import itcast.cloud.mall.api.product.dto.DeductStockDTO;
import itcast.cloud.mall.api.es.dto.SkuInfoDTO;
import itcast.cloud.mall.api.product.fallback.SkuInfoFallbackFactory;
import itcast.cloud.mall.common.vo.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * @author Yjson
 * @date 2026/7/25 15:19
 */
@FeignClient(
        name = "mall-product-service",
        contextId = "skuInfo-feign",
        configuration = HeaderInterceptor.class,
        fallbackFactory = SkuInfoFallbackFactory.class)
public interface SkuInfoFeignClient {
    @PostMapping("/skuInfo/deductStock")
    Result deductStock(@RequestBody DeductStockDTO deductStockDTO);

    @GetMapping( "/skuInfo/listAll")
    Result<List<SkuInfoDTO>> listAll();

}
