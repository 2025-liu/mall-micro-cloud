package itcast.cloud.mall.exercise.collection;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 *
 * 批量数据处理工具
 * 练习重点: 分区处理 + 并行流 + 批量操作
 * @author Yjson
 * @date 2026/6/15 21:17
 */
public class BatchDataProcessor {

    private static final int BATCH_SIZE = 500; // 批处理大小

    /**
     * 按价格分区商品
     * @param skuList 商品列表
     * @param threshold 价格阈值
     * @return {true: 高价商品, false: 低价商品}
     */
    public Map<Boolean, List<SkuData>> partitionByPrice(
            List<SkuData> skuList, Double threshold) {

        if (skuList == null || skuList.isEmpty()){
            return new HashMap<>();
        }

        // 【核心操作】按条件分区
        return skuList.stream()
                .collect(Collectors.partitioningBy(
                        sku -> sku.getPrice() > threshold
                ));
    }

    /**
     * 按品牌分组并统计数量和总价
     * @param skuList 商品列表
     * @return 品牌统计信息
     */
    public Map<String, BrandStatistics> groupByBrandWithStats(List<SkuData> skuList) {
        if (skuList == null || skuList.isEmpty()){
            return new HashMap<>();
        }

        // 【高级操作】分组 + 自定义统计
        return skuList.stream()
                .collect(Collectors.groupingBy(
                        SkuData::getBrandName,
                        Collectors.collectingAndThen(
                                Collectors.toList(),
                                list -> {
                                    BrandStatistics stats = new BrandStatistics();
                                    stats.setBrandName(list.get(0).getBrandName());
                                    stats.setCount(list.size());
                                    stats.setTotalPrice(
                                            list.stream()
                                                    .mapToDouble(SkuData::getPrice)
                                                    .sum()
                                    );
                                    stats.setAvgPrice(
                                            stats.getTotalPrice() / stats.getCount()
                                    );
                                    return stats;
                                }
                        )
                ));
    }

    /**
     * 批量处理商品(分批执行)
     * @param skuList 商品列表
     * @param processor 处理器
     * @param <T> 处理结果类型
     * @return 处理结果列表
     */
    public <T> List<T> processInBatch(
            List<SkuData> skuList,
            Function<List<SkuData>, List<T>> processor) {

        if (skuList == null || skuList.isEmpty()) {
            return new ArrayList<>();
        }

        List<T> results = new ArrayList<>();

        // 【批量处理】分批执行,避免内存溢出
        for (int i = 0; i < skuList.size(); i += BATCH_SIZE) {
            int end = Math.min(i + BATCH_SIZE, skuList.size());
            List<SkuData> batch = skuList.subList(i, end);

            List<T> batchResult = processor.apply(batch);
            results.addAll(batchResult);
        }

        return results;
    }

    /**
     * 并行批量处理
     * @param skuList 商品列表
     * @param processor 处理器
     * @return 处理结果
     */
    public ProcessResult parallelProcess(
            List<SkuData> skuList,
            Consumer<SkuData> processor) {

        if (skuList == null || skuList.isEmpty()) {
            return new ProcessResult(0, 0);
        }

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        // 【并行处理】使用并行流提高处理效率
        skuList.parallelStream()
                .forEach(sku -> {
                    try {
                        processor.accept(sku);
                        successCount.incrementAndGet();
                    } catch (Exception e) {
                        failCount.incrementAndGet();
                    }
                });

        return new ProcessResult(successCount.get(), failCount.get());
    }

    /**
     * 多级分组: 先按品牌,再按价格区间
     * @param skuList 商品列表
     * @return {品牌: {价格区间: [商品列表]}}
     */
    public Map<String, Map<String, List<SkuData>>> multiLevelGrouping(
            List<SkuData> skuList) {

        if (skuList == null || skuList.isEmpty()) {
            return new HashMap<>();
        }

        // 【多级分组】groupingBy嵌套
        return skuList.stream()
                .collect(Collectors.groupingBy(
                        SkuData::getBrandName,
                        Collectors.groupingBy(this::getPriceRange)
                ));
    }

    private String getPriceRange(SkuData sku) {
        Double price = sku.getPrice();
        if (price < 1000) return "低价";
        if (price < 5000) return "中价";
        return "高价";
    }


    /**
         * SKU数据
         */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SkuData {
        private Long id;
        private String skuName;
        private Double price;
        private String brandName;
    }

    /**
     * 品牌统计信息
     */
    @Data
    public static class BrandStatistics {
        private String brandName;
        private Integer count;
        private Double totalPrice;
        private Double avgPrice;
    }

    /**
     * 处理结果
     */
    @Data
    @AllArgsConstructor
    public static class ProcessResult {
        private Integer successCount;
        private Integer failCount;
    }
}
