package itcast.cloud.mall.services.product.service.impl;

import itcast.cloud.mall.api.product.dto.BrandDTO;
import itcast.cloud.mall.services.product.service.IBrandService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/15 12:39
 */
@SpringBootTest
class BrandServiceImplTest {

    @Autowired
    private IBrandService brandService;

    @Test
    void getAllBrand() {
        List<BrandDTO> brandDTOS = brandService.listAll();
        assertNotNull(brandDTOS);
    }
}