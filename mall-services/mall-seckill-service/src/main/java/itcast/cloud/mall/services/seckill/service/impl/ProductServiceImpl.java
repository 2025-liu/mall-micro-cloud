package itcast.cloud.mall.services.seckill.service.impl;

import itcast.cloud.mall.api.seckill.dto.SeckillActivityDTO;
import itcast.cloud.mall.api.seckill.dto.SeckillGoodsDTO;
import itcast.cloud.mall.api.seckill.dto.StockDeductDTO;
import itcast.cloud.mall.common.constant.ResultCodeEnum;
import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.services.seckill.service.IPageService;
import itcast.cloud.mall.services.seckill.service.IProductService;
import itcast.cloud.mall.services.seckill.service.ISeckillActivityService;
import itcast.cloud.mall.services.seckill.service.ISeckillGoodsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * @author Yjson
 * @date 2026/8/12 15:31
 */
@Service
public class ProductServiceImpl implements IProductService {

    @Autowired
    private RedisTemplate redisTemplate;
    @Autowired
    private IPageService pageService;
    @Autowired
    private ISeckillActivityService seckillActivityService;

    @Autowired
    private ISeckillGoodsService seckillGoodsService;

    /**
     * 获取今天的秒杀商品
     */
    @Override
    public List<SeckillGoodsDTO> listTodaySeckillGoods() {
        // 获取今天的活动
        List<SeckillActivityDTO> activityList = seckillActivityService.listAllByToday();
        // 提取活动的id
        List<Integer> activityIdList = activityList.stream().map(SeckillActivityDTO::getId).toList();
        // 获取活动对应的商品
        List<SeckillGoodsDTO> goodsList = new ArrayList<>();
        for (Integer activityId : activityIdList) {
            // 获取活动对应的商品（加入缓存，过期时间为24小时）
            goodsList.addAll(seckillGoodsService.listByActivityId(activityId));
        }
        return goodsList;
    }

    /**
     * 创建秒杀商品详情静态页
     */
    @Override
    public void generateHtml() throws Exception {
        // 获取今天的活动
        List<SeckillActivityDTO> activityList = seckillActivityService.listAllByToday();
        // 提取活动的id
        List<Integer> activityIdList = activityList.stream().map(SeckillActivityDTO::getId).toList();
        // 生成静态页面
        for (Integer activityId : activityIdList) {
            pageService.generateProductTemplate(activityId);
        }
    }

    /**
     * 将商品库存写入缓存
     */
    @Override
    public void loadStockCache() {
        // 获取今天的活动
        List<SeckillActivityDTO> activityList = seckillActivityService.listAllByToday();
        // 提取活动的id
        List<Integer> activityIdList = activityList.stream().map(SeckillActivityDTO::getId).toList();
        for (Integer activityId : activityIdList) {
            // 获取活动对应的商品
            List<SeckillGoodsDTO> goodsList = seckillGoodsService.listByActivityId(activityId);
            // 缓存商品
            for (SeckillGoodsDTO goods : goodsList) {
                // 缓存商品库存
                // 以seckill + 活动 id + 商品 id 作为key
                String key = String.format("seckill-%s-%s",activityId,goods.getSkuId());
                redisTemplate.opsForValue().set(key,goods.getStoreCount());
                redisTemplate.expire(key,1, TimeUnit.DAYS);
            }
        }
    }

    /**
     * 库存扣减
     *
     * @param stockDeductDTO
     */
    @Override
    public void decreaseStock(StockDeductDTO stockDeductDTO) {
        // 提取商品ID
        String key = "seckill-" + stockDeductDTO.getActivityId() + "-" + stockDeductDTO.getSkuId();
        // 提取商品库存
        int count = Integer.parseInt(redisTemplate.opsForValue().get(key).toString());
        // 如果库存大于0，则减1
        if(count > 0){
            redisTemplate.opsForValue().decrement(key);
        }else {
            throw new BusinessException(ResultCodeEnum.STOCK_SHORTAGE);
        }
    }
}
