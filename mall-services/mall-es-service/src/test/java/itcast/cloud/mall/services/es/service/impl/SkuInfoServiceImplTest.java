package itcast.cloud.mall.services.es.service.impl;

import itcast.cloud.mall.api.es.dto.SkuInfoDTO;
import itcast.cloud.mall.services.es.service.ISkuInfoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

/**
 * @author Yjson
 * @date 2026/8/6 15:16
 */
@SpringBootTest
public class SkuInfoServiceImplTest {
    @Autowired
    private ISkuInfoService skuInfoService;
    @Test
    public void findByCategoryId(){
        List<SkuInfoDTO> skuInfoDTOS = skuInfoService.findByCategoryId(61L);
        System.out.println(skuInfoDTOS);
    }
    @Test
    public void findByPriceBetween(){
        List<SkuInfoDTO> skuInfoDTOS = skuInfoService.findByPriceBetween(1000.0,5000.0);
        System.out.println(skuInfoDTOS);
    }

}