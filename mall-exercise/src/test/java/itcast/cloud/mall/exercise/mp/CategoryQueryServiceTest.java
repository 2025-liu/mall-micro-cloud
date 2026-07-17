package itcast.cloud.mall.exercise.mp;

import itcast.cloud.mall.exercise.MallExerciseApplication;
import itcast.cloud.mall.exercise.entity.Category;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author Yjson
 * @date 2026/6/16 20:35
 */
@SpringBootTest(classes = MallExerciseApplication.class)
class CategoryQueryServiceTest {

    @Autowired
    private CategoryQueryService categoryQueryService;

    @Test
    void testListChildren() {
        List<Category> children = categoryQueryService.listChildren(0);

        assertNotNull(children);
        System.out.println("一级分类数量: " + children.size());
        children.forEach(cat -> {
            assertEquals(0, cat.getParentId());
            System.out.println(cat.getName());
        });
    }

    @Test
    void testGetThirdIdsBySecondId() {
        // 二级分类ID为13(手机通讯,父分类为2-手机)
        List<Integer> thirdIds = categoryQueryService.getThirdIdsBySecondId(13);

        assertNotNull(thirdIds);
        System.out.println("三级分类ID: " + thirdIds);
    }

    @Test
    void testGetThirdIdsByFirstId() {
        // 一级分类ID为2(手机)
        List<Integer> thirdIds = categoryQueryService.getThirdIdsByFirstId(2);

        assertNotNull(thirdIds);
        System.out.println("所有三级分类ID: " + thirdIds);
    }

    @Test
    void testListByParentIds() {
        // 一级分类ID: 2(手机), 3(家用电器)
        List<Integer> parentIds = Arrays.asList(2, 3);
        List<Category> children = categoryQueryService.listByParentIds(parentIds);

        assertNotNull(children);
        children.forEach(cat -> {
            assertTrue(parentIds.contains(cat.getParentId()));
        });
    }

    @Test
    void testBuildCategoryTree() {
        List<CategoryQueryService.CategoryTree> tree =
                categoryQueryService.buildCategoryTree(0);

        assertNotNull(tree);
        System.out.println("分类树: ");
        printTree(tree, 0);
    }

    private void printTree(List<CategoryQueryService.CategoryTree> tree, int level) {
        String indent = "  ".repeat(level);
        for (CategoryQueryService.CategoryTree node : tree) {
            System.out.println(indent + "- " + node.getName());
            if (node.getChildren() != null && !node.getChildren().isEmpty()) {
                printTree(node.getChildren(), level + 1);
            }
        }
    }
}
