package itcast.cloud.mall.services.seckill.service;

import itcast.cloud.mall.api.seckill.dto.SeckillGoodsDTO;
import itcast.cloud.mall.api.seckill.dto.StockDeductDTO;

import java.util.List;

public interface IProductService {
    /**
     * 获取今天的秒杀商品
     */
    List<SeckillGoodsDTO> listTodaySeckillGoods();
    /**
     * 创建秒杀商品详情静态页
     */
    void generateHtml() throws Exception;
    /**
     * 将商品库存写入缓存
     */
    void loadStockCache();

    /**
     *  库存扣减
     */
    void decreaseStock(StockDeductDTO stockDeductDTO);

    // 恢复库存接口（在 ProductServiceImpl 中新增）
    void restoreStock(StockDeductDTO stockDeductDTO);
}
