package itcast.cloud.mall.services.product.service;

import itcast.cloud.mall.api.product.dto.CategoryDTO;
import itcast.cloud.mall.services.product.domain.entity.Category;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * <p>
 * 商品类目 服务类
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
public interface ICategoryService extends IService<Category> {
    /**
     * 查询一级商品类目
     */
    List<CategoryDTO> listLevelOne();

    /**
     * 查询子级商品类目
     * @param parentId 上一级商品类目ID
     */
    List<CategoryDTO> listChildren(Integer parentId);

    /**
     * 查询所有商品类目
     */
    List<CategoryDTO> listAll();
}
