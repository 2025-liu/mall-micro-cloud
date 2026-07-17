package itcast.cloud.mall.exercise.redis;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 商品Mapper (模拟)
 *
 * <p>MyBatis映射接口,提供商品数据访问能力。
 * 此处使用模拟实现,不依赖实际数据库,便于测试和学习。
 *
 * @author Yjson
 * @date 2026/6/20 22:24
 */
@Mapper
public interface ProductMapper {

    /**
     * 根据ID查询商品
     *
     * @param id 商品ID
     * @return 商品信息,不存在返回null
     */
    @Select("SELECT * FROM product WHERE id = #{id}")
    Product selectById(@Param("id") Long id);

    /**
     * 更新商品信息
     *
     * @param product 商品信息
     * @return 影响行数
     */
    @Update("UPDATE product SET name = #{name}, price = #{price}, stock = #{stock}, " +
            "sub_title = #{subTitle}, status = #{status}, update_time = NOW() " +
            "WHERE id = #{id}")
    int updateById(Product product);

    /**
     * 根据ID删除商品
     *
     * @param id 商品ID
     * @return 影响行数
     */
    @Select("DELETE FROM product WHERE id = #{id}")
    int deleteById(@Param("id") Long id);

    /**
     * 查询热门商品ID列表
     *
     * <p>用于缓存预热
     *
     * @param limit 数量限制
     * @return 热门商品ID列表
     */
    @Select("SELECT id FROM product WHERE status = 1 ORDER BY sales DESC LIMIT #{limit}")
    List<Long> selectHotProductIds(@Param("limit") int limit);
}