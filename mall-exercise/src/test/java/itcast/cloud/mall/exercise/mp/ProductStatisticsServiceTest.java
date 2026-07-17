package itcast.cloud.mall.exercise.mp;

import itcast.cloud.mall.exercise.MallExerciseApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/16 21:25
 */
@SpringBootTest(classes = MallExerciseApplication.class)
class ProductStatisticsServiceTest {

    @Autowired
    private ProductStatisticsService statisticsService;

    @Test
    void testCountByBrand() {
        Map<String, Long> result = statisticsService.countByBrand();

        assertNotNull(result);
        System.out.println("各品牌商品数量:");
        result.forEach((brand, count) -> {
            System.out.println(brand + ": " + count);
            assertTrue(count >= 0);
        });
    }

    @Test
    void testCountByCategory() {
        Map<String, Long> result = statisticsService.countByCategory();

        assertNotNull(result);
        System.out.println("各分类商品数量:");
        result.forEach((category, count) -> {
            System.out.println(category + ": " + count);
        });
    }

    @Test
    void testGetPriceStatistics() {
        ProductStatisticsService.PriceStatistics stats =
                statisticsService.getPriceStatistics();

        assertNotNull(stats);
        System.out.println("价格统计:");
        System.out.println("商品总数: " + stats.getTotal());
        System.out.println("平均价格: " + stats.getAvgPrice());
        System.out.println("最高价格: " + stats.getMaxPrice());
        System.out.println("最低价格: " + stats.getMinPrice());

        assertTrue(stats.getTotal() >= 0);
    }

    @Test
    void testAvgPriceByBrand() {
        Map<String, Double> result = statisticsService.avgPriceByBrand();

        assertNotNull(result);
        System.out.println("各品牌平均价格:");
        result.forEach((brand, avgPrice) -> {
            System.out.println(brand + ": " + avgPrice);
        });
    }

    @Test
    void testStockDistribution() {
        Map<String, Long> result = statisticsService.stockDistribution();

        assertNotNull(result);
        System.out.println("库存分布:");
        result.forEach((level, count) -> {
            System.out.println(level + ": " + count);
        });
    }
}
