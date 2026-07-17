package itcast.cloud.mall.exercise.collection;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.*;
import java.util.stream.Collectors;

/**
 *
 * SKU价格区间统计器
 * 练习重点: 自定义分组函数 + 计数统计
 * @author Yjson
 * @date 2026/6/15 20:40
 */
public class SkuPriceStatistics {

    /**
     * 价格区间定义
     */
     private static final List<PriceRange> PRICE_RANGES = Arrays.asList(
            new PriceRange("0-1000", 0D, 1000D),
            new PriceRange("1001-5000", 1001D, 5000D),
            new PriceRange("5001-10000", 5001D, 10000D),
            new PriceRange("10001以上", 10001D, Double.MAX_VALUE)
    );

    /**
     * 统计SKU价格区间分布
     * @param skuList SKU列表
     * @return {价格区间: 数量}
     */
    public Map<String, Long> statisticsPriceRange(List<SkuItem> skuList) {
        if(skuList == null || skuList.isEmpty()){
            return new LinkedHashMap<>();
        }

        // 【核心操作】按价格区间分组并计数
        return skuList.stream().collect(
                Collectors.groupingBy(
                        this::getPriceRange,      // 自定义分组函数
                        LinkedHashMap::new,       // 保持插入顺序
                        Collectors.counting()       // 计数
                ));
    }

    /**
     * 获取价格所属区间
     * @param sku SKU商品
     * @return 区间名称
     */
    private String getPriceRange(SkuItem sku) {
        Double price = sku.getPrice();
        if(price == null){
            return "未知";
        }

        return PRICE_RANGES.stream()
                .filter(range -> price >= range.getMin()
                            && price <= range.getMax())
                .findFirst()
                .map(PriceRange::getName)
                .orElse("其他");
    }

    /**
     * 统计各品牌的平均价格
     * @param skuList SKU列表
     * @return {品牌名: 平均价格}
     */
    public Map<String, Double> statisticsBrandAvgPrice(List<SkuItem> skuList) {
        if(skuList == null || skuList.isEmpty()){
            return new HashMap<>();
        }

        // 【进阶操作】分组求平均值
        return skuList.stream()
                .filter(sku -> sku.getPrice() != null)
                .collect(Collectors.groupingBy(
                        SkuItem::getBrandName,
                        Collectors.averagingDouble(SkuItem::getPrice)
                ));
    }

    /**
     * 找出每个品牌最贵的商品
     * @param skuList SKU列表
     * @return {品牌名: 最贵商品}
     */
    public Map<String, SkuItem> findMaxPriceByBrand(List<SkuItem> skuList) {
        if (skuList == null || skuList.isEmpty()) {
            return new HashMap<>();
        }

        // 【高级操作】分组后取最大值
        return skuList.stream()
                .collect(Collectors.toMap(
                        SkuItem::getBrandName, // 键:品牌名
                        sku -> sku,              // 值:SKU本身
                        (existing,replacement) ->
                                existing.getPrice()>replacement.getPrice()
                                        ?existing
                                        :replacement
                ));
    }

    /**
     * 价格区间
     */
    @Data
    @AllArgsConstructor
    private static class PriceRange {
        private String name;
        private Double min;
        private Double max;
    }

    /**
     * SKU商品项
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SkuItem {
        private Long id;
        private String skuName;
        private Double price;
        private String brandName;
    }
}
