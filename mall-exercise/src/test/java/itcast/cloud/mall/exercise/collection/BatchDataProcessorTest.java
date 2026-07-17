package itcast.cloud.mall.exercise.collection;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/15 21:33
 */
class BatchDataProcessorTest {

    @Test
    void testPartitionByPrice() {
        List<BatchDataProcessor.SkuData> skuList = Arrays.asList(
                createSku(1L, "商品1", 800.0, "华为"),
                createSku(2L, "商品2", 6000.0, "小米"),
                createSku(3L, "商品3", 3000.0, "华为")
        );

        BatchDataProcessor processor = new BatchDataProcessor();
        Map<Boolean, List<BatchDataProcessor.SkuData>> result =
                processor.partitionByPrice(skuList, 1000.0);

        assertEquals(1, result.get(true).size());  // > 1000
        assertEquals(2, result.get(false).size()); // <= 1000
    }

    @Test
    void testGroupByBrandWithStats() {
        List<BatchDataProcessor.SkuData> skuList = Arrays.asList(
                createSku(1L, "商品1", 1000.0, "华为"),
                createSku(2L, "商品2", 2000.0, "华为"),
                createSku(3L, "商品3", 6000.0, "苹果")
        );

        BatchDataProcessor processor = new BatchDataProcessor();
        Map<String, BatchDataProcessor.BrandStatistics> result =
                processor.groupByBrandWithStats(skuList);

        assertEquals(2, result.size());

        BatchDataProcessor.BrandStatistics huaweiStats = result.get("华为");
        assertEquals(2, huaweiStats.getCount());
        assertEquals(3000.0, huaweiStats.getTotalPrice());
        assertEquals(1500.0, huaweiStats.getAvgPrice());
    }

    @Test
    void testParallelProcess() {
        List<BatchDataProcessor.SkuData> skuList = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            skuList.add(createSku((long) i, "商品" + i, 1000.0, "品牌"));
        }

        BatchDataProcessor processor = new BatchDataProcessor();
        AtomicInteger processedCount = new AtomicInteger(0);

        BatchDataProcessor.ProcessResult result =
                processor.parallelProcess(skuList, sku -> {
                    processedCount.incrementAndGet();
                });

        assertEquals(100, result.getSuccessCount());
        assertEquals(0, result.getFailCount());
    }

    @Test
    void testMultiLevelGrouping() {
        List<BatchDataProcessor.SkuData> skuList = Arrays.asList(
                createSku(1L, "商品1", 500.0, "华为"),   // 低价
                createSku(2L, "商品2", 3000.0, "华为"),  // 中价
                createSku(3L, "商品3", 6000.0, "小米")   // 高价
        );

        BatchDataProcessor processor = new BatchDataProcessor();
        Map<String, Map<String, List<BatchDataProcessor.SkuData>>> result =
                processor.multiLevelGrouping(skuList);

        assertEquals(2, result.size());
        assertEquals(2, result.get("华为").size()); // 低价和中价
        assertEquals(1, result.get("小米").size()); // 高价
    }

    private BatchDataProcessor.SkuData createSku(
            Long id, String name, Double price, String brand) {
        return new BatchDataProcessor.SkuData(id, name, price, brand);
    }
}