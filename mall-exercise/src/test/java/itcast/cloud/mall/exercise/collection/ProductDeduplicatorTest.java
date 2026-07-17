package itcast.cloud.mall.exercise.collection;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/15 21:15
 */
class ProductDeduplicatorTest {
    @Test
    void testDeduplicate() {
        List<ProductDeduplicator.SkuProduct> skuList = Arrays.asList(
                createSku(1L, "华为", 5000.0, "4G"),
                createSku(1L, "华为", 5000.0, "5G"),  // 重复ID
                createSku(2L, "小米", 3000.0, "4G")
        );

        ProductDeduplicator deduplicator = new ProductDeduplicator();
        List<ProductDeduplicator.SkuProduct> result = deduplicator.deduplicate(skuList);

        assertEquals(2, result.size());
        assertEquals(1, result.get(0).getTags().size()); // 保留第一个,只有4G
    }

    @Test
    void testMergeAndDeduplicate() {
        List<ProductDeduplicator.SkuProduct> skuList = Arrays.asList(
                createSku(1L, "华为", 5000.0, "4G"),
                createSku(1L, "华为", 5000.0, "5G"),  // 重复ID,标签不同
                createSku(2L, "小米", 3000.0, "4G")
        );

        ProductDeduplicator deduplicator = new ProductDeduplicator();
        List<ProductDeduplicator.SkuProduct> result =
                deduplicator.mergeAndDeduplicate(skuList);

        assertEquals(2, result.size());

        // 验证ID=1的商品标签已合并
        ProductDeduplicator.SkuProduct huawei = result.stream()
                .filter(sku -> sku.getId().equals(1L))
                .findFirst()
                .orElse(null);

        assertNotNull(huawei);
        assertEquals(2, huawei.getTags().size());
        assertTrue(huawei.getTags().contains("4G"));
        assertTrue(huawei.getTags().contains("5G"));
    }

    @Test
    void testMergeMultipleSources() {
        List<ProductDeduplicator.SkuProduct> source1 = Arrays.asList(
                createSku(1L, "华为", 5000.0, "4G")
        );

        List<ProductDeduplicator.SkuProduct> source2 = Arrays.asList(
                createSku(1L, "华为", 4800.0, "5G"),  // 价格更低
                createSku(2L, "小米", 3000.0, "4G")
        );

        ProductDeduplicator deduplicator = new ProductDeduplicator();
        List<ProductDeduplicator.SkuProduct> result =
                deduplicator.mergeMultipleSources(source1, source2);

        assertEquals(2, result.size());

        // 验证ID=1的商品:标签合并,价格取低
        ProductDeduplicator.SkuProduct huawei = result.stream()
                .filter(sku -> sku.getId().equals(1L))
                .findFirst()
                .orElse(null);

        assertNotNull(huawei);
        assertEquals(4800.0, huawei.getPrice(), "应该取较低价格");
        assertEquals(2, huawei.getTags().size(), "标签应该合并");
    }

    private ProductDeduplicator.SkuProduct createSku(
            Long id, String name, Double price, String... tags) {
        return new ProductDeduplicator.SkuProduct(
                id, name, price, new HashSet<>(Arrays.asList(tags))
        );
    }
}