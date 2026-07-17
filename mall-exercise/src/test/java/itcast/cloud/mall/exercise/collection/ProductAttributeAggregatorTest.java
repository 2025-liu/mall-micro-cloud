package itcast.cloud.mall.exercise.collection;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/15 20:34
 */
class ProductAttributeAggregatorTest {


    @Test
    void testAggregateAttributes() {
        List<ProductAttributeAggregator.SaleAttributeValue> values = Arrays.asList(
                new ProductAttributeAggregator.SaleAttributeValue(
                        1L, 100L, 10L, "颜色", "陶瓷黑"),
                new ProductAttributeAggregator.SaleAttributeValue(
                        2L, 100L, 10L, "颜色", "透明版"),
                new ProductAttributeAggregator.SaleAttributeValue(
                        3L, 100L, 11L, "容量", "8GB+128GB"),
                new ProductAttributeAggregator.SaleAttributeValue(
                        4L, 100L, 11L, "容量", "12GB+256GB")
        );

        ProductAttributeAggregator aggregator = new ProductAttributeAggregator();
        Map<String, List<String>> result = aggregator.aggregateAttributes(values);

        assertEquals(2, result.size());
        assertTrue(result.containsKey("颜色"));
        assertTrue(result.containsKey("容量"));

        List<String> colors = result.get("颜色");
        assertEquals(2, colors.size());
        assertTrue(colors.contains("陶瓷黑"));
        assertTrue(colors.contains("透明版"));
    }

    @Test
    void testAggregateAttributesWithSet() {
        List<ProductAttributeAggregator.SaleAttributeValue> values = Arrays.asList(
                new ProductAttributeAggregator.SaleAttributeValue(
                        1L, 100L, 10L, "颜色", "黑色"),
                new ProductAttributeAggregator.SaleAttributeValue(
                        2L, 100L, 10L, "颜色", "黑色"), // 重复值
                new ProductAttributeAggregator.SaleAttributeValue(
                        3L, 100L, 10L, "颜色", "白色")
        );

        ProductAttributeAggregator aggregator = new ProductAttributeAggregator();
        Map<String, Set<String>> result = aggregator.aggregateAttributesWithSet(values);

        assertEquals(1, result.size());
        Set<String> colors = result.get("颜色");
        assertEquals(2, colors.size(), "应该去重,只有2个颜色");
        assertTrue(colors.contains("黑色"));
        assertTrue(colors.contains("白色"));
    }
}