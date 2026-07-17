package itcast.cloud.mall.exercise.collection;

import itcast.cloud.mall.exercise.entity.Category;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 *
 * 分类树形结构构建器
 * 练习重点: Map分组 + Stream递归构建树形结构
 *
 * @author Yjson
 * @date 2026/6/15 19:48
 */
public class CategoryTreeBuilder {


    /**
     * 构建分类树
     * @param allCategories 所有分类数据(扁平化)
     * @return 树形分类列表
     */
    public List<CategoryTreeDTO> buildTree(List<Category> allCategories) {
        if (allCategories == null || allCategories.isEmpty()) {
            return new ArrayList<>();
        }

        // 【关键步骤1】按parentId分组,建立父→子映射
        // 使用Collectors.groupingBy实现高效分组
        Map<Integer, List<Category>> parentMap = allCategories.stream()
                .collect(Collectors.groupingBy(Category::getParentId));

        // 【关键步骤2】找到根节点(parentId=0的一级分类)
        List<Category> rootCategories = parentMap.getOrDefault(0, new ArrayList<>());

        // 【关键步骤3】递归构建树形结构
        return rootCategories.stream()
                .map(root -> buildTreeNode(root,parentMap))
                .collect(Collectors.toList());
    }

    /**
     * 递归构建树节点
     * @param category 当前分类
     * @param parentMap 父→子映射Map
     * @return 树节点
     */
    private CategoryTreeDTO buildTreeNode(Category category,
                                          Map<Integer, List<Category>> parentMap) {
        CategoryTreeDTO node = new CategoryTreeDTO();
        node.setId(category.getId());
        node.setName(category.getName());
        node.setParentId(category.getParentId());

        // 获取当前节点的子节点
        List<Category> children = parentMap.get(category.getId());

        if (children != null && !children.isEmpty()) {
            // 【递归调用】构建子节点
            List<CategoryTreeDTO> childNodes = children.stream()
                    .map(child -> buildTreeNode(child, parentMap))
                    .collect(Collectors.toList());
            node.setChildren(childNodes);
        }

        return node;
    }

    /**
     * 树形分类DTO
     */
    @Data
    public static class CategoryTreeDTO {
        private Integer id;
        private String name;
        private Integer parentId;
        private List<CategoryTreeDTO> children;
    }
}
