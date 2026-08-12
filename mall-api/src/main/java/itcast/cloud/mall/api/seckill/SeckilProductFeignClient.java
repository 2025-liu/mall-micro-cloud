package itcast.cloud.mall.api.seckill;

import itcast.cloud.mall.api.seckill.dto.SeckillGoodsDTO;
import itcast.cloud.mall.common.vo.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

/**
 * @author
 * @date 2026/8/12 15:35
 */
@FeignClient(name = "mall-seckill-service",contextId = "seckill-product-feign")
public interface SeckilProductFeignClient {

    @GetMapping("/product/listTodaySeckillGoods")
    Result<List<SeckillGoodsDTO>> listTodaySeckillGoods();

    @GetMapping("/product/generateHtml")
    void generateHtml() throws Exception;

    @GetMapping("/product/loadStockCache")
    void loadStockCache();
}
