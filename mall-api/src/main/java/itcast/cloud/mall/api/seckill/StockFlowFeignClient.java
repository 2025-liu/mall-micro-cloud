package itcast.cloud.mall.api.seckill;

import itcast.cloud.mall.api.seckill.dto.StockDeductMessageDTO;
import itcast.cloud.mall.common.vo.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "mall-seckill-service", contextId = "seckill-stock-flow-feign")
public interface StockFlowFeignClient {
    @PostMapping("/seckill-stock-flow")
    Result recordStockFlow(@RequestBody StockDeductMessageDTO dto);
}