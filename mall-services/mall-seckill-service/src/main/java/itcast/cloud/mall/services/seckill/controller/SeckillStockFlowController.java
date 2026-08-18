package itcast.cloud.mall.services.seckill.controller;

import itcast.cloud.mall.api.seckill.dto.StockDeductMessageDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.seckill.service.ISeckillStockFlowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Yjson
 * @date 2026/8/18 13:23
 */
@RestController
@RequestMapping("/seckill-stock-flow")
public class SeckillStockFlowController {

    @Autowired
    private ISeckillStockFlowService seckillStockFlowService;

    @PostMapping("/record")
    public Result addSeckillStockFlow(StockDeductMessageDTO stockDeductMessageDTO){
        seckillStockFlowService.recordStockFlow(stockDeductMessageDTO);
        return Result.success();
    }
}
