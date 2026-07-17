package itcast.cloud.mall.services.product.service;

import itcast.cloud.mall.api.product.dto.BrandDTO;
import itcast.cloud.mall.services.product.domain.entity.CategoryBrand;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * <p>
 *  服务类
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
public interface ICategoryBrandService extends IService<CategoryBrand> {
    /**
     * 按一级类目ID查询品牌
     * @param categoryId 类目ID
     */
    List<BrandDTO> listByFirstCategoryId(Integer categoryId);

    /**
     * 按二级类目ID查询品牌
     * @param categoryId 类目ID
     */
    List<BrandDTO> listBySecondCategoryId(Integer categoryId);

    /**
     * 按三级类目ID查询品牌
     * @param categoryId 类目ID
     */
    List<BrandDTO> listByThirdCategoryId(Integer categoryId);
}
