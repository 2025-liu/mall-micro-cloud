package itcast.cloud.mall.exercise.mp;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.exercise.MallExerciseApplication;
import itcast.cloud.mall.exercise.entity.SkuInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/17 13:05
 */
@SpringBootTest(classes = MallExerciseApplication.class)
class ProductChainQueryServiceTest {

    @Autowired
    private ProductChainQueryService chainQueryService;

    @Test
    void testChainQuery1() {
        List<SkuInfo> result = chainQueryService.chainQuery1();

        assertNotNull(result);
        System.out.println("查询结果数量: " + result.size());
        result.forEach(sku -> {
            assertTrue(sku.getPrice() >= 1000);
            assertTrue(sku.getSkuName().contains("iPhone"));
            assertEquals(0, sku.getStatus());
        });
    }

    @Test
    void testChainQuery2() {
        Page<SkuInfo> result = chainQueryService.chainQuery2(1, 10);

        assertNotNull(result);
        System.out.println("总记录数: " + result.getTotal());
        System.out.println("当前页数据: " + result.getRecords().size());

        result.getRecords().forEach(sku -> {
            assertNotNull(sku.getId());
            assertNotNull(sku.getSkuName());
            assertNotNull(sku.getPrice());
        });
    }

    @Test
    void testChainQuery3() {
        SkuInfo result = chainQueryService.chainQuery3(1L);

        assertNotNull(result);
        assertEquals(1L, result.getId());
        System.out.println("商品名称: " + result.getSkuName());
    }

    @Test
    void testOptimizedSelect() {
        List<SkuInfo> result = chainQueryService.optimizedSelect();

        assertNotNull(result);
        result.forEach(sku -> {
            assertNotNull(sku.getId());
            assertNotNull(sku.getSkuName());
        });
    }

    @Test
    void testQueryWithIndex() {
        List<SkuInfo> result = chainQueryService.queryWithIndex(61L, 1L);

        assertNotNull(result);
        result.forEach(sku -> {
            assertEquals(61L, sku.getCategoryId());
            assertEquals(1L, sku.getBrandId());
        });
    }

    @Test
    void testDeepPaginationOptimized() {
        // 第一页
        List<SkuInfo> page1 = chainQueryService.deepPaginationOptimized(null, 10);
        assertEquals(10, page1.size());

        // 第二页(使用第一页最后一条记录的ID)
        Long lastId = page1.get(page1.size() - 1).getId();
        List<SkuInfo> page2 = chainQueryService.deepPaginationOptimized(lastId, 10);
        assertEquals(10, page2.size());

        // 验证第二页ID都小于第一页最后ID
        page2.forEach(sku -> assertTrue(sku.getId() < lastId));
    }

    @Test
    void testBatchQueryOptimized() {
        List<Long> spuIds = Arrays.asList(1L, 2L, 3L);
        List<SkuInfo> result = chainQueryService.batchQueryOptimized(spuIds);

        assertNotNull(result);
        result.forEach(sku -> {
            assertTrue(spuIds.contains(sku.getSpuId()));
        });
    }

    @Test
    void testExcludeLargeField() {
        List<SkuInfo> result = chainQueryService.excludeLargeField();

        assertNotNull(result);
        System.out.println("查询结果数量: " + result.size());
    }

    @Test
    void testCountOptimized() {
        Long count = chainQueryService.countOptimized();

        assertNotNull(count);
        System.out.println("上架商品总数: " + count);
        assertTrue(count >= 0);
    }
}
