package itcast.cloud.mall.exercise.collection;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/15 20:54
 */
class SkuPriceStatisticsTest {

    @Test
    void testStatisticsPriceRange() {
        List<SkuPriceStatistics.SkuItem> skuList = Arrays.asList(
                new SkuPriceStatistics.SkuItem(1L, "商品1", 500.0, "华为"),
                new SkuPriceStatistics.SkuItem(2L, "商品2", 1500.0, "小米"),
                new SkuPriceStatistics.SkuItem(3L, "商品3", 6000.0, "苹果"),
                new SkuPriceStatistics.SkuItem(4L, "商品4", 800.0, "华为"),
                new SkuPriceStatistics.SkuItem(5L, "商品5", 3000.0, "小米")
        );

        SkuPriceStatistics statistics = new SkuPriceStatistics();
        Map<String, Long> result = statistics.statisticsPriceRange(skuList);

        assertEquals(2L, result.get("0-1000"));  // 500, 800
        assertEquals(2L, result.get("1001-5000")); // 1500, 3000
        assertEquals(1L, result.get("5001-10000")); // 6000
    }

    @Test
    void testStatisticsBrandAvgPrice() {
        List<SkuPriceStatistics.SkuItem> skuList = Arrays.asList(
                new SkuPriceStatistics.SkuItem(1L, "商品1", 1000.0, "华为"),
                new SkuPriceStatistics.SkuItem(2L, "商品2", 2000.0, "华为"),
                new SkuPriceStatistics.SkuItem(3L, "商品3", 6000.0, "苹果")
        );

        SkuPriceStatistics statistics = new SkuPriceStatistics();
        Map<String, Double> result = statistics.statisticsBrandAvgPrice(skuList);

        assertEquals(1500.0, result.get("华为"), 0.01);
        assertEquals(6000.0, result.get("苹果"), 0.01);
    }

    @Test
    void testFindMaxPriceByBrand() {
        List<SkuPriceStatistics.SkuItem> skuList = Arrays.asList(
                new SkuPriceStatistics.SkuItem(1L, "商品1", 1000.0, "华为"),
                new SkuPriceStatistics.SkuItem(2L, "商品2", 3000.0, "华为"),
                new SkuPriceStatistics.SkuItem(3L, "商品3", 6000.0, "苹果")
        );

        SkuPriceStatistics statistics = new SkuPriceStatistics();
        Map<String, SkuPriceStatistics.SkuItem> result =
                statistics.findMaxPriceByBrand(skuList);

        assertEquals("商品2", result.get("华为").getSkuName());
        assertEquals(3000.0, result.get("华为").getPrice());
        assertEquals("商品3", result.get("苹果").getSkuName());
    }
}