package itcast.cloud.mall.services.product.service.impl;

import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import itcast.cloud.mall.api.product.dto.CategoryDTO;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import itcast.cloud.mall.services.product.service.ICategoryService;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 分类递归查询工具类
 *
 * ==================== 递归实现分析 ====================
 *
 * 【递归优点】
 * 1. 代码简洁，逻辑清晰
 * 2. 支持任意层级深度
 * 3. 无需预知层级结构
 *
 * 【递归缺点】
 * 1. 存在N+1查询问题
 * 2. 深层级可能导致栈溢出
 * 3. 性能不如批量查询
 *
 * 【适用场景】
 * - 分类层级固定且较浅（如3级分类）
 * - 数据量不大
 * - 需要灵活支持多层级
 *
 * @author Yjson
 * @date 2026/6/17
 */
public class CategoryRecursiveQuery {

    private final ICategoryService categoryService;

    public CategoryRecursiveQuery(ICategoryService categoryService) {
        this.categoryService = categoryService;
    }

    // ==================== 方案1: 基础递归实现 ====================

    /**
     * 递归获取指定分类下所有叶子节点ID（三级分类ID）
     *
     * 思路:
     * - 如果当前节点没有子节点，返回当前节点ID（叶子节点）
     * - 如果有子节点，递归查询每个子节点
     *
     * @param categoryId 分类ID
     * @return 所有叶子节点ID列表
     */
    public List<Long> getAllLeafCategoryIds(Integer categoryId) {
        if (categoryId == null) {
            return Collections.emptyList();
        }

        List<Long> result = new ArrayList<>();
        collectLeafIds(categoryId, result);
        return result;
    }

    /**
     * 递归收集叶子节点ID
     */
    private void collectLeafIds(Integer categoryId, List<Long> result) {
        // 查询子分类
        List<CategoryDTO> children = categoryService.listChildren(categoryId);

        if (children == null || children.isEmpty()) {
            // 叶子节点：添加当前ID
            result.add(categoryId.longValue());
        } else {
            // 非叶子节点：递归查询子节点
            for (CategoryDTO child : children) {
                collectLeafIds(child.getId(), result);
            }
        }
    }

    // ==================== 方案2: 带层级限制的递归 ====================

    /**
     * 递归获取指定分类下所有叶子节点ID（带层级限制）
     *
     * 优化点:
     * - 添加层级限制，防止无限递归
     * - 使用常量定义最大层级
     */
    private static final int MAX_CATEGORY_DEPTH = 10; // 最大递归深度

    public List<Long> getAllLeafCategoryIdsWithDepthLimit(Integer categoryId) {
        if (categoryId == null) {
            return Collections.emptyList();
        }

        List<Long> result = new ArrayList<>();
        collectLeafIdsWithDepth(categoryId, result, 0);
        return result;
    }

    private void collectLeafIdsWithDepth(Integer categoryId, List<Long> result, int currentDepth) {
        // 层级限制保护
        if (currentDepth >= MAX_CATEGORY_DEPTH) {
            result.add(categoryId.longValue());
            return;
        }

        List<CategoryDTO> children = categoryService.listChildren(categoryId);

        if (children == null || children.isEmpty()) {
            result.add(categoryId.longValue());
        } else {
            for (CategoryDTO child : children) {
                collectLeafIdsWithDepth(child.getId(), result, currentDepth + 1);
            }
        }
    }

    // ==================== 方案3: 获取指定层级的所有分类ID ====================

    /**
     * 获取指定分类下第N层的所有分类ID
     *
     * 例如:
     * - level=1: 获取下一级（子节点）
     * - level=2: 获取下两级（孙节点）
     * - level=-1: 获取所有层级直到叶子节点
     *
     * @param categoryId 起始分类ID
     * @param level 目标层级（-1表示到叶子节点）
     * @return 指定层级的分类ID列表
     */
    public List<Long> getCategoryIdsAtLevel(Integer categoryId, int level) {
        if (categoryId == null) {
            return Collections.emptyList();
        }

        if (level == 0) {
            return Collections.singletonList(categoryId.longValue());
        }

        List<Long> result = new ArrayList<>();
        collectIdsAtLevel(categoryId, level, result, 0);
        return result;
    }

    private void collectIdsAtLevel(Integer categoryId, int targetLevel, List<Long> result, int currentLevel) {
        List<CategoryDTO> children = categoryService.listChildren(categoryId);

        if (children == null || children.isEmpty()) {
            return;
        }

        for (CategoryDTO child : children) {
            if (targetLevel == -1 || currentLevel + 1 == targetLevel) {
                // 到达目标层级，添加ID
                result.add(child.getId().longValue());
            }

            // 继续向下查找（targetLevel=-1时查找所有层级）
            if (targetLevel == -1 || currentLevel + 1 < targetLevel) {
                collectIdsAtLevel(child.getId(), targetLevel, result, currentLevel + 1);
            }
        }
    }

    // ==================== 方案4: 返回分类树结构 ====================

    /**
     * 构建分类树（返回带层级结构的数据）
     */
    public static class CategoryNode {
        private Long id;
        private String name;
        private Long parentId;
        private List<CategoryNode> children;
        private int level; // 当前层级

        public CategoryNode(Long id, String name, Long parentId, int level) {
            this.id = id;
            this.name = name;
            this.parentId = parentId;
            this.level = level;
        }

        // getters and setters
        public Long getId() { return id; }
        public String getName() { return name; }
        public Long getParentId() { return parentId; }
        public List<CategoryNode> getChildren() { return children; }
        public void setChildren(List<CategoryNode> children) { this.children = children; }
        public int getLevel() { return level; }
    }

    /**
     * 递归构建分类树
     */
    public CategoryNode buildCategoryTree(Integer categoryId, int startLevel) {
        // 获取当前节点信息（需要额外查询）
        List<CategoryDTO> children = categoryService.listChildren(categoryId);

        // 创建当前节点
        CategoryNode node = new CategoryNode(
            categoryId != null ? categoryId.longValue() : 0L,
            "Root", // 根节点名称需要额外查询
            0L,
            startLevel
        );

        if (children != null && !children.isEmpty()) {
            List<CategoryNode> childNodes = new ArrayList<>();
            for (CategoryDTO child : children) {
                CategoryNode childNode = buildCategoryTree(child.getId(), startLevel + 1);
                childNodes.add(childNode);
            }
            node.setChildren(childNodes);
        }

        return node;
    }

    /**
     * 从分类树中提取所有叶子节点ID
     */
    public List<Long> extractLeafIds(CategoryNode node) {
        List<Long> result = new ArrayList<>();
        collectLeafIdsFromTree(node, result);
        return result;
    }

    private void collectLeafIdsFromTree(CategoryNode node, List<Long> result) {
        if (node.getChildren() == null || node.getChildren().isEmpty()) {
            result.add(node.getId());
        } else {
            for (CategoryNode child : node.getChildren()) {
                collectLeafIdsFromTree(child, result);
            }
        }
    }

    // ==================== 方案5: 使用缓存优化递归 ====================

    /**
     * 带缓存的递归查询（避免重复查询同一分类）
     */
    public List<Long> getAllLeafCategoryIdsWithCache(Integer categoryId) {
        if (categoryId == null) {
            return Collections.emptyList();
        }

        // 使用Set去重
        Set<Long> result = new HashSet<>();
        collectLeafIdsWithCache(categoryId, result);
        return new ArrayList<>(result);
    }

    private void collectLeafIdsWithCache(Integer categoryId, Set<Long> result) {
        // 防止重复处理
        if (result.contains(categoryId.longValue())) {
            return;
        }

        List<CategoryDTO> children = categoryService.listChildren(categoryId);

        if (children == null || children.isEmpty()) {
            result.add(categoryId.longValue());
        } else {
            for (CategoryDTO child : children) {
                collectLeafIdsWithCache(child.getId(), result);
            }
        }
    }

    // ==================== 方案6: 函数式递归（Java 8+） ====================

    /**
     * 使用Stream的函数式递归
     */
    public List<Long> getAllLeafCategoryIdsFunctional(Integer categoryId) {
        if (categoryId == null) {
            return Collections.emptyList();
        }

        return collectLeafIdsFunctional(categoryId);
    }

    private List<Long> collectLeafIdsFunctional(Integer categoryId) {
        List<CategoryDTO> children = categoryService.listChildren(categoryId);

        if (children == null || children.isEmpty()) {
            return Collections.singletonList(categoryId.longValue());
        }

        return children.stream()
                .flatMap(child -> collectLeafIdsFunctional(child.getId()).stream())
                .collect(java.util.stream.Collectors.toList());
    }
}

/*
 * ==================== 原代码改造示例 ====================
 *
 * 在 ProductServiceImpl 中使用递归版本:
 *
 * @Autowired
 * private CategoryRecursiveQuery categoryRecursiveQuery;
 *
 * private void buildSecondCatCondition(LambdaQueryChainWrapper<SkuInfo> wrapper, ProductQueryDTO dto) {
 *     Long secondId = dto.getSecondCategoryId();
 *     if (secondId == null) return;
 *
 *     // 递归获取所有叶子节点（三级分类）
 *     List<Long> thirdIds = categoryRecursiveQuery.getAllLeafCategoryIds(secondId.intValue());
 *     if (!thirdIds.isEmpty()) {
 *         wrapper.in(SkuInfo::getCategoryId, thirdIds);
 *     }
 * }
 *
 * private void buildFirstCatCondition(LambdaQueryChainWrapper<SkuInfo> wrapper, ProductQueryDTO dto) {
 *     Long firstId = dto.getFirstCategoryId();
 *     if (firstId == null) return;
 *
 *     // 递归获取所有叶子节点（三级分类）
 *     List<Long> thirdIds = categoryRecursiveQuery.getAllLeafCategoryIds(firstId.intValue());
 *     if (!thirdIds.isEmpty()) {
 *         wrapper.in(SkuInfo::getCategoryId, thirdIds);
 *     }
 * }
 *
 * ==================== 性能对比 ====================
 *
 * | 方案 | 数据库查询次数 | 代码复杂度 | 适用场景 |
 * |------|--------------|-----------|---------|
 * | 原实现（手动层级） | 固定层级数 | 低 | 固定3级分类 |
 * | 基础递归 | N+1次 | 中 | 任意层级 |
 * | 带缓存递归 | 最坏N+1次 | 中 | 有重复节点时 |
 * | 函数式递归 | N+1次 | 高 | Java 8+风格 |
 * | 批量查询 | 1次 | 低 | 性能优先场景 |
 *
 * ==================== 最佳实践建议 ====================
 *
 * 1. 如果分类层级固定为3级，使用原实现即可（性能最优）
 * 2. 如果层级不固定或较深，使用带层级限制的递归
 * 3. 生产环境建议添加缓存（Redis/Spring Cache）
 * 4. 高频查询场景使用批量查询代替递归
 */
