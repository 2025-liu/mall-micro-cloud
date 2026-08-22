package itcast.cloud.mall.services.seckill.service.impl;

import itcast.cloud.mall.api.seckill.dto.SeckillActivityDTO;
import itcast.cloud.mall.api.seckill.dto.SeckillGoodsDTO;
import itcast.cloud.mall.api.seckill.dto.StockDeductDTO;
import itcast.cloud.mall.api.seckill.dto.StockDeductMessageDTO;
import itcast.cloud.mall.common.constant.ResultCodeEnum;
import itcast.cloud.mall.common.constant.SeckillRedisKeyConstant;
import itcast.cloud.mall.common.exception.BusinessException;
import itcast.cloud.mall.common.filter.CacheBloomFilter;
import itcast.cloud.mall.services.seckill.service.IPageService;
import itcast.cloud.mall.services.seckill.service.IProductService;
import itcast.cloud.mall.services.seckill.service.ISeckillActivityService;
import itcast.cloud.mall.services.seckill.service.ISeckillGoodsService;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * @author Yjson
 * @date 2026/8/12 15:31
 */
@Service
@Slf4j
public class ProductServiceImpl implements IProductService {

    @Autowired
    private RedisTemplate redisTemplate;
    @Autowired
    private IPageService pageService;
    @Autowired
    private ISeckillActivityService seckillActivityService;

    @Autowired
    private ISeckillGoodsService seckillGoodsService;

    @Autowired
    private RedissonClient redissonClient;

    @Autowired
    private StreamBridge streamBridge;

    // ProductServiceImpl 注入布隆过滤器
    @Autowired
    private CacheBloomFilter<String> cacheBloomFilter;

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
                String stockKey = SeckillRedisKeyConstant.stockKey(activityId,Long.valueOf(goods.getSkuId()));
                redisTemplate.opsForValue().set(stockKey,goods.getStoreCount());
                redisTemplate.expire(stockKey,1, TimeUnit.DAYS);

                // 缓存商品库存布隆过滤器
                cacheBloomFilter.add(stockKey);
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

       /* // 提取商品ID
        String key = "seckill-" + stockDeductDTO.getActivityId() + "-" + stockDeductDTO.getSkuId();
        // 提取商品库存
        int count = Integer.parseInt(redisTemplate.opsForValue().get(key).toString());
        // 如果库存大于0，则减1
        if(count > 0){
            redisTemplate.opsForValue().decrement(key);
        }else {
            throw new BusinessException(ResultCodeEnum.STOCK_SHORTAGE);
        }*/

        /*// 1.创建锁
        // 1.1 构建锁的key
        String lockKey = "lock:seckill:"+ stockDeductDTO.getActivityId() + "-" + stockDeductDTO.getSkuId();
        // 1.2 创建锁对象
        RLock lock = redissonClient.getLock(lockKey);
        // 2. 构建库存key
        String stockKey = "seckill-" + stockDeductDTO.getActivityId() + "-" + stockDeductDTO.getSkuId();
        try{
            // 3.尝试获取锁(等待3秒，锁自动释放时间10秒)
            boolean isLocked = lock.tryLock(3,10,TimeUnit.SECONDS);
            if(!isLocked){
                log.warn("获取分布式锁失败");
                throw new BusinessException(7001,"系统繁忙，请稍后重试");
            }
            log.info("获取分布式锁成功，开始扣减库存");
            // 4. 使用原子操作 decrement 扣减库存（替代 get+decrement 非原子模式）
            //    decrement 返回扣减后的值，如果 key 不存在则返回 null
            Long remainCount = redisTemplate.opsForValue().decrement(stockKey);
            if (remainCount == null) {
                // key 不存在：库存未初始化或已过期
                log.error("库存key不存在，秒杀活动未初始化或已过期: {}", stockKey);
                throw new BusinessException(ResultCodeEnum.STOCK_SHORTAGE);
            }
            // 5. 判断扣减结果
            if (remainCount >= 0) {
                log.info("库存扣减成功，剩余库存：{}", remainCount);
            } else {
                // 超卖回滚：把多减的加回来
                redisTemplate.opsForValue().increment(stockKey);
                log.warn("库存不足，已回滚, stockKey: {}, remainCount: {}", stockKey, remainCount);
                throw new BusinessException(ResultCodeEnum.STOCK_SHORTAGE);
            }
        }catch (InterruptedException  e){
            Thread.currentThread().interrupt();
            log.error("获取锁被中断", e);
            throw new BusinessException(7002, "系统异常");
        }finally {
            // 6. 释放锁（必须检查是否当前线程持有）
            if(lock.isHeldByCurrentThread()){
                lock.unlock();
                log.info("释放分布式锁");
            }
        }*/

        String stockKey = SeckillRedisKeyConstant.stockKey(stockDeductDTO.getActivityId(), stockDeductDTO.getSkuId());
        String lockKey = SeckillRedisKeyConstant.stockLockKey(stockDeductDTO.getActivityId(), stockDeductDTO.getSkuId());
        RLock lock = redissonClient.getLock(lockKey);

        // 判断布隆过滤器中是否包含key
        if (!cacheBloomFilter.mightContain(stockKey)) {
            log.warn("商品不存在");
            throw new BusinessException(7003, "库存不存在");
        }

        try{
            boolean isLocked = lock.tryLock(3,TimeUnit.SECONDS);
            if(!isLocked){
                log.warn("获取分布式锁失败");
                throw new BusinessException(7001,"系统繁忙，请稍后重试");
            }
            log.info("获取分布式锁成功，开始扣减库存");
            // 1. 查询扣减库存
            Object stockObj = redisTemplate.opsForValue().get(stockKey);
            if(stockObj == null){
                throw new BusinessException(7003,"库存不存在");
            }
            int beforeStock = Integer.parseInt(stockObj.toString());

            if(beforeStock <= 0){
                throw new BusinessException(ResultCodeEnum.STOCK_SHORTAGE);
            }

            // 2. Redis 原子扣减
            //    使用原子操作 decrement 扣减库存（替代 get+decrement 非原子模式）
            //    decrement 返回扣减后的值，如果 key 不存在则返回 null
            Long remainCount = redisTemplate.opsForValue().decrement(stockKey);
            if (remainCount == null) {
                // key 不存在：库存未初始化或已过期
                log.error("库存key不存在，秒杀活动未初始化或已过期: {}", stockKey);
                throw new BusinessException(ResultCodeEnum.STOCK_SHORTAGE);
            }

            //  判断扣减结果
            if (remainCount >= 0) {
                log.info("库存扣减成功，剩余库存：{}", remainCount);
            } else {
                // 超卖回滚：把多减的加回来
                redisTemplate.opsForValue().increment(stockKey);
                log.warn("库存不足，已回滚, stockKey: {}, remainCount: {}", stockKey, remainCount);
                throw new BusinessException(ResultCodeEnum.STOCK_SHORTAGE);
            }

            int afterStock = remainCount != null ? remainCount.intValue() : 0;

            // 3. 发送 MQ 消息 （异步同步到数据库）
            StockDeductMessageDTO message = new StockDeductMessageDTO();
            message.setActivityId(stockDeductDTO.getActivityId());
            message.setSkuId(stockDeductDTO.getSkuId());
            message.setQuantity(stockDeductDTO.getQuantity());
            message.setBeforeStock(beforeStock);
            message.setAfterStock(afterStock);
            message.setTransactionId(lockKey+":"+System.currentTimeMillis());
            message.setDeductTime(LocalDateTime.now());

            streamBridge.send("stockDeductOutput-out-0", message);

            log.info("库存扣减成功，剩余库存：{}，已发送MQ消息", afterStock);
        }catch (InterruptedException e){
            Thread.currentThread().interrupt();
            throw  new BusinessException(7002,"系统异常");
        }finally {
            if(lock.isHeldByCurrentThread()){
                lock.unlock();
            }
        }

    }

    // 恢复库存接口（在 ProductServiceImpl 中新增）
    @Override
    public void restoreStock(StockDeductDTO stockDeductDTO) {
        // 1. 构建 Key（统一使用常量类）
        String stockKey = SeckillRedisKeyConstant.stockKey(stockDeductDTO.getActivityId(), stockDeductDTO.getSkuId());
        String lockKey = SeckillRedisKeyConstant.stockLockKey(stockDeductDTO.getActivityId(), stockDeductDTO.getSkuId());
        RLock lock = redissonClient.getLock(lockKey);

        // 2. 幂等校验（基于 activityId + skuId + quantity）
        String transactionId = "restore:" + stockDeductDTO.getActivityId() + ":"
                + stockDeductDTO.getSkuId() + ":" + stockDeductDTO.getQuantity()
                + ":" + System.currentTimeMillis();
        // 注意：此处用当前时间戳保证每次恢复的 transactionId 唯一
        // 外部调用方应传入自己的 transactionId（如 orderId + cancelTime）

        try {
            // 3. 获取分布式锁（等待3秒，持有10秒）
            boolean isLocked = lock.tryLock(3, 10, TimeUnit.SECONDS);
            if (!isLocked) {
                log.warn("获取恢复库存锁失败: {}", lockKey);
                throw new BusinessException(7001, "系统繁忙，请稍后重试");
            }

            // 4. 查询恢复前库存
            Object stockObj = redisTemplate.opsForValue().get(stockKey);
            if (stockObj == null) {
                log.warn("库存Key不存在，无法恢复: {}", stockKey);
                throw new BusinessException(7003, "库存不存在");
            }
            int beforeStock = Integer.parseInt(stockObj.toString());

            // 5. Redis 恢复库存（原子自增）
            Long afterStock = redisTemplate.opsForValue().increment(stockKey, stockDeductDTO.getQuantity());
            log.info("库存恢复成功：stockKey={}, before={}, after={}, quantity={}",
                    stockKey, beforeStock, afterStock, stockDeductDTO.getQuantity());

            // 6. 发送恢复流水消息（异步同步到数据库）
            StockDeductMessageDTO message = new StockDeductMessageDTO();
            message.setActivityId(stockDeductDTO.getActivityId());
            message.setSkuId(stockDeductDTO.getSkuId());
            message.setQuantity(stockDeductDTO.getQuantity());          // 正数=恢复
            message.setBeforeStock(beforeStock);
            message.setAfterStock(afterStock != null ? afterStock.intValue() : beforeStock + stockDeductDTO.getQuantity());
            message.setTransactionId(transactionId);
            message.setDeductTime(LocalDateTime.now());

            streamBridge.send("stockDeductOutput-out-0", message);
            log.info("已发送库存恢复MQ消息: transactionId={}", transactionId);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("恢复库存被中断", e);
            throw new BusinessException(7002, "系统异常");
        } catch (Exception e) {
            log.error("恢复库存异常", e);
            throw new BusinessException(7003, "库存恢复失败");
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
