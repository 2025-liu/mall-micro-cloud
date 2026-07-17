package itcast.cloud.mall.exercise.collection;

import itcast.cloud.mall.exercise.entity.Category;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 *
 * 分类树构建测试
 * @author Yjson
 * @date 2026/6/15 20:10
 */
class CategoryTreeBuilderTest {

    @Test
    void testBuildTree() {
        // 【测试数据准备】模拟三级分类数据
        List<Category> categories = Arrays.asList(
                // 一级分类
                createCategory(1, "电子产品", 0),
                createCategory(2, "服装", 0),

                // 二级分类(电子产品下)
                createCategory(11, "手机", 1),
                createCategory(12, "电脑", 1),

                // 三级分类(手机下)
                createCategory(111, "智能手机", 11),
                createCategory(112, "功能机", 11),

                // 三级分类(电脑下)
                createCategory(121, "笔记本", 12),
                createCategory(122, "台式机", 12),

                // 二级分类(服装下)
                createCategory(21, "男装", 2),
                createCategory(22, "女装", 2)
        );

        // 【执行测试】
        CategoryTreeBuilder builder = new CategoryTreeBuilder();
        List<CategoryTreeBuilder.CategoryTreeDTO> tree = builder.buildTree(categories);

        // 【断言验证】
        assertEquals(2, tree.size(), "应该有2个一级分类");

        // 验证第一个一级分类
        CategoryTreeBuilder.CategoryTreeDTO electronics = tree.get(0);
        assertEquals("电子产品", electronics.getName());
        assertEquals(2, electronics.getChildren().size(), "电子产品下应该有2个二级分类");

        // 验证二级分类的手机
        CategoryTreeBuilder.CategoryTreeDTO phone = electronics.getChildren().get(0);
        assertEquals("手机", phone.getName());
        assertEquals(2, phone.getChildren().size(), "手机下应该有2个三级分类");

        // 验证三级分类
        CategoryTreeBuilder.CategoryTreeDTO smartPhone = phone.getChildren().get(0);
        assertEquals("智能手机", smartPhone.getName());
        assertNull(smartPhone.getChildren(), "三级分类不应该有子节点");
    }

    @Test
    void testBuildTreeWithEmptyList() {
        CategoryTreeBuilder builder = new CategoryTreeBuilder();
        List<CategoryTreeBuilder.CategoryTreeDTO> tree = builder.buildTree(null);

        assertNotNull(tree);
        assertTrue(tree.isEmpty());
    }

    private Category createCategory(Integer id, String name, Integer parentId) {
        Category category = new Category();
        category.setId(id);
        category.setName(name);
        category.setParentId(parentId);
        return category;
    }

}