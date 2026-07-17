package itcast.cloud.mall.exercise.mp;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import itcast.cloud.mall.exercise.entity.Category;
import itcast.cloud.mall.exercise.mapper.CategoryMapper;
import lombok.Data;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 分类查询服务
 * 练习重点: in条件查询 + 递归查询 + Stream API
 * @author Yjson
 * @date 2026/6/16 20:13
 */
@Service
public class CategoryQueryService {

    private final CategoryMapper categoryMapper;

    public CategoryQueryService(CategoryMapper categoryMapper) {
        this.categoryMapper = categoryMapper;
    }

    /**
     * 查询指定父分类下的所有子分类
     * @param parentId 父分类ID
     * @return 子分类列表
     */
    public List<Category> listChildren(Integer parentId) {
        // 【核心操作】使用eq条件查询子分类
         LambdaQueryWrapper<Category> queryWrapper = new LambdaQueryWrapper<>();
         queryWrapper.eq(Category::getParentId, parentId);

         return categoryMapper.selectList(queryWrapper);
    }


    /**
     * 根据二级分类ID,查询所有三级分类ID
     * @param secondCategoryId 二级分类ID
     * @return 三级分类ID列表
     */
    public List<Integer> getThirdIdsBySecondId(Integer secondCategoryId) {
        // 【步骤1】查询二级分类下的所有三级分类
        List<Category> thirdCategories = listChildren(secondCategoryId);

        // 【步骤2】提取ID列表
        return thirdCategories.stream()
                .map(Category::getId)
                .toList();
    }

    /**
     * 根据一级分类ID,递归查询所有三级分类ID
     * @param firstCategoryId 一级分类ID
     * @return 所有三级分类ID列表
     */
    public List<Integer> getThirdIdsByFirstId(Integer firstCategoryId) {
        // 【步骤1】查询一级分类下的所有二级分类
        List<Category> secondCategories = listChildren(firstCategoryId);

        // 【步骤2】提取二级分类ID
        List<Integer> secondIds = secondCategories.stream()
                .map(Category::getId)
                .toList();

        // 【步骤3】查询所有二级分类下的三级分类
        return secondIds.stream()
                .flatMap(secondId ->{
                    List<Category> thirdCategories = listChildren(secondId);
                    return thirdCategories.stream().map(Category::getId);
                })
                .collect(Collectors.toList());
    }

    /**
     * 使用IN查询多个父分类的子分类
     * @param parentIds 父分类ID列表
     * @return 所有子分类列表
     */
    public List<Category> listByParentIds(List<Integer> parentIds) {
        if(parentIds == null || parentIds.isEmpty()) {
            return new ArrayList<>();
        }

        // 【核心操作】使用in批量查询
        LambdaQueryWrapper<Category> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.in(Category::getParentId, parentIds);

        return categoryMapper.selectList(queryWrapper);
    }


    /**
     * 构建分类树形结构(递归)
     * @param parentId 父分类ID
     * @return 树形分类列表
     */
    public List<CategoryTree> buildCategoryTree(Integer parentId) {
        List<Category> children = listChildren(parentId);

        return children.stream()
                .map(category -> {
                    CategoryTree tree = new CategoryTree();
                    tree.setId(category.getId());
                    tree.setName(category.getName());
                    tree.setParentId(category.getParentId());

                    // 递归查询子节点
                    List<CategoryTree> childTree = buildCategoryTree(category.getId());
                    tree.setChildren(childTree);

                    return tree;
                })
                .collect(Collectors.toList());
    }

    /**
     * 分类树DTO
     */
    @Data
    public static class CategoryTree {
        private Integer id;
        private String name;
        private Integer parentId;
        private List<CategoryTree> children;
    }
}
