package itcast.cloud.mall.services.product.mapper;

import itcast.cloud.mall.services.product.ProductServiceApplication;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SkuInfo Mapper 测试类
 * @author Yjson
 * @date 2026/6/11 17:13
 */
@SpringBootTest(classes = ProductServiceApplication.class)
public class SkuInfoMapperTest {

    @Autowired
    private SkuInfoMapper skuInfoMapper;

    @Test
    void testSelectList() {
        List<SkuInfo> skuInfoList = skuInfoMapper.selectList(null);
        assertNotNull(skuInfoList);
        skuInfoList.forEach(System.out::println);
    }

    @Test
    void testSelectById() {
        SkuInfo skuInfo = skuInfoMapper.selectById(1L);
        assertNotNull(skuInfo);
        System.out.println(skuInfo);
    }

    @Test
    void testInsert() {
        SkuInfo skuInfo = new SkuInfo();
        skuInfo.setSpuId(1L);
        skuInfo.setPrice(99.9);
        skuInfo.setSkuName("测试商品");
        skuInfo.setSkuAttribute("颜色:白色;尺寸:M");
        skuInfo.setNum(100);
        skuInfo.setBrandId(1L);
        skuInfo.setBrandName("测试品牌");
        skuInfo.setCategoryId(1L);
        skuInfo.setCategoryName("测试分类");
        skuInfo.setSkuDefaultImg("http://example.com/img.jpg");

        int result = skuInfoMapper.insert(skuInfo);
        assertEquals(1, result);
        System.out.println("插入成功，ID: " + skuInfo.getId());
    }

    @Test
    void testUpdate() {
        SkuInfo skuInfo = skuInfoMapper.selectById(1L);
        if (skuInfo != null) {
            skuInfo.setPrice(199.9);
            int result = skuInfoMapper.updateById(skuInfo);
            assertEquals(1, result);
            System.out.println("更新成功");
        }
    }

    @Test
    void testDelete() {
        int result = skuInfoMapper.deleteById(1L);
        assertTrue(result >= 0);
        System.out.println("删除结果: " + result);
    }


}