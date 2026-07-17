package itcast.cloud.mall.exercise.collection;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.*;
import java.util.stream.Collectors;

/**
 *
 * 商品去重合并器
 * 练习重点: toMap合并函数 + 集合合并
 * @author Yjson
 * @date 2026/6/15 21:01
 */
public class ProductDeduplicator {

    /**
     * 简单去重: 根据ID去重,保留第一个
     * @param skuList 商品列表
     * @return 去重后的列表
     */
    public List<SkuProduct> deduplicate(List<SkuProduct> skuList) {
        if(skuList == null || skuList.isEmpty()){
            return new ArrayList<>();
        }

        // 【基础方法】使用TreeMap保持顺序,按ID去重
        return skuList.stream()
                .collect(Collectors.toMap(
                        SkuProduct::getId,  // 键：ID
                        sku -> sku,         // 值：商品本身
                        (existing,replacement) -> existing, // 保留第一个
                        LinkedHashMap::new      // 保持插入顺序
                ))
                .values()
                .stream()
                .collect(Collectors.toList());
    }

    /**
     * 合并去重: 相同ID的商品合并标签
     * @param skuList 商品列表
     * @return 合并后的列表
     */
    public List<SkuProduct> mergeAndDeduplicate(List<SkuProduct> skuList) {
        if (skuList == null || skuList.isEmpty()) {
            return new ArrayList<>();
        }

        // 【核心操作】自定义合并函数
        return skuList.stream()
                .collect(Collectors.toMap(
                        SkuProduct::getId,
                        sku -> new SkuProduct(
                                sku.getId(),
                                sku.getSkuName(),
                                sku.getPrice(),
                                new HashSet<>(sku.getTags()) // 复制标签集合
                        ),
                        (existing,replacement) ->{
                            // 合并策略：合并标签
                            existing.getTags().addAll(replacement.getTags());
                            return existing;
                        },
                        LinkedHashMap::new
                ))
                .values()
                .stream()
                .collect(Collectors.toList());
    }



    /**
     * 多数据源合并
     * @param sources 多个数据源
     * @return 合并后的列表
     */
    @SafeVarargs
    public final List<SkuProduct> mergeMultipleSources(List<SkuProduct>... sources) {
        if (sources == null || sources.length == 0) {
            return new ArrayList<>();
        }

        // 【高级操作】合并多个数据流
        return Arrays.stream(sources)
                .flatMap(List::stream) // 扁平化所有列表
                .collect(Collectors.toMap(
                        SkuProduct::getId,
                        sku -> new SkuProduct(
                                sku.getId(),
                                sku.getSkuName(),
                                sku.getPrice(),
                                new HashSet<>(sku.getTags())
                        ),
                        (existing,replacement) ->{
                            existing.getTags().addAll(replacement.getTags());
                            // 如果价格不同，取较低价格
                            if(replacement.getPrice() < existing.getPrice()){
                                existing.setPrice(replacement.getPrice());
                            }
                            return existing;
                        },
                        LinkedHashMap::new
                ))
                .values()
                .stream()
                .collect(Collectors.toList());
    }

        /**
         * SKU商品
         */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SkuProduct {
        private Long id;
        private String skuName;
        private Double price;
        private Set<String> tags = new HashSet<>();
    }
}
