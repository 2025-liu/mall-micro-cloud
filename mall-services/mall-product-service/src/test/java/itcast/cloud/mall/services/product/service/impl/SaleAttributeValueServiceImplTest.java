package itcast.cloud.mall.services.product.service.impl;

import itcast.cloud.mall.services.product.ProductServiceApplication;
import itcast.cloud.mall.services.product.service.ISaleAttributeValueService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 商品销售属性值服务测试类
 * @author Yjson
 * @date 2026/6/15 16:46
 */
@SpringBootTest(classes = ProductServiceApplication.class)
class SaleAttributeValueServiceImplTest {

    @Autowired
    private ISaleAttributeValueService saleAttributeValueService;

    @Test
    @DisplayName("根据SPUID获取属性值-正常查询")
    public void testListBySpuId() {
        Long spuId = 1L;
        Map<String, List<String>> result = saleAttributeValueService.listBySpuId(spuId);

        assertNotNull(result, "查询结果不能为空");
        System.out.println("SPU ID: " + spuId);
        System.out.println("属性数量: " + result.size());

        result.forEach((attrName, values) -> {
            System.out.println("属性名: " + attrName);
            System.out.println("属性值: " + values);
        });
    }

    @Test
    @DisplayName("根据SPUID获取属性值-多个SPU对比")
    public void testListBySpuIdCompare() {
        // 查询多个SPU的属性值
        for (long spuId = 1L; spuId <= 3L; spuId++) {
            Map<String, List<String>> result = saleAttributeValueService.listBySpuId(spuId);
            System.out.println("=== SPU ID: " + spuId + " ===");
            if (result != null && !result.isEmpty()) {
                result.forEach((attrName, values) -> {
                    System.out.println("  " + attrName + ": " + values);
                });
            } else {
                System.out.println("  无属性数据");
            }
            System.out.println();
        }
    }

    @Test
    @DisplayName("根据SPUID获取属性值-不存在的SPU")
    public void testListBySpuIdNotFound() {
        Long spuId = 99999L;
        Map<String, List<String>> result = saleAttributeValueService.listBySpuId(spuId);

        System.out.println("不存在的SPU查询结果: " + result);
        // 根据业务逻辑验证结果
        assertTrue(result == null || result.isEmpty(), "不存在的SPU应返回空结果");
    }

    @Test
    @DisplayName("根据SPUID获取属性值-验证属性结构")
    public void testListBySpuIdStructure() {
        Long spuId = 1L;
        Map<String, List<String>> result = saleAttributeValueService.listBySpuId(spuId);

        if (result != null && !result.isEmpty()) {
            // 验证每个属性名对应的值列表不为空
            result.forEach((attrName, values) -> {
                assertNotNull(attrName, "属性名不能为空");
                assertNotNull(values, "属性值列表不能为空");
                assertFalse(values.isEmpty(), "属性值列表不能为空");

                // 验证每个属性值不为空
                values.forEach(value -> {
                    assertNotNull(value, "属性值不能为null");
                    assertFalse(value.trim().isEmpty(), "属性值不能为空字符串");
                });
            });
            System.out.println("属性结构验证通过");
        }
    }

    @Test
    @DisplayName("根据SPUID获取属性值-获取颜色属性")
    public void testListBySpuIdGetColor() {
        Long spuId = 1L;
        Map<String, List<String>> result = saleAttributeValueService.listBySpuId(spuId);

        if (result != null && result.containsKey("颜色")) {
            List<String> colors = result.get("颜色");
            System.out.println("可选颜色: " + colors);
            assertNotNull(colors);
            assertFalse(colors.isEmpty());
        } else {
            System.out.println("该商品没有颜色属性");
        }
    }

    @Test
    @DisplayName("根据SPUID获取属性值-统计属性数量")
    public void testListBySpuIdCount() {
        Long spuId = 1L;
        Map<String, List<String>> result = saleAttributeValueService.listBySpuId(spuId);

        if (result != null) {
            int totalAttributeValues = result.values().stream()
                    .mapToInt(List::size)
                    .sum();

            System.out.println("属性种类数: " + result.size());
            System.out.println("属性值总数: " + totalAttributeValues);

            result.forEach((attr, values) -> {
                System.out.println(attr + " 有 " + values.size() + " 个可选值");
            });
        }
    }
}
