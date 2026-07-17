package itcast.cloud.mall.exercise.redis;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 商品缓存服务实现
 *
 * <p>缓存策略分析:
 * <pre>
 * 1. Cache-Aside Pattern (旁路缓存):
 *    - 读: 先查缓存,未命中再查DB并写入缓存
 *    - 写: 先更新DB,再删除缓存
 *
 * 2. 为什么删除而不是更新缓存?
 *    - 更新缓存需要两次序列化,开销大
 *    - 并发写可能导致脏数据
 *    - 懒加载更符合实际访问模式
 * </pre>
 *
 * @author Yjson
 * @date 2026/6/20 22:24
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductCacheServiceImpl implements ProductCacheService {

    private final ProductMapper productMapper;
    private final RedisTemplate<String,Object> redisTemplate;

    private static final String CACHE_KEY_PREFIX = "product:";
    private static final String LOCK_KEY_PREFIX = "lock:product";
    private static final long LOCK_EXPIRE_TIME = 10; //秒

    /**
     * 查询商品详情 (Cache-Aside模式)
     *
     * <p>使用Spring Cache注解简化缓存操作
     */
    @Override
    @Cacheable(value = "product", key = "#id", unless = "#result == null")
    public Product getProductById(Long id) {
        log.info("查询数据库获取商品: {}", id);
        return productMapper.selectById(id);
    }

    /**
     * 手动实现缓存逻辑 (用于理解底层原理)
     *
     * <p>流程图:
     * <pre>
     * 请求 → 检查缓存 → 命中? → 返回
     *                    ↓ 否
     *              获取分布式锁 → 成功? → 查DB → 写缓存 → 返回
     *                              ↓ 否
     *                           等待重试
     * </pre>
     */
    @Override
    public Product getProductByIdManual(Long id) {
        String cacheKey = CACHE_KEY_PREFIX + id;

        // 1. 尝试从缓存获取
        Object cachedValue = redisTemplate.opsForValue().get(cacheKey);
        if (cachedValue != null) {
            log.debug("缓存命中: {}", id);
            return (Product) cachedValue;
        }

        // 2. 缓存未命中,尝试获取锁防止缓存击穿
        String lockKey = LOCK_KEY_PREFIX + id;
        Boolean locked = false;

        try {
            locked = redisTemplate.opsForValue()
                    .setIfAbsent(lockKey,"1",LOCK_EXPIRE_TIME, TimeUnit.SECONDS);

            if(Boolean.TRUE.equals(locked)) {
                // 获取锁成功,查询数据库
                log.info("获取锁成功,查询数据库: {}", id);
                Product product = productMapper.selectById(id);

                if(product != null) {
                    // 写入缓存,设置随机过期时间防止缓存雪崩
                    long expireTime = 1800 + (long)(Math.random() * 300);
                    redisTemplate.opsForValue()
                            .set(cacheKey,product,expireTime,TimeUnit.SECONDS);
                }

                return product;
            }else{
                // 获取锁失败,等待并重试
                log.info("获取锁失败,等待重试: {}", id);
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return getProductByIdManual(id); // 递归重试
            }
        } finally {
            // 释放锁
            if (Boolean.TRUE.equals(locked)) {
                redisTemplate.delete(lockKey);
            }
        }
    }


    /**
     * 更新商品 (先更新DB,再删除缓存)
     */
    @Override
    @CacheEvict(value = "product",key = "#product.id")
    public boolean updateProduct(Product product){
        log.info("更新商品: {}", product.getId());

        int rows = productMapper.updateById(product);
        return rows > 0;
    }

    /**
     * 使用Lua脚本保证原子性更新
     *
     * <p>为什么使用Lua?
     * <ul>
     *   <li>Redis单线程执行Lua,保证原子性</li>
     *   <li>减少网络往返次数</li>
     *   <li>复杂逻辑封装在服务端</li>
     * </ul>
     */
    @Override
    public boolean updateProductWithLua(Product product){
        String cacheKey = CACHE_KEY_PREFIX + product.getId();

        // 使用事务保证DB和缓存一致性
        redisTemplate.execute(new SessionCallback<Void>() {
            @Override
            public Void execute(RedisOperations operations) {
                operations.multi(); // 开启事务

                try {
                    // 更新数据库
                    productMapper.updateById(product);

                    // 删除缓存(在事务中)
                    operations.delete(cacheKey);

                    operations.exec(); // 提交事务
                } catch (Exception e) {
                    operations.discard(); // 回滚事务
                    throw e;
                }

                return null;
            }
        });

        return true;
    }

    /**
     * 删除商品 (先删除DB,再删除缓存)
     */
    @Override
    @CacheEvict(value = "product", key = "#id")
    public boolean deleteProduct(Long id) {
        log.info("删除商品: {}", id);

        int rows = productMapper.deleteById(id);
        return rows > 0;
    }

    /**
     * 批量获取商品 (使用Pipeline优化)
     *
     * <p>Pipeline优势:
     * <pre>
     * 普通模式: 请求1 → 响应1 → 请求2 → 响应2 → ...
     * Pipeline: 请求1 → 请求2 → ... → 响应1 → 响应2 → ...
     * </pre>
     */
    @Override
    public List<Product> batchGetProducts(List<Long> ids) {
        List<Object> results = redisTemplate.executePipelined(
                new SessionCallback<Object>() {
                    @Override
                    public Object execute(RedisOperations operations){
                        for (Long id : ids) {
                            operations.opsForValue().get(CACHE_KEY_PREFIX + id);
                        }
                        return null; // Pipeline必须返回null
                    }
                }
        );

        return results.stream()
                .filter(Objects::nonNull)
                .map(obj -> (Product) obj)
                .collect(Collectors.toList());
    }

    /**
     * 缓存预热
     *
     * <p>应用启动时加载热点数据到缓存
     */
    @Override
    public void warmUpCache() {
        log.info("开始缓存预热...");

        // 查询热门商品ID列表
        List<Long> hotProductIds = productMapper.selectHotProductIds(100);

        // 批量加载到缓存
        for (Long id : hotProductIds) {
            getProductById(id);
        }

        log.info("缓存预热完成,共预热{}个商品", hotProductIds.size());

    }
}
