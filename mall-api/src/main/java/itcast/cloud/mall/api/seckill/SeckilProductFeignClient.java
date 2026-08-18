package itcast.cloud.mall.api.seckill;

import itcast.cloud.mall.api.seckill.dto.SeckillGoodsDTO;
import itcast.cloud.mall.api.seckill.dto.StockDeductDTO;
import itcast.cloud.mall.common.vo.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * @author
 * @date 2026/8/12 15:35
 */
@FeignClient(name = "mall-seckill-service",contextId = "seckill-product-feign")
public interface SeckilProductFeignClient {

    @GetMapping("/seckill/product/listTodaySeckillGoods")
    Result<List<SeckillGoodsDTO>> listTodaySeckillGoods();

    @PostMapping("/seckill/product/generateHtml")
    void generateHtml() throws Exception;

    @PostMapping("/seckill/product/loadStockCache")
    void loadStockCache();

    @PutMapping("/seckill/product/restoreStock")
    Result restoreStock(@RequestBody StockDeductDTO stockDeductDTO);
}
