package itcast.cloud.mall.services.product.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import itcast.cloud.mall.api.product.dto.CategoryDTO;
import itcast.cloud.mall.common.util.JsonUtils;
import itcast.cloud.mall.services.product.domain.entity.Category;
import itcast.cloud.mall.services.product.mapper.CategoryMapper;
import itcast.cloud.mall.services.product.service.ICategoryService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * <p>
 * 商品类目 服务实现类
 * </p>
 *
 * @author Yjson
 * @since 2026-06-11
 */
@Service
public class CategoryServiceImpl extends ServiceImpl<CategoryMapper, Category> implements ICategoryService {

    /**
     * 查询一级商品类目
     */
    @Override
    public List<CategoryDTO> listLevelOne() {
        LambdaQueryChainWrapper<Category> query = new LambdaQueryChainWrapper<>(baseMapper);
        List<Category> list = query
                .isNull(Category::getParentId)
                .select(Category::getId,Category::getName)
                .list();
        List<CategoryDTO> listDTO = JsonUtils.toList(JsonUtils.toJson(list), CategoryDTO.class);
        return listDTO;
    }

    /**
     * 查询子级商品类目
     *
     * @param parentId 上一级商品类目ID
     */
    @Override
    public List<CategoryDTO> listChildren(Integer parentId) {
        LambdaQueryChainWrapper<Category> query =new LambdaQueryChainWrapper<>(baseMapper);
        List<Category> list = query.eq(Category::getParentId, parentId)
                .select(Category::getId,Category::getName)
                .list();
        List<CategoryDTO> listDTO = JsonUtils.toList(JsonUtils.toJson(list), CategoryDTO.class);
        return listDTO;
    }

    /**
     * 查询所有商品类目
     */
    @Override
    public List<CategoryDTO> listAll() {

        // 获取一级类目
        List<CategoryDTO> listedLevelOne = listLevelOne();
        for (CategoryDTO listLevelOneDTO : listedLevelOne) {
            // 查询二级类目
            List<CategoryDTO> listLevelTwo = listChildren(listLevelOneDTO.getId());
            // 设置二级类目
            listLevelOneDTO.setChildren(listLevelTwo);
            for (CategoryDTO listLevelTwoDTO : listLevelTwo) {
                // 查询三级类目
                List<CategoryDTO> listLevelThree = listChildren(listLevelTwoDTO.getId());
                // 设置三级类目
                listLevelTwoDTO.setChildren(listLevelThree);
            }
        }
        return listedLevelOne;
    }
}
