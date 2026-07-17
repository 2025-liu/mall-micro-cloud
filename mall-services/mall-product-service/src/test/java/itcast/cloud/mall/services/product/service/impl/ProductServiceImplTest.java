package itcast.cloud.mall.services.product.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import itcast.cloud.mall.api.product.dto.ProductDTO;
import itcast.cloud.mall.api.product.dto.ProductDetailDTO;
import itcast.cloud.mall.api.product.dto.ProductQueryDTO;
import itcast.cloud.mall.services.product.ProductServiceApplication;
import itcast.cloud.mall.services.product.service.IProductService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 商品服务测试类
 * @author Yjson
 * @date 2026/6/15 16:24
 */
@SpringBootTest(classes = ProductServiceApplication.class)
class ProductServiceImplTest {

    @Autowired
    private IProductService productService;

    @Test
    @DisplayName("分页查询-基础查询")
    public void testPageBasic() {
        ProductQueryDTO queryDTO = new ProductQueryDTO();
        queryDTO.setPageNum(1L);
        queryDTO.setPageSize(3L);

        IPage<ProductDTO> page = productService.page(queryDTO);

        assertNotNull(page, "分页结果不能为空");
        System.out.println("总记录数: " + page.getTotal());
        System.out.println("总页数: " + page.getPages());
        System.out.println("当前页: " + page.getCurrent());
        System.out.println("每页大小: " + page.getSize());
        page.getRecords().forEach(System.out::println);
    }

    @Test
    @DisplayName("分页查询-按一级分类查询")
    public void testPageByFirstCategory() {
        ProductQueryDTO queryDTO = new ProductQueryDTO();
        queryDTO.setPageNum(1L);
        queryDTO.setPageSize(10L);
        queryDTO.setFirstCategoryId(2L);

        IPage<ProductDTO> page = productService.page(queryDTO);

        assertNotNull(page);
        System.out.println("一级分类下的商品数量: " + page.getTotal());
        page.getRecords().forEach(p -> System.out.println(p.getSkuName()));
    }

    @Test
    @DisplayName("分页查询-按价格区间查询")
    public void testPageByPriceRange() {
        ProductQueryDTO queryDTO = new ProductQueryDTO();
        queryDTO.setPageNum(1L);
        queryDTO.setPageSize(5L);
        queryDTO.setMinPrice(1000.0);
        queryDTO.setMaxPrice(5000.0);

        IPage<ProductDTO> page = productService.page(queryDTO);

        assertNotNull(page);
        System.out.println("价格区间内的商品数量: " + page.getTotal());
        page.getRecords().forEach(p -> {
            System.out.println(p.getSkuName() + " - 价格: " + p.getPrice());
            assertTrue(p.getPrice() >= 1000 && p.getPrice() <= 5000);
        });
    }

    @Test
    @DisplayName("分页查询-按品牌查询")
    public void testPageByBrand() {
        ProductQueryDTO queryDTO = new ProductQueryDTO();
        queryDTO.setPageNum(1L);
        queryDTO.setPageSize(10L);
        queryDTO.setBrandId(1L);

        IPage<ProductDTO> page = productService.page(queryDTO);

        assertNotNull(page);
        System.out.println("该品牌商品数量: " + page.getTotal());
        page.getRecords().forEach(System.out::println);
    }

    @Test
    @DisplayName("分页查询-按商品名称模糊查询")
    public void testPageByName() {
        ProductQueryDTO queryDTO = new ProductQueryDTO();
        queryDTO.setPageNum(1L);
        queryDTO.setPageSize(10L);
        queryDTO.setProductName("手机");

        IPage<ProductDTO> page = productService.page(queryDTO);

        assertNotNull(page);
        System.out.println("包含'手机'的商品数量: " + page.getTotal());
        page.getRecords().forEach(p -> {
            System.out.println(p.getSkuName());
            assertTrue(p.getSkuName().contains("手机"));
        });
    }

    @Test
    @DisplayName("分页查询-组合条件查询")
    public void testPageWithMultipleConditions() {
        ProductQueryDTO queryDTO = new ProductQueryDTO();
        queryDTO.setPageNum(1L);
        queryDTO.setPageSize(3L);
        queryDTO.setFirstCategoryId(2L);
        queryDTO.setMinPrice(1000.0);
        queryDTO.setMaxPrice(5000.0);

        IPage<ProductDTO> page = productService.page(queryDTO);

        assertNotNull(page);
        System.out.println("组合条件查询结果数量: " + page.getTotal());
        page.getRecords().forEach(System.out::println);
    }

    @Test
    @DisplayName("分页查询-第二页数据")
    public void testPageSecondPage() {
        ProductQueryDTO queryDTO = new ProductQueryDTO();
        queryDTO.setPageNum(2L);
        queryDTO.setPageSize(3L);

        IPage<ProductDTO> page = productService.page(queryDTO);

        assertNotNull(page);
        assertEquals(2L, page.getCurrent());
        System.out.println("第二页数据:");
        page.getRecords().forEach(System.out::println);
    }

    @Test
    @DisplayName("获取商品详情")
    public void testGetBySpuId() {
        Long spuId = 1L;
        ProductDetailDTO detail = productService.getBySpuId(spuId);

        assertNotNull(detail, "商品详情不能为空");
        System.out.println("商品名称: " + detail.getSpuName());
        System.out.println("商品描述: " + detail.getAttrMap());
        System.out.println("SKU数量: " + detail.getProductDTOs().size());
    }

    @Test
    @DisplayName("获取商品详情-不存在的商品")
    public void testGetBySpuIdNotFound() {
        Long spuId = 99999L;
        ProductDetailDTO detail = productService.getBySpuId(spuId);

        // 根据业务逻辑，可能返回null或抛出异常
        System.out.println("不存在的商品查询结果: " + detail);
    }
}
