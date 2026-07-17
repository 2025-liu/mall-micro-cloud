package itcast.cloud.mall.services.product.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.services.product.ProductServiceApplication;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import itcast.cloud.mall.services.product.service.ISkuInfoService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SkuInfo Service 测试类 - 演示 MyBatis-Plus 各种查询用法
 * @author Yjson
 * @date 2026/6/12 17:25
 */
@SpringBootTest(classes = ProductServiceApplication.class)
class SkuInfoServiceImplTest {

    @Autowired
    private ISkuInfoService skuInfoService;

    // ==================== 基础CRUD测试 ====================

    @Test
    @DisplayName("查询所有商品")
    public void testListAll() {
        List<SkuInfo> list = skuInfoService.list();
        assertNotNull(list);
        System.out.println("商品总数: " + list.size());
        list.forEach(System.out::println);
    }

    @Test
    @DisplayName("根据ID查询商品")
    public void testGetById() {
        Long id = 1L;
        SkuInfo skuInfo = skuInfoService.getById(id);

        assertNotNull(skuInfo, "商品不能为空");
        assertEquals(id, skuInfo.getId());
        System.out.println(skuInfo);
    }

    @Test
    @DisplayName("根据ID批量查询")
    public void testListByIds() {
        List<Long> ids = List.of(1L, 2L, 3L);
        List<SkuInfo> list = skuInfoService.listByIds(ids);

        assertEquals(3, list.size());
        list.forEach(System.out::println);
    }

    @Test
    @DisplayName("统计商品总数")
    public void testCount() {
        long count = skuInfoService.count();
        System.out.println("商品总数: " + count);
        assertTrue(count >= 0);
    }

    // ==================== select() 字段选择测试 ====================

    @Test
    @DisplayName("select()-指定查询字段")
    public void testSelectSpecificFields() {
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.select(SkuInfo::getId, SkuInfo::getSkuName, SkuInfo::getPrice);

        List<SkuInfo> list = skuInfoService.list(query);
        assertNotNull(list);
        list.forEach(sku -> {
            assertNotNull(sku.getId());
            assertNotNull(sku.getSkuName());
            System.out.println("ID: " + sku.getId() + ", 名称: " + sku.getSkuName() + ", 价格: " + sku.getPrice());
        });
    }

    @Test
    @DisplayName("select()-查询多个字段")
    public void testSelectMultipleFields() {
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.select(
            SkuInfo::getId,
            SkuInfo::getSkuName,
            SkuInfo::getPrice,
            SkuInfo::getBrandName,
            SkuInfo::getCategoryName
        );
        query.eq(SkuInfo::getId, 1L);

        List<SkuInfo> list = skuInfoService.list(query);
        list.forEach(System.out::println);
    }

    @Test
    @DisplayName("select()-排除某些字段")
    public void testSelectExcludeFields() {
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.select(SkuInfo.class, field -> {
            String columnName = field.getColumn();
            return !"images".equals(columnName) && !"sku_attribute".equals(columnName);
        });

        List<SkuInfo> list = skuInfoService.list(query);
        System.out.println("查询结果数量: " + list.size());
        list.forEach(System.out::println);
    }

    // ==================== 条件查询测试 ====================

    @Test
    @DisplayName("条件查询-按品牌查询")
    public void testQueryByBrand() {
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.eq(SkuInfo::getBrandName, "Apple");

        List<SkuInfo> list = skuInfoService.list(query);
        System.out.println("Apple品牌商品数量: " + list.size());
        list.forEach(sku -> {
            assertEquals("Apple", sku.getBrandName());
            System.out.println(sku.getSkuName());
        });
    }

    @Test
    @DisplayName("条件查询-按分类查询")
    public void testQueryByCategory() {
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.eq(SkuInfo::getCategoryId, 61);

        List<SkuInfo> list = skuInfoService.list(query);
        System.out.println("该分类商品数量: " + list.size());
        list.forEach(System.out::println);
    }

    @Test
    @DisplayName("条件查询-价格区间查询")
    public void testQueryByPriceRange() {
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.between(SkuInfo::getPrice, 1000, 5000);

        List<SkuInfo> list = skuInfoService.list(query);
        System.out.println("价格区间1000-5000的商品数量: " + list.size());
        list.forEach(sku -> {
            assertTrue(sku.getPrice() >= 1000 && sku.getPrice() <= 5000);
            System.out.println(sku.getSkuName() + " - " + sku.getPrice());
        });
    }

    @Test
    @DisplayName("条件查询-多条件组合")
    public void testQueryWithMultipleConditions() {
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.eq(SkuInfo::getStatus, 0)
             .gt(SkuInfo::getPrice, 1000)
             .orderByDesc(SkuInfo::getPrice);

        List<SkuInfo> list = skuInfoService.list(query);
        System.out.println("符合条件商品数量: " + list.size());
        list.forEach(System.out::println);
    }

    @Test
    @DisplayName("条件查询-模糊查询")
    public void testQueryByLike() {
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.like(SkuInfo::getSkuName, "iPhone");

        List<SkuInfo> list = skuInfoService.list(query);
        System.out.println("包含'iPhone'的商品数量: " + list.size());
        list.forEach(sku -> {
            assertTrue(sku.getSkuName().contains("iPhone"));
            System.out.println(sku.getSkuName());
        });
    }

    // ==================== 排序测试 ====================

    @Test
    @DisplayName("排序-按价格升序")
    public void testOrderByPriceAsc() {
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.orderByAsc(SkuInfo::getPrice);

        List<SkuInfo> list = skuInfoService.list(query);
        System.out.println("按价格升序:");
        list.forEach(sku -> System.out.println(sku.getSkuName() + " - " + sku.getPrice()));
    }

    @Test
    @DisplayName("排序-按价格降序")
    public void testOrderByPriceDesc() {
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.orderByDesc(SkuInfo::getPrice);

        List<SkuInfo> list = skuInfoService.list(query);
        System.out.println("按价格降序:");
        list.forEach(sku -> System.out.println(sku.getSkuName() + " - " + sku.getPrice()));
    }

    @Test
    @DisplayName("排序-多字段排序")
    public void testOrderByMultiple() {
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.orderByDesc(SkuInfo::getPrice)
             .orderByAsc(SkuInfo::getId);

        List<SkuInfo> list = skuInfoService.list(query);
        System.out.println("先按价格降序，再按ID升序:");
        list.forEach(System.out::println);
    }

    // ==================== 分页查询测试 ====================

    @Test
    @DisplayName("分页查询-基础分页")
    public void testPage() {
        Page<SkuInfo> page = new Page<>(1, 3);
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.orderByDesc(SkuInfo::getId);

        Page<SkuInfo> result = skuInfoService.page(page, query);

        System.out.println("总记录数: " + result.getTotal());
        System.out.println("总页数: " + result.getPages());
        System.out.println("当前页: " + result.getCurrent());
        System.out.println("每页大小: " + result.getSize());
        System.out.println("当前页数据:");
        result.getRecords().forEach(System.out::println);
    }

    @Test
    @DisplayName("分页查询-带条件分页")
    public void testPageWithCondition() {
        Page<SkuInfo> page = new Page<>(1, 5);
        LambdaQueryChainWrapper<SkuInfo> query = new LambdaQueryChainWrapper<>(skuInfoService.getBaseMapper());

        Page<SkuInfo> result = query
                .eq(SkuInfo::getCategoryId, 61)
                .ge(SkuInfo::getPrice, 1000)
                .select(SkuInfo::getId, SkuInfo::getSkuName, SkuInfo::getPrice)
                .page(page);

        System.out.println("符合条件的总记录数: " + result.getTotal());
        result.getRecords().forEach(System.out::println);
    }

    @Test
    @DisplayName("分页查询-第二页")
    public void testPageSecond() {
        Page<SkuInfo> page = new Page<>(2, 3);
        Page<SkuInfo> result = skuInfoService.page(page);

        assertEquals(2, result.getCurrent());
        System.out.println("第二页数据:");
        result.getRecords().forEach(System.out::println);
    }

    // ==================== 聚合查询测试 ====================

    @Test
    @DisplayName("聚合查询-按品牌分组统计")
    public void testGroupByBrand() {
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.select(SkuInfo::getBrandName)
             .groupBy(SkuInfo::getBrandName);

        List<Map<String, Object>> list = skuInfoService.listMaps(query);
        System.out.println("品牌数量: " + list.size());
        list.forEach(map -> System.out.println("品牌: " + map.get("brand_name")));
    }

    @Test
    @DisplayName("聚合查询-统计各品牌商品数量")
    public void testCountByBrand() {
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.select(SkuInfo::getBrandName)
             .select(Boolean.parseBoolean("COUNT(*) as total"))
             .groupBy(SkuInfo::getBrandName);

        List<Map<String, Object>> list = skuInfoService.listMaps(query);
        list.forEach(map -> {
            System.out.println("品牌: " + map.get("brand_name") + ", 数量: " + map.get("total"));
        });
    }

    // ==================== 更新测试 ====================

    @Test
    @DisplayName("更新-修改商品价格")
    public void testUpdatePrice() {
        // 先查询
        SkuInfo skuInfo = skuInfoService.getById(1L);
        if (skuInfo != null) {
            Double oldPrice = skuInfo.getPrice();
            Double newPrice = oldPrice + 100;

            // 更新
            skuInfo.setPrice(newPrice);
            boolean success = skuInfoService.updateById(skuInfo);

            assertTrue(success);
            System.out.println("价格从 " + oldPrice + " 更新为 " + newPrice);

            // 恢复原价格
            skuInfo.setPrice(oldPrice);
            skuInfoService.updateById(skuInfo);
        }
    }

    @Test
    @DisplayName("更新-使用UpdateWrapper更新")
    public void testUpdateByWrapper() {
        LambdaUpdateWrapper<SkuInfo> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(SkuInfo::getId, 1L)
                     .set(SkuInfo::getNum, 100);

        boolean success = skuInfoService.update(updateWrapper);
        System.out.println("更新结果: " + success);
    }

    // ==================== 删除测试 ====================

    @Test
    @DisplayName("逻辑删除-根据ID删除")
    public void testRemoveById() {
        // 注意：如果配置了逻辑删除，这里是逻辑删除
        boolean success = skuInfoService.removeById(100L);
        System.out.println("删除结果: " + success);
    }
}
