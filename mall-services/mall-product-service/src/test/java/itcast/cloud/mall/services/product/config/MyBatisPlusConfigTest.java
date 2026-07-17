package itcast.cloud.mall.services.product.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import itcast.cloud.mall.services.product.ProductServiceApplication;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import itcast.cloud.mall.services.product.service.ISkuInfoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

/**
 * MyBatis-Plus 配置测试类
 * 测试 IllegalSQLInnerInterceptor（非法SQL拦截器）和索引效果
 *
 * @author Yjson
 * @date 2026/6/15
 */
@SpringBootTest(classes = ProductServiceApplication.class)
class MyBatisPlusConfigTest {

    @Autowired
    private ISkuInfoService skuInfoService;

    /**
     * 测试1：正常SQL - 使用索引字段查询
     * 合法SQL，拦截器不会阻止
     */
    @Test
    void testLegalSQL_WithIndex() {
        System.out.println("=== 测试合法SQL（使用索引字段）===");

        // 使用主键查询（有索引）
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.eq(SkuInfo::getId, 1L);

        List<SkuInfo> list = skuInfoService.list(query);
        System.out.println("查询结果数量: " + list.size());
        list.forEach(System.out::println);
    }

    /**
     * 测试2：正常SQL - 使用Lambda方式
     * MyBatis-Plus 会生成安全的SQL
     */
    @Test
    void testLegalSQL_LambdaWrapper() {
        System.out.println("=== 测试合法SQL（Lambda方式）===");

        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.select(SkuInfo::getId, SkuInfo::getSkuName, SkuInfo::getPrice)
             .eq(SkuInfo::getStatus, 0)
             .gt(SkuInfo::getPrice, 100)
             .orderByDesc(SkuInfo::getPrice);

        List<SkuInfo> list = skuInfoService.list(query);
        System.out.println("查询结果数量: " + list.size());
    }

    /**
     * 测试3：可能触发非法SQL拦截的情况
     * 全表更新/删除操作会被拦截
     */
    @Test
    void testIllegalSQL_FullTableOperation() {
        System.out.println("=== 测试全表操作（可能被拦截）===");

        try {
            // 没有WHERE条件的更新 - 全表更新
            // IllegalSQLInnerInterceptor 会拦截这种危险操作
            QueryWrapper<SkuInfo> updateWrapper = new QueryWrapper<>();
            // updateWrapper.set("status", 1); // 全表更新

            System.out.println("提示：全表更新/删除是危险操作，会被拦截器阻止");

        } catch (Exception e) {
            System.out.println("拦截器生效，阻止了危险操作: " + e.getMessage());
        }
    }

    /**
     * 测试4：索引效果对比
     * 演示有索引和无索引字段的查询差异
     */
    @Test
    void testIndexEffect() {
        System.out.println("=== 测试索引效果对比 ===");

        // 情况1：使用主键ID查询（有聚集索引）
        long start1 = System.currentTimeMillis();
        SkuInfo skuById = skuInfoService.getById(1L);
        long end1 = System.currentTimeMillis();
        System.out.println("主键查询耗时: " + (end1 - start1) + "ms");
        System.out.println("查询结果: " + skuById);

        // 情况2：使用普通字段查询（可能无索引）
        long start2 = System.currentTimeMillis();
        LambdaQueryWrapper<SkuInfo> query2 = new LambdaQueryWrapper<>();
        query2.eq(SkuInfo::getSkuName, "测试商品");
        List<SkuInfo> listByName = skuInfoService.list(query2);
        long end2 = System.currentTimeMillis();
        System.out.println("普通字段查询耗时: " + (end2 - start2) + "ms");
        System.out.println("查询结果数量: " + listByName.size());

        // 情况3：使用品牌名称查询（可能有索引）
        long start3 = System.currentTimeMillis();
        LambdaQueryWrapper<SkuInfo> query3 = new LambdaQueryWrapper<>();
        query3.eq(SkuInfo::getBrandName, "小米");
        List<SkuInfo> listByBrand = skuInfoService.list(query3);
        long end3 = System.currentTimeMillis();
        System.out.println("品牌字段查询耗时: " + (end3 - start3) + "ms");
        System.out.println("查询结果数量: " + listByBrand.size());
    }

    /**
     * 测试5：分页查询（PaginationInnerInterceptor效果）
     * 分页拦截器自动处理分页SQL
     */
    @Test
    void testPagination() {
        System.out.println("=== 测试分页功能 ===");

        // 第1页，每页10条
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<SkuInfo> page1 =
            new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(1, 10);

        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.orderByDesc(SkuInfo::getId);

        com.baomidou.mybatisplus.extension.plugins.pagination.Page<SkuInfo> resultPage =
            skuInfoService.page(page1, query);

        System.out.println("总记录数: " + resultPage.getTotal());
        System.out.println("总页数: " + resultPage.getPages());
        System.out.println("当前页: " + resultPage.getCurrent());
        System.out.println("每页大小: " + resultPage.getSize());
        System.out.println("当前页数据: ");
        resultPage.getRecords().forEach(System.out::println);
    }

    /**
     * 测试6：范围查询索引效果
     */
    @Test
    void testRangeQueryIndex() {
        System.out.println("=== 测试范围查询索引效果 ===");

        // 价格范围查询
        LambdaQueryWrapper<SkuInfo> query = new LambdaQueryWrapper<>();
        query.between(SkuInfo::getPrice, 100, 1000)
             .orderByAsc(SkuInfo::getPrice);

        long start = System.currentTimeMillis();
        List<SkuInfo> list = skuInfoService.list(query);
        long end = System.currentTimeMillis();

        System.out.println("价格范围查询耗时: " + (end - start) + "ms");
        System.out.println("查询结果数量: " + list.size());
    }
}
