package itcast.cloud.mall.exercise.mp;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import itcast.cloud.mall.exercise.entity.SkuInfo;
import itcast.cloud.mall.exercise.mapper.SkuInfoMapper;
import lombok.Data;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 商品统计服务
 * 练习重点: 聚合查询 + groupBy + last()用法详解
 *
 * ==================== 核心API解析 ====================
 *
 * 1. selectMaps(): 返回 List<Map<String, Object>>
 *    - 每条记录转为Map，key为数据库字段名(非Java属性名)
 *    - 适用于聚合查询，不需要映射到实体类
 *    - 示例: SELECT brand_name, COUNT(*) FROM sku_info
 *      返回: [{brand_name="Apple", count(*)=10}, ...]
 *
 * 2. selectOne(): 返回单条记录 Map<String, Object>
 *    - 只返回第一条记录
 *    - 适用于聚合统计返回单条结果的场景
 *    - 示例: SELECT COUNT(*), AVG(price) FROM sku_info
 *      返回: {count(*)=100, avg(price)=5999.0}
 *
 * 3. last(String sql): 追加SQL片段到查询末尾
 *    - 直接拼接到SQL末尾，不经过MyBatis-Plus处理
 *    - 有SQL注入风险，不要用于用户输入
 *    - ⚠️ 重要: last()是追加，不是替换！会保留Wrapper已构建的SQL
 *    - 常用于: LIMIT子句、ORDER BY固定值
 *    - 错误用法: last("SELECT ...") 会追加到已有SELECT后面，造成语法错误
 *    - 正确用法: last("LIMIT 10")
 *
 * 4. select(): 指定查询字段
 *    - LambdaQueryWrapper只支持Lambda字段引用
 *    - QueryWrapper支持字符串字段名和聚合函数(推荐用于聚合查询)
 *    - 示例: new QueryWrapper<>().select("COUNT(*) as total", "AVG(price) as avgPrice")
 *
 * ==================== 聚合查询两种方式 ====================
 *
 * 方式1: QueryWrapper + 字符串聚合函数 (推荐用于聚合)
 *   QueryWrapper<SkuInfo> wrapper = new QueryWrapper<>();
 *   wrapper.select("COUNT(*) as total", "AVG(price) as avg")
 *          .eq("status", 0);
 *
 * 方式2: LambdaQueryWrapper + Lambda字段 (用于普通查询)
 *   wrapper.select(SkuInfo::getBrandName)
 *          .groupBy(SkuInfo::getBrandName);
 *
 * 方式3: last() + LIMIT (适合分页优化)
 *   wrapper.eq(SkuInfo::getStatus, 0)
 *          .last("LIMIT 10");
 *
 * @author Yjson
 * @date 2026/6/16 21:05
 */
@Service
public class ProductStatisticsService {

    private final SkuInfoMapper skuInfoMapper;

    public ProductStatisticsService(SkuInfoMapper skuInfoMapper) {
        this.skuInfoMapper = skuInfoMapper;
    }

    /**
     * 统计各品牌商品数量
     *
     * 【方式1】QueryWrapper + 聚合函数 + groupBy()
     * 注意: LambdaQueryWrapper不支持字符串select，聚合查询需用QueryWrapper
     *
     * @return {品牌名: 数量}
     */
    public Map<String, Long> countByBrand() {
        QueryWrapper<SkuInfo> queryWrapper = new QueryWrapper<>();

        // 生成的SQL: SELECT brand_name, COUNT(*) as cnt FROM sku_info WHERE deleted=0 GROUP BY brand_name
        queryWrapper.select("brand_name", "COUNT(*) as cnt");
        queryWrapper.groupBy("brand_name");

        // selectMaps返回: [{brand_name="Apple", cnt=10}, ...]
        // Map的key是数据库字段名或别名
        List<Map<String, Object>> maps = skuInfoMapper.selectMaps(queryWrapper);

        return maps.stream()
                .filter(map -> map.get("brand_name") != null)
                .collect(Collectors.toMap(
                        map -> (String) map.get("brand_name"),
                        map -> ((Number) map.get("cnt")).longValue(),
                        (v1, v2) -> v1
                ));
    }

    /**
     * 统计各分类商品数量
     *
     * @return {分类名: 数量}
     */
    public Map<String, Long> countByCategory() {
        QueryWrapper<SkuInfo> queryWrapper = new QueryWrapper<>();
        queryWrapper.select("category_name", "COUNT(*) as cnt")
                .eq("status", 0)
                .groupBy("category_name");

        List<Map<String, Object>> maps = skuInfoMapper.selectMaps(queryWrapper);

        return maps.stream()
                .filter(map -> map.get("category_name") != null)
                .collect(Collectors.toMap(
                        map -> (String) map.get("category_name"),
                        map -> ((Number) map.get("cnt")).longValue(),
                        (v1, v2) -> v1
                ));
    }

    /**
     * 计算价格统计信息
     *
     * 【方式1】QueryWrapper + 字符串聚合函数
     * QueryWrapper支持字符串参数，适合聚合查询
     *
     * @return 统计结果
     */
    public PriceStatistics getPriceStatistics() {
        // 使用QueryWrapper，支持字符串select
        QueryWrapper<SkuInfo> queryWrapper = new QueryWrapper<>();

        // 【正确用法】QueryWrapper.select()传入聚合函数字符串
        // 生成的SQL: SELECT COUNT(*) as total, AVG(price) as avgPrice, ... FROM sku_info WHERE status=0 AND deleted=0
        queryWrapper.select(
                "COUNT(*) as total",
                "AVG(price) as avgPrice",
                "MAX(price) as maxPrice",
                "MIN(price) as minPrice"
        );
        queryWrapper.eq("status", 0);

        // selectOne返回单条记录: {total=100, avgPrice=5999.0, maxPrice=9999.0, minPrice=999.0}
        Map<String, Object> map = skuInfoMapper.selectMaps(queryWrapper)
                .stream()
                .findFirst()
                .orElse(null);

        if (map == null) {
            return new PriceStatistics();
        }

        PriceStatistics stats = new PriceStatistics();
        // 注意: 使用as指定的别名作为key
        stats.setTotal(((Number) map.get("total")).longValue());
        stats.setAvgPrice((Double) map.get("avgPrice"));
        stats.setMaxPrice((Double) map.get("maxPrice"));
        stats.setMinPrice((Double) map.get("minPrice"));

        return stats;
    }

    /**
     * 统计各品牌平均价格
     *
     * 【方式1】QueryWrapper + 字符串聚合函数 + groupBy()
     *
     * @return {品牌名: 平均价格}
     */
    public Map<String, Double> avgPriceByBrand() {
        QueryWrapper<SkuInfo> queryWrapper = new QueryWrapper<>();

        // 【正确用法】QueryWrapper支持字符串聚合函数
        // 生成的SQL: SELECT brand_name, AVG(price) as avgPrice FROM sku_info WHERE status=0 AND deleted=0 GROUP BY brand_name
        queryWrapper.select(
                "brand_name",
                "AVG(price) as avgPrice"
        );
        queryWrapper.eq("status", 0);
        queryWrapper.groupBy("brand_name");

        List<Map<String, Object>> maps = skuInfoMapper.selectMaps(queryWrapper);

        return maps.stream()
                .filter(map -> map.get("brand_name") != null)
                .collect(Collectors.toMap(
                        map -> (String) map.get("brand_name"),
                        map -> (Double) map.get("avgPrice")
                ));
    }

    /**
     * 统计库存分布
     *
     * 【方式1】QueryWrapper + CASE WHEN表达式
     *
     * @return 库存区间统计
     */
    public Map<String, Long> stockDistribution() {
        QueryWrapper<SkuInfo> queryWrapper = new QueryWrapper<>();

        // 【正确用法】QueryWrapper.select传入CASE WHEN表达式
        queryWrapper.select(
                "CASE " +
                "  WHEN num < 10 THEN '低库存' " +
                "  WHEN num < 100 THEN '正常库存' " +
                "  ELSE '充足库存' " +
                "END as stockLevel",
                "COUNT(*) as count"
        );
        queryWrapper.eq("status", 0);
        queryWrapper.groupBy("stockLevel");

        List<Map<String, Object>> maps = skuInfoMapper.selectMaps(queryWrapper);

        return maps.stream()
                .filter(map -> map.get("stockLevel") != null)
                .collect(Collectors.toMap(
                        map -> (String) map.get("stockLevel"),
                        map -> ((Number) map.get("count")).longValue()
                ));
    }

    /**
     * last()方法的正确使用示例
     *
     * last()用于追加SQL片段到查询末尾，常用于LIMIT
     */
    public List<SkuInfo> lastExample() {
        LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();

        // 【正确用法】last追加LIMIT子句
        // 生成SQL: SELECT * FROM sku_info WHERE status=0 AND deleted=0 ORDER BY id DESC LIMIT 10
        queryWrapper.eq(SkuInfo::getStatus, 0)
                .orderByDesc(SkuInfo::getId)
                .last("LIMIT 10");  // 追加LIMIT到SQL末尾

        return skuInfoMapper.selectList(queryWrapper);
    }

    /**
     * 价格统计信息
     */
    @Data
    public static class PriceStatistics {
        private Long total;
        private Double avgPrice;
        private Double maxPrice;
        private Double minPrice;
    }

}
