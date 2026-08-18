package itcast.cloud.mall.services.seckill.service;

import com.baomidou.mybatisplus.extension.service.IService;
import itcast.cloud.mall.api.seckill.dto.StockDeductMessageDTO;
import itcast.cloud.mall.services.seckill.domain.entity.SeckillStockFlow;

/**
 * @author Yjson
 * @date 2026/8/18 12:40
 */
public interface ISeckillStockFlowService extends IService<SeckillStockFlow> {

    void recordStockFlow(StockDeductMessageDTO stockDeductMessageDTO);
}
