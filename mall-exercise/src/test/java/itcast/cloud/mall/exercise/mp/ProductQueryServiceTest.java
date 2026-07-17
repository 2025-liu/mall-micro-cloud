package itcast.cloud.mall.exercise.mp;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.exercise.MallExerciseApplication;
import itcast.cloud.mall.exercise.entity.SkuInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/16 11:23
 */
@SpringBootTest(classes = MallExerciseApplication.class)
class ProductQueryServiceTest {

    @Autowired
    private ProductQueryService productQueryService;

    @Test
    void testQueryProductsWithName() {
        ProductQueryService.ProductQueryDTO dto = new ProductQueryService.ProductQueryDTO();
        dto.setProductName("iPhone");
        dto.setPageNum(1);
        dto.setPageSize(10);

        Page<SkuInfo> result = productQueryService.queryProducts(dto);

        assertNotNull(result);
        System.out.println("总记录数: " + result.getTotal());
        result.getRecords().forEach(sku -> {
            assertTrue(sku.getSkuName().contains("iPhone"));
            System.out.println(sku.getSkuName());
        });
    }

    @Test
    void testQueryProductsWithPriceRange() {
        ProductQueryService.ProductQueryDTO dto = new ProductQueryService.ProductQueryDTO();
        dto.setMinPrice(1000.0);
        dto.setMaxPrice(5000.0);
        dto.setSort("price_asc");
        dto.setPageNum(1);
        dto.setPageSize(10);

        Page<SkuInfo> result = productQueryService.queryProducts(dto);

        assertNotNull(result);
        result.getRecords().forEach(sku -> {
            assertTrue(sku.getPrice() >= 1000.0);
            assertTrue(sku.getPrice() <= 5000.0);
        });
    }

    @Test
    void testQueryProductsWithBrandAndCategory() {
        ProductQueryService.ProductQueryDTO dto = new ProductQueryService.ProductQueryDTO();
        dto.setBrandId(1L);
        dto.setCategoryId(61L);
        dto.setPageNum(1);
        dto.setPageSize(10);

        Page<SkuInfo> result = productQueryService.queryProducts(dto);

        assertNotNull(result);
        result.getRecords().forEach(sku -> {
            assertEquals(1L, sku.getBrandId());
            assertEquals(61L, sku.getCategoryId());
        });
    }
}
