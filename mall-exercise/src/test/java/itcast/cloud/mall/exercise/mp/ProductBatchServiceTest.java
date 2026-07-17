package itcast.cloud.mall.exercise.mp;

import itcast.cloud.mall.exercise.MallExerciseApplication;
import itcast.cloud.mall.exercise.entity.SkuInfo;
import itcast.cloud.mall.exercise.mapper.SkuInfoMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/16 20:57
 */
@SpringBootTest(classes = MallExerciseApplication.class)
class ProductBatchServiceTest {

    @Autowired
    private ProductBatchService productBatchService;

    @Autowired
    private SkuInfoMapper skuInfoMapper;

    @Test
    void testBatchOnline() {
        // 先下架
        List<Long> skuIds = Arrays.asList(1L, 2L);
        productBatchService.batchOffline(skuIds);

        // 测试上架
        boolean result = productBatchService.batchOnline(skuIds);

        assertTrue(result);

        // 验证状态
        List<SkuInfo> skuList = skuInfoMapper.selectBatchIds(skuIds);
        skuList.forEach(sku -> assertEquals(0, sku.getStatus()));
    }

    @Test
    void testBatchOffline() {
        List<Long> skuIds = Arrays.asList(1L, 2L);

        boolean result = productBatchService.batchOffline(skuIds);

        assertTrue(result);

        // 验证状态
        List<SkuInfo> skuList = skuInfoMapper.selectBatchIds(skuIds);
        skuList.forEach(sku -> assertEquals(1, sku.getStatus()));

        // 恢复上架
        productBatchService.batchOnline(skuIds);
    }

    @Test
    void testBatchUpdatePrice() {
        List<Long> skuIds = Arrays.asList(1L, 2L);
        Double newPrice = 9999.99;

        boolean result = productBatchService.batchUpdatePrice(skuIds, newPrice);

        assertTrue(result);

        // 验证价格
        List<SkuInfo> skuList = skuInfoMapper.selectBatchIds(skuIds);
        skuList.forEach(sku -> assertEquals(newPrice, sku.getPrice()));
    }

    @Test
    void testBatchUpdatePriceAndStock() {
        List<Long> skuIds = Arrays.asList(1L, 2L);
        Double price = 8888.88;
        Integer num = 100;

        boolean result = productBatchService.batchUpdatePriceAndStock(
                skuIds, price, num
        );

        assertTrue(result);

        // 验证价格和库存
        List<SkuInfo> skuList = skuInfoMapper.selectBatchIds(skuIds);
        skuList.forEach(sku -> {
            assertEquals(price, sku.getPrice());
            assertEquals(num, sku.getNum());
        });
    }

    @Test
    void testOfflineByCategory() {
        Long categoryId = 61L;

        boolean result = productBatchService.offlineByCategory(categoryId);

        assertTrue(result);

        // 验证该分类下商品都已下架
        // 实际测试时需要查询验证
    }
}
