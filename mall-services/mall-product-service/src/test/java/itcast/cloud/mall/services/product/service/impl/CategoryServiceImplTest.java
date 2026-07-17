package itcast.cloud.mall.services.product.service.impl;

import itcast.cloud.mall.api.product.dto.CategoryDTO;
import itcast.cloud.mall.services.product.service.ICategoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/15 11:33
 */
@SpringBootTest
class CategoryServiceImplTest {
    @Autowired
    private ICategoryService categoryService;

    @Test
    public void listAll(){
        List<CategoryDTO> categoryDTOS = categoryService.listAll();
        System.out.println("categoryDTOS = " + categoryDTOS);
    }

}