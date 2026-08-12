package itcast.cloud.mall.api.es;

import itcast.cloud.mall.api.es.dto.SkuInfoDTO;
import itcast.cloud.mall.common.vo.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

/**
 * @author Yjson
 * @date 2026/8/6 15:21
 */
@FeignClient(name = "mall-es-service",contextId = "skuInfo-es-feign")
public interface SkuInfoEsFeignClient {
    @PostMapping("/search/save")
    Result save(@RequestBody SkuInfoDTO skuInfoDTO);

    @DeleteMapping("/search/delete/{id}")
    Result delete(@PathVariable("id") Long id);

    @PutMapping("/search/update")
    Result update(@RequestBody SkuInfoDTO skuInfoDTO);
}
