package itcast.cloud.mall.services.product.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import itcast.cloud.mall.api.product.dto.BrandDTO;
import itcast.cloud.mall.api.product.dto.CategoryDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.product.domain.entity.Brand;
import itcast.cloud.mall.services.product.domain.entity.Category;
import itcast.cloud.mall.services.product.domain.entity.CategoryBrand;
import itcast.cloud.mall.services.product.mapper.CategoryBrandMapper;
import itcast.cloud.mall.services.product.service.IBrandService;
import itcast.cloud.mall.services.product.service.ICategoryBrandService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import itcast.cloud.mall.services.product.service.ICategoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * <p>
 *  服务实现类
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
@Service
public class CategoryBrandServiceImpl extends ServiceImpl<CategoryBrandMapper, CategoryBrand> implements ICategoryBrandService {

    @Autowired
    private ICategoryService categoryService;

    @Autowired
    private IBrandService brandService;

    /**
     * 按一级类目ID查询品牌
     *
     * @param categoryId 类目ID
     */
    @Override
    public List<BrandDTO> listByFirstCategoryId(Integer categoryId) {
        // 获取三级分类下的品牌
        List<BrandDTO> brandDTOS = categoryService.listChildren(categoryId)
                .stream()
                // 每个二级分类 List<BrandDTO> , flatMap 扁平化
                .flatMap(category -> listBySecondCategoryId(category.getId()).stream())
                .distinct() // 对象去重
                .collect(Collectors.toList());
        return brandDTOS;
    }

    /**
     * 按二级类目ID查询品牌
     *
     * @param categoryId 类目ID
     */
    @Override
    public List<BrandDTO> listBySecondCategoryId(Integer categoryId) {
       // 获取三级分类下的品牌
        List<BrandDTO> brandDTOS = categoryService.listChildren(categoryId)
                .stream()
                // 每个三级分类 List<BrandDTO>,flatMap 扁平化
                .flatMap(category -> listByThirdCategoryId(category.getId()).stream())
                .distinct() // 对象去重
                .collect(Collectors.toList());
        return brandDTOS;
    }

    /**
     * 按三级类目ID查询品牌
     *
     * @param categoryId 类目ID
     */
    @Override
    public List<BrandDTO> listByThirdCategoryId(Integer categoryId) {
        // 创建条件构造器
        LambdaQueryChainWrapper<CategoryBrand> query = new LambdaQueryChainWrapper<>(baseMapper);

        List<Integer> brandIds = query.eq(CategoryBrand::getCategoryId, categoryId)
                .select(CategoryBrand::getBrandId)
                .list()
                .stream()
                .map(CategoryBrand::getBrandId)
                .collect(Collectors.toList());
        // 查询品牌ID集合下的所有品牌
        if (brandIds.isEmpty()) {
            return new ArrayList<>();
        }
        List<Brand> brands = brandService.listByIds(brandIds);
        // 转换成DTO
        List<BrandDTO> brandDTOS = JsonUtils.toList(JsonUtils.toJson(brands), BrandDTO.class);
        return brandDTOS;
    }
}
