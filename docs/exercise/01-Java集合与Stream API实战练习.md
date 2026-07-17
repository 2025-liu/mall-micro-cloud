# Java集合与Stream API实战练习

> **编写说明**: 本文档基于云商城项目实际业务场景,由20年Java架构经验的后端架构师编写
> **适用场景**: 商品分类管理、SKU数据处理、商品属性聚合等核心业务
> **前置知识**: Java集合框架、Lambda表达式、Stream API基础

---

## 练习1: 三级分类树形结构构建

### 业务场景
商城系统需要展示三级商品分类树(一级→二级→三级),用于前台导航和后台管理。分类数据以扁平化形式存储在数据库中,需要转换为树形结构返回给前端。

### 技术要点
- `Map`的灵活应用
- `Stream`的分组操作`Collectors.groupingBy`
- 递归构建树形结构
- 性能优化:避免N+1查询

### 思维链

```
原始数据: 扁平化分类列表
    ↓
分析数据结构
    ├─ parent_id=0 → 一级分类
    └─ parent_id≠0 → 子分类
    ↓
建立Map映射: parentId → 子列表
    ↓
遍历一级分类
    ↓
递归填充子分类
    ↓
返回树形结构
```

### 步骤分解

1. **数据准备**: 从数据库查询所有分类
2. **分组处理**: 按`parentId`分组,建立父→子映射
3. **树构建**: 找到根节点(一级分类),递归填充子节点
4. **性能考虑**: 使用Map避免多次遍历,时间复杂度O(n)

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.collection;

import itcast.cloud.mall.services.product.domain.entity.Category;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 分类树形结构构建器
 * 练习重点: Map分组 + Stream递归构建树形结构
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
                .map(root -> buildTreeNode(root, parentMap))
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
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.collection;

import itcast.cloud.mall.services.product.domain.entity.Category;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 分类树构建测试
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
```

</details>

### 架构师点评

> **性能分析**:
> - 时间复杂度: O(n),所有分类只遍历一次
> - 空间复杂度: O(n),Map存储所有分类
> - 相比传统递归查询数据库,减少了N次数据库查询
>
> **生产环境优化建议**:
> 1. 添加缓存层,分类树变化频率低
> 2. 考虑使用Redis存储树形结构
> 3. 大数据量时考虑分批加载或懒加载

---

## 练习2: 商品属性聚合与分组

### 业务场景
商品详情页需要展示商品的销售属性(如颜色、容量),并以Map形式返回:`{颜色=[黑色, 白色], 容量=[128G, 256G]}`。属性数据存储在`sale_attribute_value`表中。

### 技术要点
- `Collectors.groupingBy`多级分组
- `Collectors.mapping`属性提取
- `Collectors.toSet`去重
- `Map<String, Set<String>>`数据结构

### 思维链

```
原始数据: [{属性名:颜色, 属性值:黑色}, {属性名:颜色, 属性值:白色}, {属性名:容量, 属性值:128G}]
    ↓
分组操作: 按属性名分组
    ↓
Map: {颜色=[黑色, 白色], 容量=[128G, 256G]}
    ↓
返回给前端: 用于SKU选择器
```

### 步骤分解

1. 查询商品的销售属性值列表
2. 按属性名分组
3. 提取属性值并去重
4. 转换为目标Map结构

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.collection;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 商品属性聚合器
 * 练习重点: Stream的groupingBy + mapping组合操作
 */
public class ProductAttributeAggregator {

    /**
     * 聚合商品销售属性
     * @param attributeValues 属性值列表
     * @return {属性名: [属性值1, 属性值2]}
     */
    public Map<String, List<String>> aggregateAttributes(
            List<SaleAttributeValue> attributeValues) {

        if (attributeValues == null || attributeValues.isEmpty()) {
            return new HashMap<>();
        }

        // 【核心操作】按属性名分组,并提取属性值
        // groupingBy: 按属性名分组
        // mapping: 提取属性值
        // toList: 收集为List
        return attributeValues.stream()
                .collect(Collectors.groupingBy(
                    SaleAttributeValue::getAttributeName,    // 分组键
                    Collectors.mapping(
                        SaleAttributeValue::getAttributeValue, // 提取值
                        Collectors.toList()                     // 收集为List
                    )
                ));
    }

    /**
     * 聚合商品销售属性(去重版本)
     * @param attributeValues 属性值列表
     * @return {属性名: Set<属性值>}
     */
    public Map<String, Set<String>> aggregateAttributesWithSet(
            List<SaleAttributeValue> attributeValues) {

        if (attributeValues == null || attributeValues.isEmpty()) {
            return new HashMap<>();
        }

        // 【进阶操作】使用Set去重
        return attributeValues.stream()
                .collect(Collectors.groupingBy(
                    SaleAttributeValue::getAttributeName,
                    Collectors.mapping(
                        SaleAttributeValue::getAttributeValue,
                        Collectors.toSet()  // 使用Set自动去重
                    )
                ));
    }

    /**
     * 聚合并排序
     * @param attributeValues 属性值列表
     * @return {属性名: [排序后的属性值]}
     */
    public Map<String, List<String>> aggregateAndSort(
            List<SaleAttributeValue> attributeValues) {

        if (attributeValues == null || attributeValues.isEmpty()) {
            return new HashMap<>();
        }

        // 【高级操作】分组 + 去重 + 排序
        return attributeValues.stream()
                .collect(Collectors.groupingBy(
                    SaleAttributeValue::getAttributeName,
                    Collectors.collectingAndThen(
                        Collectors.mapping(
                            SaleAttributeValue::getAttributeValue,
                            Collectors.toSet()
                        ),
                        set -> set.stream()
                            .sorted()
                            .collect(Collectors.toList())
                    )
                ));
    }

    /**
     * 销售属性值实体
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SaleAttributeValue {
        private Long id;
        private Long spuId;
        private Long attributeId;
        private String attributeName;
        private String attributeValue;
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.collection;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ProductAttributeAggregatorTest {

    @Test
    void testAggregateAttributes() {
        List<ProductAttributeAggregator.SaleAttributeValue> values = Arrays.asList(
            new ProductAttributeAggregator.SaleAttributeValue(
                1L, 100L, 10L, "颜色", "陶瓷黑"),
            new ProductAttributeAggregator.SaleAttributeValue(
                2L, 100L, 10L, "颜色", "透明版"),
            new ProductAttributeAggregator.SaleAttributeValue(
                3L, 100L, 11L, "容量", "8GB+128GB"),
            new ProductAttributeAggregator.SaleAttributeValue(
                4L, 100L, 11L, "容量", "12GB+256GB")
        );

        ProductAttributeAggregator aggregator = new ProductAttributeAggregator();
        Map<String, List<String>> result = aggregator.aggregateAttributes(values);

        assertEquals(2, result.size());
        assertTrue(result.containsKey("颜色"));
        assertTrue(result.containsKey("容量"));

        List<String> colors = result.get("颜色");
        assertEquals(2, colors.size());
        assertTrue(colors.contains("陶瓷黑"));
        assertTrue(colors.contains("透明版"));
    }

    @Test
    void testAggregateAttributesWithSet() {
        List<ProductAttributeAggregator.SaleAttributeValue> values = Arrays.asList(
            new ProductAttributeAggregator.SaleAttributeValue(
                1L, 100L, 10L, "颜色", "黑色"),
            new ProductAttributeAggregator.SaleAttributeValue(
                2L, 100L, 10L, "颜色", "黑色"), // 重复值
            new ProductAttributeAggregator.SaleAttributeValue(
                3L, 100L, 10L, "颜色", "白色")
        );

        ProductAttributeAggregator aggregator = new ProductAttributeAggregator();
        Map<String, Set<String>> result = aggregator.aggregateAttributesWithSet(values);

        assertEquals(1, result.size());
        Set<String> colors = result.get("颜色");
        assertEquals(2, colors.size(), "应该去重,只有2个颜色");
        assertTrue(colors.contains("黑色"));
        assertTrue(colors.contains("白色"));
    }
}
```

</details>

### 架构师点评

> **Stream API精髓**:
> - `groupingBy`是数据分组的核心操作
> - 可以组合`mapping`、`filtering`等下游操作
> - `collectingAndThen`允许在收集后进行转换
>
> **实际应用场景**:
> - 商品属性聚合展示
> - 订单按状态分组统计
> - 用户按地区分组
> - 销售数据按时间维度聚合

---

## 练习3: SKU价格区间统计

### 业务场景
商城后台需要统计商品的价格分布情况,如价格区间:`[0-1000: 10件, 1001-5000: 20件, 5001以上: 5件]`,用于数据分析。

### 技术要点
- `Collectors.groupingBy`自定义分类函数
- `Collectors.counting`计数
- `Map`的排序操作
- 业务规则映射

### 思维链

```
SKU列表: [{价格: 500}, {价格: 1500}, {价格: 6000}]
    ↓
价格区间映射: 500 → "0-1000", 1500 → "1001-5000", 6000 → "5001以上"
    ↓
按区间分组计数: {"0-1000": 1, "1001-5000": 1, "5001以上": 1}
    ↓
转换为有序Map返回
```

### 步骤分解

1. 定义价格区间规则
2. 将SKU价格映射到区间
3. 按区间分组计数
4. 按价格区间排序返回

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.collection;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.*;
import java.util.stream.Collectors;

/**
 * SKU价格区间统计器
 * 练习重点: 自定义分组函数 + 计数统计
 */
public class SkuPriceStatistics {

    /**
     * 价格区间定义
     */
    private static final List<PriceRange> PRICE_RANGES = Arrays.asList(
        new PriceRange("0-1000", 0, 1000),
        new PriceRange("1001-5000", 1001, 5000),
        new PriceRange("5001-10000", 5001, 10000),
        new PriceRange("10001以上", 10001, Double.MAX_VALUE)
    );

    /**
     * 统计SKU价格区间分布
     * @param skuList SKU列表
     * @return {价格区间: 数量}
     */
    public Map<String, Long> statisticsPriceRange(List<SkuItem> skuList) {
        if (skuList == null || skuList.isEmpty()) {
            return new LinkedHashMap<>();
        }

        // 【核心操作】按价格区间分组并计数
        return skuList.stream()
                .collect(Collectors.groupingBy(
                    this::getPriceRange,      // 自定义分组函数
                    LinkedHashMap::new,        // 保持插入顺序
                    Collectors.counting()      // 计数
                ));
    }

    /**
     * 获取价格所属区间
     * @param sku SKU商品
     * @return 区间名称
     */
    private String getPriceRange(SkuItem sku) {
        Double price = sku.getPrice();
        if (price == null) {
            return "未知";
        }

        return PRICE_RANGES.stream()
                .filter(range -> price >= range.getMin()
                              && price <= range.getMax())
                .findFirst()
                .map(PriceRange::getName)
                .orElse("其他");
    }

    /**
     * 统计各品牌的平均价格
     * @param skuList SKU列表
     * @return {品牌名: 平均价格}
     */
    public Map<String, Double> statisticsBrandAvgPrice(List<SkuItem> skuList) {
        if (skuList == null || skuList.isEmpty()) {
            return new HashMap<>();
        }

        // 【进阶操作】分组求平均值
        return skuList.stream()
                .filter(sku -> sku.getPrice() != null)
                .collect(Collectors.groupingBy(
                    SkuItem::getBrandName,
                    Collectors.averagingDouble(SkuItem::getPrice)
                ));
    }

    /**
     * 找出每个品牌最贵的商品
     * @param skuList SKU列表
     * @return {品牌名: 最贵商品}
     */
    public Map<String, SkuItem> findMaxPriceByBrand(List<SkuItem> skuList) {
        if (skuList == null || skuList.isEmpty()) {
            return new HashMap<>();
        }

        // 【高级操作】分组后取最大值
        return skuList.stream()
                .collect(Collectors.toMap(
                    SkuItem::getBrandName,  // 键:品牌名
                    sku -> sku,              // 值:SKU本身
                    (existing, replacement) ->
                        existing.getPrice() > replacement.getPrice()
                            ? existing
                            : replacement
                ));
    }

    /**
     * 价格区间
     */
    @Data
    @AllArgsConstructor
    private static class PriceRange {
        private String name;
        private Double min;
        private Double max;
    }

    /**
     * SKU商品项
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SkuItem {
        private Long id;
        private String skuName;
        private Double price;
        private String brandName;
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.collection;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SkuPriceStatisticsTest {

    @Test
    void testStatisticsPriceRange() {
        List<SkuPriceStatistics.SkuItem> skuList = Arrays.asList(
            new SkuPriceStatistics.SkuItem(1L, "商品1", 500.0, "华为"),
            new SkuPriceStatistics.SkuItem(2L, "商品2", 1500.0, "小米"),
            new SkuPriceStatistics.SkuItem(3L, "商品3", 6000.0, "苹果"),
            new SkuPriceStatistics.SkuItem(4L, "商品4", 800.0, "华为"),
            new SkuPriceStatistics.SkuItem(5L, "商品5", 3000.0, "小米")
        );

        SkuPriceStatistics statistics = new SkuPriceStatistics();
        Map<String, Long> result = statistics.statisticsPriceRange(skuList);

        assertEquals(3L, result.get("0-1000"));  // 500, 800
        assertEquals(2L, result.get("1001-5000")); // 1500, 3000
        assertEquals(1L, result.get("5001-10000")); // 6000
    }

    @Test
    void testStatisticsBrandAvgPrice() {
        List<SkuPriceStatistics.SkuItem> skuList = Arrays.asList(
            new SkuPriceStatistics.SkuItem(1L, "商品1", 1000.0, "华为"),
            new SkuPriceStatistics.SkuItem(2L, "商品2", 2000.0, "华为"),
            new SkuPriceStatistics.SkuItem(3L, "商品3", 6000.0, "苹果")
        );

        SkuPriceStatistics statistics = new SkuPriceStatistics();
        Map<String, Double> result = statistics.statisticsBrandAvgPrice(skuList);

        assertEquals(1500.0, result.get("华为"), 0.01);
        assertEquals(6000.0, result.get("苹果"), 0.01);
    }

    @Test
    void testFindMaxPriceByBrand() {
        List<SkuPriceStatistics.SkuItem> skuList = Arrays.asList(
            new SkuPriceStatistics.SkuItem(1L, "商品1", 1000.0, "华为"),
            new SkuPriceStatistics.SkuItem(2L, "商品2", 3000.0, "华为"),
            new SkuPriceStatistics.SkuItem(3L, "商品3", 6000.0, "苹果")
        );

        SkuPriceStatistics statistics = new SkuPriceStatistics();
        Map<String, SkuPriceStatistics.SkuItem> result =
            statistics.findMaxPriceByBrand(skuList);

        assertEquals("商品2", result.get("华为").getSkuName());
        assertEquals(3000.0, result.get("华为").getPrice());
        assertEquals("商品3", result.get("苹果").getSkuName());
    }
}
```

</details>

### 架构师点评

> **统计操作模式**:
> - `counting()`: 计数
> - `summingInt/summingDouble`: 求和
> - `averagingInt/averagingDouble`: 平均值
> - `maxBy/minBy`: 最大/最小值
> - `summarizingInt/summarizingDouble`: 综合统计
>
> **业务价值**:
> 价格区间统计为运营决策提供数据支持,可扩展为:
> - 库存分布统计
> - 销售额分析
> - 用户画像分析

---

## 练习4: 商品列表去重与合并

### 业务场景
从多个渠道(数据库、缓存、外部API)获取的商品数据可能存在重复,需要根据SKU ID去重,并合并相同SKU的不同属性。

### 技术要点
- `Stream.distinct()`基础去重
- `Collectors.toMap`自定义键合并值
- `Collectors.toSet`集合去重
- `Map.merge`合并策略

### 思维链

```
数据源1: [{id:1, name:华为, price:5000, tags:[4G]}]
数据源2: [{id:1, name:华为, price:5000, tags:[5G]}]
数据源3: [{id:2, name:小米, price:3000, tags:[4G]}]
    ↓
合并策略: 相同ID的tags合并
    ↓
结果: [
  {id:1, name:华为, price:5000, tags:[4G, 5G]},
  {id:2, name:小米, price:3000, tags:[4G]}
]
```

### 步骤分解

1. 定义合并策略(相同ID如何合并)
2. 使用`toMap`实现去重和合并
3. 处理冲突情况(价格不一致等)
4. 转换为最终列表

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.collection;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 商品去重合并器
 * 练习重点: toMap合并函数 + 集合合并
 */
public class ProductDeduplicator {

    /**
     * 简单去重: 根据ID去重,保留第一个
     * @param skuList 商品列表
     * @return 去重后的列表
     */
    public List<SkuProduct> deduplicate(List<SkuProduct> skuList) {
        if (skuList == null || skuList.isEmpty()) {
            return new ArrayList<>();
        }

        // 【基础方法】使用TreeMap保持顺序,按ID去重
        return skuList.stream()
                .collect(Collectors.toMap(
                    SkuProduct::getId,   // 键:ID
                    sku -> sku,          // 值:商品本身
                    (existing, replacement) -> existing, // 保留第一个
                    LinkedHashMap::new   // 保持插入顺序
                ))
                .values()
                .stream()
                .collect(Collectors.toList());
    }

    /**
     * 合并去重: 相同ID的商品合并标签
     * @param skuList 商品列表
     * @return 合并后的列表
     */
    public List<SkuProduct> mergeAndDeduplicate(List<SkuProduct> skuList) {
        if (skuList == null || skuList.isEmpty()) {
            return new ArrayList<>();
        }

        // 【核心操作】自定义合并函数
        return skuList.stream()
                .collect(Collectors.toMap(
                    SkuProduct::getId,
                    sku -> new SkuProduct(
                        sku.getId(),
                        sku.getSkuName(),
                        sku.getPrice(),
                        new HashSet<>(sku.getTags()) // 复制标签集合
                    ),
                    (existing, replacement) -> {
                        // 合并策略: 合并标签
                        existing.getTags().addAll(replacement.getTags());
                        return existing;
                    },
                    LinkedHashMap::new
                ))
                .values()
                .stream()
                .collect(Collectors.toList());
    }

    /**
     * 多数据源合并
     * @param sources 多个数据源
     * @return 合并后的列表
     */
    @SafeVarargs
    public final List<SkuProduct> mergeMultipleSources(List<SkuProduct>... sources) {
        if (sources == null || sources.length == 0) {
            return new ArrayList<>();
        }

        // 【高级操作】合并多个数据流
        return Arrays.stream(sources)
                .flatMap(List::stream)  // 扁平化所有列表
                .collect(Collectors.toMap(
                    SkuProduct::getId,
                    sku -> new SkuProduct(
                        sku.getId(),
                        sku.getSkuName(),
                        sku.getPrice(),
                        new HashSet<>(sku.getTags())
                    ),
                    (existing, replacement) -> {
                        existing.getTags().addAll(replacement.getTags());
                        // 如果价格不同,取较低价格
                        if (replacement.getPrice() < existing.getPrice()) {
                            existing.setPrice(replacement.getPrice());
                        }
                        return existing;
                    },
                    LinkedHashMap::new
                ))
                .values()
                .stream()
                .collect(Collectors.toList());
    }

    /**
     * SKU商品
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SkuProduct {
        private Long id;
        private String skuName;
        private Double price;
        private Set<String> tags = new HashSet<>();
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.collection;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ProductDeduplicatorTest {

    @Test
    void testDeduplicate() {
        List<ProductDeduplicator.SkuProduct> skuList = Arrays.asList(
            createSku(1L, "华为", 5000.0, "4G"),
            createSku(1L, "华为", 5000.0, "5G"),  // 重复ID
            createSku(2L, "小米", 3000.0, "4G")
        );

        ProductDeduplicator deduplicator = new ProductDeduplicator();
        List<ProductDeduplicator.SkuProduct> result = deduplicator.deduplicate(skuList);

        assertEquals(2, result.size());
        assertEquals(1, result.get(0).getTags().size()); // 保留第一个,只有4G
    }

    @Test
    void testMergeAndDeduplicate() {
        List<ProductDeduplicator.SkuProduct> skuList = Arrays.asList(
            createSku(1L, "华为", 5000.0, "4G"),
            createSku(1L, "华为", 5000.0, "5G"),  // 重复ID,标签不同
            createSku(2L, "小米", 3000.0, "4G")
        );

        ProductDeduplicator deduplicator = new ProductDeduplicator();
        List<ProductDeduplicator.SkuProduct> result =
            deduplicator.mergeAndDeduplicate(skuList);

        assertEquals(2, result.size());

        // 验证ID=1的商品标签已合并
        ProductDeduplicator.SkuProduct huawei = result.stream()
                .filter(sku -> sku.getId().equals(1L))
                .findFirst()
                .orElse(null);

        assertNotNull(huawei);
        assertEquals(2, huawei.getTags().size());
        assertTrue(huawei.getTags().contains("4G"));
        assertTrue(huawei.getTags().contains("5G"));
    }

    @Test
    void testMergeMultipleSources() {
        List<ProductDeduplicator.SkuProduct> source1 = Arrays.asList(
            createSku(1L, "华为", 5000.0, "4G")
        );

        List<ProductDeduplicator.SkuProduct> source2 = Arrays.asList(
            createSku(1L, "华为", 4800.0, "5G"),  // 价格更低
            createSku(2L, "小米", 3000.0, "4G")
        );

        ProductDeduplicator deduplicator = new ProductDeduplicator();
        List<ProductDeduplicator.SkuProduct> result =
            deduplicator.mergeMultipleSources(source1, source2);

        assertEquals(2, result.size());

        // 验证ID=1的商品:标签合并,价格取低
        ProductDeduplicator.SkuProduct huawei = result.stream()
                .filter(sku -> sku.getId().equals(1L))
                .findFirst()
                .orElse(null);

        assertNotNull(huawei);
        assertEquals(4800.0, huawei.getPrice(), "应该取较低价格");
        assertEquals(2, huawei.getTags().size(), "标签应该合并");
    }

    private ProductDeduplicator.SkuProduct createSku(
            Long id, String name, Double price, String... tags) {
        return new ProductDeduplicator.SkuProduct(
            id, name, price, new HashSet<>(Arrays.asList(tags))
        );
    }
}
```

</details>

### 架构师点评

> **去重策略选择**:
> - `distinct()`: 基于equals/hashCode,适合简单对象
> - `toMap()`: 自定义键,灵活控制合并逻辑
> - `toSet()`: 集合自动去重
>
> **生产环境应用**:
> - 多渠道商品数据整合
> - 价格比价系统(取最低价)
> - 商品标签聚合
> - 库存多仓库合并

---

## 练习5: 批量数据分组处理

### 业务场景
商城系统中,需要批量处理商品数据,如:批量更新价格、批量下架、按分类统计商品数量等。要求高效处理大数据量,避免内存溢出。

### 技术要点
- `Collectors.partitioningBy`分区
- `Collectors.groupingBy`批量分组
- 并行流`parallelStream`
- 批量处理模式

### 思维链

```
商品列表: 10000条数据
    ↓
按价格分区: 高价商品(>5000) | 低价商品(<=5000)
    ↓
按品牌分组: {华为: [商品列表], 小米: [商品列表]}
    ↓
并行处理: 多线程批量更新
    ↓
结果汇总: 处理成功/失败统计
```

### 步骤分解

1. 数据分区或分组
2. 选择串行或并行处理
3. 批量执行业务操作
4. 统计处理结果

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.collection;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * 批量数据处理工具
 * 练习重点: 分区处理 + 并行流 + 批量操作
 */
public class BatchDataProcessor {

    private static final int BATCH_SIZE = 500; // 批处理大小

    /**
     * 按价格分区商品
     * @param skuList 商品列表
     * @param threshold 价格阈值
     * @return {true: 高价商品, false: 低价商品}
     */
    public Map<Boolean, List<SkuData>> partitionByPrice(
            List<SkuData> skuList, Double threshold) {

        if (skuList == null || skuList.isEmpty()) {
            return new HashMap<>();
        }

        // 【核心操作】按条件分区
        return skuList.stream()
                .collect(Collectors.partitioningBy(
                    sku -> sku.getPrice() > threshold
                ));
    }

    /**
     * 按品牌分组并统计数量和总价
     * @param skuList 商品列表
     * @return 品牌统计信息
     */
    public Map<String, BrandStatistics> groupByBrandWithStats(List<SkuData> skuList) {
        if (skuList == null || skuList.isEmpty()) {
            return new HashMap<>();
        }

        // 【高级操作】分组 + 自定义统计
        return skuList.stream()
                .collect(Collectors.groupingBy(
                    SkuData::getBrandName,
                    Collectors.collectingAndThen(
                        Collectors.toList(),
                        list -> {
                            BrandStatistics stats = new BrandStatistics();
                            stats.setBrandName(list.get(0).getBrandName());
                            stats.setCount(list.size());
                            stats.setTotalPrice(
                                list.stream()
                                    .mapToDouble(SkuData::getPrice)
                                    .sum()
                            );
                            stats.setAvgPrice(
                                stats.getTotalPrice() / stats.getCount()
                            );
                            return stats;
                        }
                    )
                ));
    }

    /**
     * 批量处理商品(分批执行)
     * @param skuList 商品列表
     * @param processor 处理器
     * @param <T> 处理结果类型
     * @return 处理结果列表
     */
    public <T> List<T> processInBatch(
            List<SkuData> skuList,
            Function<List<SkuData>, List<T>> processor) {

        if (skuList == null || skuList.isEmpty()) {
            return new ArrayList<>();
        }

        List<T> results = new ArrayList<>();

        // 【批量处理】分批执行,避免内存溢出
        for (int i = 0; i < skuList.size(); i += BATCH_SIZE) {
            int end = Math.min(i + BATCH_SIZE, skuList.size());
            List<SkuData> batch = skuList.subList(i, end);

            List<T> batchResult = processor.apply(batch);
            results.addAll(batchResult);
        }

        return results;
    }

    /**
     * 并行批量处理
     * @param skuList 商品列表
     * @param processor 处理器
     * @return 处理结果
     */
    public ProcessResult parallelProcess(
            List<SkuData> skuList,
            Consumer<SkuData> processor) {

        if (skuList == null || skuList.isEmpty()) {
            return new ProcessResult(0, 0);
        }

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        // 【并行处理】使用并行流提高处理效率
        skuList.parallelStream()
                .forEach(sku -> {
                    try {
                        processor.accept(sku);
                        successCount.incrementAndGet();
                    } catch (Exception e) {
                        failCount.incrementAndGet();
                    }
                });

        return new ProcessResult(successCount.get(), failCount.get());
    }

    /**
     * 多级分组: 先按品牌,再按价格区间
     * @param skuList 商品列表
     * @return {品牌: {价格区间: [商品列表]}}
     */
    public Map<String, Map<String, List<SkuData>>> multiLevelGrouping(
            List<SkuData> skuList) {

        if (skuList == null || skuList.isEmpty()) {
            return new HashMap<>();
        }

        // 【多级分组】groupingBy嵌套
        return skuList.stream()
                .collect(Collectors.groupingBy(
                    SkuData::getBrandName,
                    Collectors.groupingBy(this::getPriceRange)
                ));
    }

    private String getPriceRange(SkuData sku) {
        Double price = sku.getPrice();
        if (price < 1000) return "低价";
        if (price < 5000) return "中价";
        return "高价";
    }

    /**
     * SKU数据
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SkuData {
        private Long id;
        private String skuName;
        private Double price;
        private String brandName;
    }

    /**
     * 品牌统计信息
     */
    @Data
    public static class BrandStatistics {
        private String brandName;
        private Integer count;
        private Double totalPrice;
        private Double avgPrice;
    }

    /**
     * 处理结果
     */
    @Data
    @AllArgsConstructor
    public static class ProcessResult {
        private Integer successCount;
        private Integer failCount;
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.collection;

import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class BatchDataProcessorTest {

    @Test
    void testPartitionByPrice() {
        List<BatchDataProcessor.SkuData> skuList = Arrays.asList(
            createSku(1L, "商品1", 800.0, "华为"),
            createSku(2L, "商品2", 6000.0, "小米"),
            createSku(3L, "商品3", 3000.0, "华为")
        );

        BatchDataProcessor processor = new BatchDataProcessor();
        Map<Boolean, List<BatchDataProcessor.SkuData>> result =
            processor.partitionByPrice(skuList, 1000.0);

        assertEquals(1, result.get(true).size());  // > 1000
        assertEquals(2, result.get(false).size()); // <= 1000
    }

    @Test
    void testGroupByBrandWithStats() {
        List<BatchDataProcessor.SkuData> skuList = Arrays.asList(
            createSku(1L, "商品1", 1000.0, "华为"),
            createSku(2L, "商品2", 2000.0, "华为"),
            createSku(3L, "商品3", 6000.0, "苹果")
        );

        BatchDataProcessor processor = new BatchDataProcessor();
        Map<String, BatchDataProcessor.BrandStatistics> result =
            processor.groupByBrandWithStats(skuList);

        assertEquals(2, result.size());

        BatchDataProcessor.BrandStatistics huaweiStats = result.get("华为");
        assertEquals(2, huaweiStats.getCount());
        assertEquals(3000.0, huaweiStats.getTotalPrice());
        assertEquals(1500.0, huaweiStats.getAvgPrice());
    }

    @Test
    void testParallelProcess() {
        List<BatchDataProcessor.SkuData> skuList = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            skuList.add(createSku((long) i, "商品" + i, 1000.0, "品牌"));
        }

        BatchDataProcessor processor = new BatchDataProcessor();
        AtomicInteger processedCount = new AtomicInteger(0);

        BatchDataProcessor.ProcessResult result =
            processor.parallelProcess(skuList, sku -> {
                processedCount.incrementAndGet();
            });

        assertEquals(100, result.getSuccessCount());
        assertEquals(0, result.getFailCount());
    }

    @Test
    void testMultiLevelGrouping() {
        List<BatchDataProcessor.SkuData> skuList = Arrays.asList(
            createSku(1L, "商品1", 500.0, "华为"),   // 低价
            createSku(2L, "商品2", 3000.0, "华为"),  // 中价
            createSku(3L, "商品3", 6000.0, "小米")   // 高价
        );

        BatchDataProcessor processor = new BatchDataProcessor();
        Map<String, Map<String, List<BatchDataProcessor.SkuData>>> result =
            processor.multiLevelGrouping(skuList);

        assertEquals(2, result.size());
        assertEquals(2, result.get("华为").size()); // 低价和中价
        assertEquals(1, result.get("小米").size()); // 高价
    }

    private BatchDataProcessor.SkuData createSku(
            Long id, String name, Double price, String brand) {
        return new BatchDataProcessor.SkuData(id, name, price, brand);
    }
}
```

</details>

### 架构师点评

> **批量处理最佳实践**:
> 1. **分批大小选择**: 根据内存和处理能力选择合适批次
> 2. **并行流使用场景**: CPU密集型任务,数据量大,无顺序要求
> 3. **异常处理**: 记录失败原因,不影响其他数据处理
> 4. **进度监控**: 大批量处理需提供进度反馈
>
> **性能优化建议**:
> - 数据库批量操作: 使用`saveBatch`、`updateBatchById`
> - 网络请求: 合并请求,减少IO次数
> - 内存管理: 及时清理中间结果
> - 监控指标: 记录处理时间、成功率

---

## 总结

本章节通过5个实战练习,深入讲解了Java集合与Stream API在商城项目中的应用:

| 练习 | 核心技术 | 业务场景 | 难度 |
|------|---------|---------|------|
| 1. 分类树构建 | Map分组 + 递归 | 三级分类展示 | ⭐⭐⭐ |
| 2. 属性聚合 | groupingBy + mapping | 商品属性展示 | ⭐⭐ |
| 3. 价格统计 | 自定义分组函数 | 数据分析 | ⭐⭐⭐ |
| 4. 去重合并 | toMap + 合并函数 | 多数据源整合 | ⭐⭐⭐⭐ |
| 5. 批量处理 | 分区 + 并行流 | 大数据处理 | ⭐⭐⭐⭐ |

### 核心知识点总结

```java
// 1. 分组操作
Collectors.groupingBy(分类函数)
Collectors.groupingBy(分类函数, 下游收集器)
Collectors.partitioningBy(谓词)

// 2. 转换操作
Collectors.mapping(映射函数, 下游收集器)
Collectors.collectingAndThen(收集器, 转换函数)

// 3. 聚合操作
Collectors.counting()
Collectors.summingInt/Double()
Collectors.averagingInt/Double()
Collectors.maxBy/minBy()

// 4. 集合操作
Collectors.toList()
Collectors.toSet()
Collectors.toMap(键函数, 值函数, 合并函数)

// 5. 并行处理
stream().parallel()
parallelStream()
```

### 进阶学习路径

1. **性能优化**: 学习Stream底层实现原理
2. **自定义收集器**: 实现`Collector`接口
3. **响应式编程**: 学习Reactor/Project Reactor
4. **大数据处理**: 学习Spark Streaming/Flink
