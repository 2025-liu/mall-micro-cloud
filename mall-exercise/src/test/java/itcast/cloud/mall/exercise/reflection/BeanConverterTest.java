package itcast.cloud.mall.exercise.reflection;

import lombok.Data;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/17 16:07
 */
class BeanConverterTest {
    @Test
    void testCopy() {
        // 准备源对象
        SkuEntity source = new SkuEntity();
        source.setId(1L);
        source.setSkuName("iPhone 15");
        source.setPrice(6999.0);
        source.setStock(100);
        source.setInternalField("内部字段"); // DTO中没有的字段

        // 执行转换
        SkuDTO target = BeanConverter.copy(source, SkuDTO.class);

        // 验证结果
        assertNotNull(target);
        assertEquals(1L, target.getId());
        assertEquals("iPhone 15", target.getSkuName());
        assertEquals(6999.0, target.getPrice());
        assertEquals(100, target.getStock());
    }

    @Test
    void testCopyList() {
        SkuEntity entity1 = new SkuEntity();
        entity1.setId(1L);
        entity1.setSkuName("商品1");
        entity1.setPrice(1000.0);

        SkuEntity entity2 = new SkuEntity();
        entity2.setId(2L);
        entity2.setSkuName("商品2");
        entity2.setPrice(2000.0);

        List<SkuEntity> entities = Arrays.asList(entity1, entity2);

        List<SkuDTO> dtos = BeanConverter.copyList(entities, SkuDTO.class);

        assertEquals(2, dtos.size());
        assertEquals("商品1", dtos.get(0).getSkuName());
        assertEquals("商品2", dtos.get(1).getSkuName());
    }

    @Test
    void testCopyNonNull() {
        SkuEntity source = new SkuEntity();
        source.setId(1L);
        source.setSkuName(null); // null值

        SkuDTO target = BeanConverter.copyNonNull(source, SkuDTO.class);

        assertEquals(1L, target.getId());
        assertNull(target.getSkuName());
    }

    @Test
    void testCopyWithNullSource() {
        SkuDTO result = BeanConverter.copy(null, SkuDTO.class);
        assertNull(result);
    }

    // 测试用实体类
    @Data
    static class SkuEntity {
        private Long id;
        private String skuName;
        private Double price;
        private Integer stock;
        private String internalField;
    }

    // 测试用DTO
    @Data
    static class SkuDTO {
        private Long id;
        private String skuName;
        private Double price;
        private Integer stock;
    }
}