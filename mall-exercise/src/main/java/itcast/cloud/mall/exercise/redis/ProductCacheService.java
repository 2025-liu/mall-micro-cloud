package itcast.cloud.mall.exercise.redis;

import java.util.List;

/**
 * 商品缓存服务接口
 *
 * <p>缓存策略:
 * <ul>
 *   <li>读: 先查缓存,未命中再查DB并写入缓存</li>
 *   <li>写: 先更新DB,再删除缓存</li>
 *   <li>防止: 缓存穿透、缓存击穿、缓存雪崩</li>
 * </ul>
 *
 * @author Yjson
 * @date 2026/6/20 22:24
 */
public interface ProductCacheService {

    /**
     * 查询商品详情 (使用Spring Cache注解)
     *
     * @param id 商品ID
     * @return 商品信息
     */
    Product getProductById(Long id);

    /**
     * 手动实现缓存逻辑 (用于理解底层原理)
     *
     * <p>包含完整的缓存击穿防护逻辑
     *
     * @param id 商品ID
     * @return 商品信息
     */
    Product getProductByIdManual(Long id);

    /**
     * 更新商品 (先更新DB,再删除缓存)
     *
     * <p>使用CacheEvict自动删除缓存
     *
     * @param product 商品信息
     * @return 是否成功
     */
    boolean updateProduct(Product product);

    /**
     * 使用Lua脚本保证原子性更新
     *
     * @param product 商品信息
     * @return 是否成功
     */
    boolean updateProductWithLua(Product product);

    /**
     * 删除商品 (先删除DB,再删除缓存)
     *
     * @param id 商品ID
     * @return 是否成功
     */
    boolean deleteProduct(Long id);

    /**
     * 批量查询商品 (使用Redis Pipeline优化)
     *
     * @param ids 商品ID列表
     * @return 商品列表
     */
    List<Product> batchGetProducts(java.util.List<Long> ids);

    /**
     * 缓存预热
     *
     * <p>应用启动时加载热点数据到缓存,防止服务启动后大量请求穿透到DB
     */
    void warmUpCache();
}
