# MyBatis-Plus条件构造器实战练习

> **编写说明**: 本文档基于云商城项目实际业务场景,由20年Java架构经验的后端架构师编写
> **适用场景**: 商品查询、条件筛选、数据统计、批量操作等核心业务
> **前置知识**: MyBatis基础、Lambda表达式、SQL基础

---

## 练习1: 商品多条件动态查询

### 业务场景
商城前台商品列表页支持多种筛选条件:商品名称模糊搜索、品牌筛选、分类筛选、价格区间、排序方式等。需要构建灵活的条件构造器,支持动态条件拼接。

### 技术要点
- `LambdaQueryWrapper`基础用法
- 条件判断与动态拼接
- `like`、`eq`、`between`等条件方法
- `orderBy`排序

### 思维链

```
接收查询参数DTO
    ↓
参数非空判断
    ├─ 商品名称非空 → 拼接like条件
    ├─ 品牌ID非空 → 拼接eq条件
    ├─ 价格区间非空 → 拼接between条件
    └─ 排序字段非空 → 拼接orderBy条件
    ↓
执行查询
    ↓
返回分页结果
```

### 步骤分解

1. 创建`LambdaQueryWrapper`实例
2. 根据参数非空判断,动态拼接条件
3. 添加排序规则
4. 执行分页查询
5. 返回结果

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.mp;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import itcast.cloud.mall.services.product.service.ISkuInfoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 商品查询服务
 * 练习重点: LambdaQueryWrapper动态条件拼接
 */
@Service
public class ProductQueryService {

    @Autowired
    private ISkuInfoService skuInfoService;

    /**
     * 多条件动态查询商品
     * @param queryDTO 查询参数
     * @return 分页结果
     */
    public Page<SkuInfo> queryProducts(ProductQueryDTO queryDTO) {
        // 【步骤1】创建Lambda条件构造器
        LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();

        // 【步骤2】动态拼接查询条件

        // 2.1 商品名称模糊查询
        if (StringUtils.hasText(queryDTO.getProductName())) {
            queryWrapper.like(SkuInfo::getSkuName, queryDTO.getProductName());
        }

        // 2.2 品牌ID精准查询
        if (queryDTO.getBrandId() != null) {
            queryWrapper.eq(SkuInfo::getBrandId, queryDTO.getBrandId());
        }

        // 2.3 分类ID查询
        if (queryDTO.getCategoryId() != null) {
            queryWrapper.eq(SkuInfo::getCategoryId, queryDTO.getCategoryId());
        }

        // 2.4 价格区间查询
        if (queryDTO.getMinPrice() != null && queryDTO.getMaxPrice() != null) {
            queryWrapper.between(SkuInfo::getPrice,
                queryDTO.getMinPrice(), queryDTO.getMaxPrice());
        } else if (queryDTO.getMinPrice() != null) {
            queryWrapper.ge(SkuInfo::getPrice, queryDTO.getMinPrice());
        } else if (queryDTO.getMaxPrice() != null) {
            queryWrapper.le(SkuInfo::getPrice, queryDTO.getMaxPrice());
        }

        // 2.5 商品状态(默认查正常商品)
        queryWrapper.eq(SkuInfo::getStatus, 0);

        // 【步骤3】排序条件
        if ("price_asc".equals(queryDTO.getSort())) {
            queryWrapper.orderByAsc(SkuInfo::getPrice);
        } else if ("price_desc".equals(queryDTO.getSort())) {
            queryWrapper.orderByDesc(SkuInfo::getPrice);
        } else {
            // 默认按ID降序
            queryWrapper.orderByDesc(SkuInfo::getId);
        }

        // 【步骤4】指定查询字段(优化性能)
        queryWrapper.select(
            SkuInfo::getId,
            SkuInfo::getSkuName,
            SkuInfo::getPrice,
            SkuInfo::getSkuDefaultImg,
            SkuInfo::getBrandName
        );

        // 【步骤5】执行分页查询
        Page<SkuInfo> page = new Page<>(
            queryDTO.getPageNum(),
            queryDTO.getPageSize()
        );

        return skuInfoService.page(page, queryWrapper);
    }

    /**
     * 查询参数DTO
     */
    public static class ProductQueryDTO {
        private String productName;
        private Long brandId;
        private Long categoryId;
        private Double minPrice;
        private Double maxPrice;
        private String sort;
        private Integer pageNum = 1;
        private Integer pageSize = 10;

        // getter/setter省略
        public String getProductName() { return productName; }
        public void setProductName(String productName) { this.productName = productName; }
        public Long getBrandId() { return brandId; }
        public void setBrandId(Long brandId) { this.brandId = brandId; }
        public Long getCategoryId() { return categoryId; }
        public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
        public Double getMinPrice() { return minPrice; }
        public void setMinPrice(Double minPrice) { this.minPrice = minPrice; }
        public Double getMaxPrice() { return maxPrice; }
        public void setMaxPrice(Double maxPrice) { this.maxPrice = maxPrice; }
        public String getSort() { return sort; }
        public void setSort(String sort) { this.sort = sort; }
        public Integer getPageNum() { return pageNum; }
        public void setPageNum(Integer pageNum) { this.pageNum = pageNum; }
        public Integer getPageSize() { return pageSize; }
        public void setPageSize(Integer pageSize) { this.pageSize = pageSize; }
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.mp;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.services.product.ProductServiceApplication;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = ProductServiceApplication.class)
class ProductQueryServiceTest {

    @Autowired
    private ProductQueryService productQueryService;

    @Test
    void testQueryProductsWithName() {
        ProductQueryService.ProductQueryDTO dto = new ProductQueryService.ProductQueryDTO();
        dto.setProductName("iPhone");
        dto.setPageNum(1);
        dto.setPageSize(10);

        Page<SkuInfo> result = productQueryService.queryProducts(dto);

        assertNotNull(result);
        System.out.println("总记录数: " + result.getTotal());
        result.getRecords().forEach(sku -> {
            assertTrue(sku.getSkuName().contains("iPhone"));
            System.out.println(sku.getSkuName());
        });
    }

    @Test
    void testQueryProductsWithPriceRange() {
        ProductQueryService.ProductQueryDTO dto = new ProductQueryService.ProductQueryDTO();
        dto.setMinPrice(1000.0);
        dto.setMaxPrice(5000.0);
        dto.setSort("price_asc");
        dto.setPageNum(1);
        dto.setPageSize(10);

        Page<SkuInfo> result = productQueryService.queryProducts(dto);

        assertNotNull(result);
        result.getRecords().forEach(sku -> {
            assertTrue(sku.getPrice() >= 1000.0);
            assertTrue(sku.getPrice() <= 5000.0);
        });
    }

    @Test
    void testQueryProductsWithBrandAndCategory() {
        ProductQueryService.ProductQueryDTO dto = new ProductQueryService.ProductQueryDTO();
        dto.setBrandId(1L);
        dto.setCategoryId(61L);
        dto.setPageNum(1);
        dto.setPageSize(10);

        Page<SkuInfo> result = productQueryService.queryProducts(dto);

        assertNotNull(result);
        result.getRecords().forEach(sku -> {
            assertEquals(1L, sku.getBrandId());
            assertEquals(61L, sku.getCategoryId());
        });
    }
}
```

</details>

### 架构师点评

> **条件构造器精髓**:
> - 使用Lambda方式,避免字段名硬编码
> - 动态条件必须判空,避免NPE
> - 合理使用`select`指定字段,提升性能
> - 索引字段优先,避免全表扫描
>
> **性能优化建议**:
> 1. 组合索引设计: (status, category_id, brand_id)
> 2. 价格区间查询使用索引: (price)
> 3. 避免SELECT *,只查必要字段
> 4. 深分页优化: 使用游标分页

---

## 练习2: 三级分类递归查询

### 业务场景
商品分类支持三级结构(一级→二级→三级)。查询时需要:
- 根据二级分类ID,查询所有三级分类ID
- 根据一级分类ID,递归查询所有二、三级分类ID
- 用于商品列表的分类筛选

### 技术要点
- `in`批量查询
- `LambdaQueryChainWrapper`链式调用
- Stream API配合使用
- 数据库查询优化

### 思维链

```
一级分类ID (如:电子产品)
    ↓
查询二级分类: [手机, 电脑]
    ↓
查询三级分类: [智能手机, 功能机, 笔记本, 台式机]
    ↓
合并所有三级分类ID: [111, 112, 121, 122]
    ↓
用于商品查询: WHERE category_id IN (111, 112, 121, 122)
```

### 步骤分解

1. 查询指定父ID下的所有子分类
2. 递归查询子分类的子分类
3. 使用Stream API收集所有ID
4. 返回ID列表用于商品查询

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.mp;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import itcast.cloud.mall.services.product.domain.entity.Category;
import itcast.cloud.mall.services.product.service.ICategoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 分类查询服务
 * 练习重点: in条件查询 + 递归查询 + Stream API
 */
@Service
public class CategoryQueryService {

    @Autowired
    private ICategoryService categoryService;

    /**
     * 查询指定父分类下的所有子分类
     * @param parentId 父分类ID
     * @return 子分类列表
     */
    public List<Category> listChildren(Integer parentId) {
        // 【核心操作】使用eq条件查询子分类
        LambdaQueryWrapper<Category> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(Category::getParentId, parentId);

        return categoryService.list(queryWrapper);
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
                .collect(Collectors.toList());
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
                .collect(Collectors.toList());

        // 【步骤3】查询所有二级分类下的三级分类
        return secondIds.stream()
                .flatMap(secondId -> {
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
        if (parentIds == null || parentIds.isEmpty()) {
            return new ArrayList<>();
        }

        // 【核心操作】使用in批量查询
        LambdaQueryWrapper<Category> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.in(Category::getParentId, parentIds);

        return categoryService.list(queryWrapper);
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
    public static class CategoryTree {
        private Integer id;
        private String name;
        private Integer parentId;
        private List<CategoryTree> children;

        // getter/setter
        public Integer getId() { return id; }
        public void setId(Integer id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public Integer getParentId() { return parentId; }
        public void setParentId(Integer parentId) { this.parentId = parentId; }
        public List<CategoryTree> getChildren() { return children; }
        public void setChildren(List<CategoryTree> children) { this.children = children; }
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.mp;

import itcast.cloud.mall.services.product.ProductServiceApplication;
import itcast.cloud.mall.services.product.domain.entity.Category;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = ProductServiceApplication.class)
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
```

</details>

### 架构师点评

> **IN查询优化**:
> - IN列表不宜过大(建议<1000),否则分批查询
> - 确保IN字段有索引
> - 使用`select`只查必要字段
>
> **递归查询注意事项**:
> 1. 控制递归深度,避免栈溢出
> 2. 考虑使用缓存存储分类树
> 3. 大数据量时,建议一次性查全表后在内存构建
> 4. 分类数据变化频率低,适合缓存

---

## 练习3: 商品批量更新与删除

### 业务场景
商城后台需要支持:
- 批量上架/下架商品
- 批量修改商品价格
- 批量修改商品库存
- 批量逻辑删除商品

### 技术要点
- `LambdaUpdateWrapper`更新构造器
- `update`批量更新
- `updateById`单个更新
- 逻辑删除配置

### 思维链

```
批量操作请求
    ↓
参数校验(ID列表非空)
    ↓
构建UpdateWrapper
    ↓
设置更新字段和条件
    ↓
执行批量更新
    ↓
返回影响行数
```

### 步骤分解

1. 创建`LambdaUpdateWrapper`
2. 使用`set`设置更新字段
3. 使用`in`指定更新范围
4. 执行更新操作

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.mp;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import itcast.cloud.mall.services.product.service.ISkuInfoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 商品批量操作服务
 * 练习重点: LambdaUpdateWrapper批量更新
 */
@Service
public class ProductBatchService {

    @Autowired
    private ISkuInfoService skuInfoService;

    /**
     * 批量上架商品
     * @param skuIds 商品ID列表
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean batchOnline(List<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return false;
        }

        // 【核心操作】构建更新条件
        LambdaUpdateWrapper<SkuInfo> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.in(SkuInfo::getId, skuIds)    // 更新范围
                     .set(SkuInfo::getStatus, 0);    // 设置状态为上架

        return skuInfoService.update(updateWrapper);
    }

    /**
     * 批量下架商品
     * @param skuIds 商品ID列表
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean batchOffline(List<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return false;
        }

        // 【核心操作】状态设置为下架(1)
        LambdaUpdateWrapper<SkuInfo> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.in(SkuInfo::getId, skuIds)
                     .set(SkuInfo::getStatus, 1);

        return skuInfoService.update(updateWrapper);
    }

    /**
     * 批量修改商品价格
     * @param skuIds 商品ID列表
     * @param price 新价格
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean batchUpdatePrice(List<Long> skuIds, Double price) {
        if (skuIds == null || skuIds.isEmpty() || price == null) {
            return false;
        }

        LambdaUpdateWrapper<SkuInfo> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.in(SkuInfo::getId, skuIds)
                     .set(SkuInfo::getPrice, price);

        return skuInfoService.update(updateWrapper);
    }

    /**
     * 批量修改商品库存
     * @param skuIds 商品ID列表
     * @param num 库存数量
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean batchUpdateStock(List<Long> skuIds, Integer num) {
        if (skuIds == null || skuIds.isEmpty() || num == null) {
            return false;
        }

        LambdaUpdateWrapper<SkuInfo> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.in(SkuInfo::getId, skuIds)
                     .set(SkuInfo::getNum, num);

        return skuInfoService.update(updateWrapper);
    }

    /**
     * 按分类批量下架商品
     * @param categoryId 分类ID
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean offlineByCategory(Long categoryId) {
        if (categoryId == null) {
            return false;
        }

        // 【高级操作】按条件批量更新
        LambdaUpdateWrapper<SkuInfo> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.eq(SkuInfo::getCategoryId, categoryId)
                     .set(SkuInfo::getStatus, 1);

        return skuInfoService.update(updateWrapper);
    }

    /**
     * 批量逻辑删除商品
     * 注意: 需要配置逻辑删除字段
     * @param skuIds 商品ID列表
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean batchDelete(List<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return false;
        }

        // 【逻辑删除】配置@TableLogic后,remove会自动转换为UPDATE
        return skuInfoService.removeByIds(skuIds);
    }

    /**
     * 批量更新:库存+价格组合更新
     * @param skuIds 商品ID列表
     * @param price 价格
     * @param num 库存
     * @return 是否成功
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean batchUpdatePriceAndStock(List<Long> skuIds,
                                             Double price, Integer num) {
        if (skuIds == null || skuIds.isEmpty()) {
            return false;
        }

        // 【高级操作】同时更新多个字段
        LambdaUpdateWrapper<SkuInfo> updateWrapper = new LambdaUpdateWrapper<>();
        updateWrapper.in(SkuInfo::getId, skuIds)
                     .set(SkuInfo::getPrice, price)
                     .set(SkuInfo::getNum, num);

        return skuInfoService.update(updateWrapper);
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.mp;

import itcast.cloud.mall.services.product.ProductServiceApplication;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import itcast.cloud.mall.services.product.service.ISkuInfoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = ProductServiceApplication.class)
class ProductBatchServiceTest {

    @Autowired
    private ProductBatchService productBatchService;

    @Autowired
    private ISkuInfoService skuInfoService;

    @Test
    void testBatchOnline() {
        // 先下架
        List<Long> skuIds = Arrays.asList(1L, 2L);
        productBatchService.batchOffline(skuIds);

        // 测试上架
        boolean result = productBatchService.batchOnline(skuIds);

        assertTrue(result);

        // 验证状态
        List<SkuInfo> skuList = skuInfoService.listByIds(skuIds);
        skuList.forEach(sku -> assertEquals(0, sku.getStatus()));
    }

    @Test
    void testBatchOffline() {
        List<Long> skuIds = Arrays.asList(1L, 2L);

        boolean result = productBatchService.batchOffline(skuIds);

        assertTrue(result);

        // 验证状态
        List<SkuInfo> skuList = skuInfoService.listByIds(skuIds);
        skuList.forEach(sku -> assertEquals(1, sku.getStatus()));

        // 恢复上架
        productBatchService.batchOnline(skuIds);
    }

    @Test
    void testBatchUpdatePrice() {
        List<Long> skuIds = Arrays.asList(1L, 2L);
        Double newPrice = 9999.99;

        boolean result = productBatchService.batchUpdatePrice(skuIds, newPrice);

        assertTrue(result);

        // 验证价格
        List<SkuInfo> skuList = skuInfoService.listByIds(skuIds);
        skuList.forEach(sku -> assertEquals(newPrice, sku.getPrice()));
    }

    @Test
    void testBatchUpdatePriceAndStock() {
        List<Long> skuIds = Arrays.asList(1L, 2L);
        Double price = 8888.88;
        Integer num = 100;

        boolean result = productBatchService.batchUpdatePriceAndStock(
            skuIds, price, num
        );

        assertTrue(result);

        // 验证价格和库存
        List<SkuInfo> skuList = skuInfoService.listByIds(skuIds);
        skuList.forEach(sku -> {
            assertEquals(price, sku.getPrice());
            assertEquals(num, sku.getNum());
        });
    }

    @Test
    void testOfflineByCategory() {
        Long categoryId = 61L;

        boolean result = productBatchService.offlineByCategory(categoryId);

        assertTrue(result);

        // 验证该分类下商品都已下架
        // 实际测试时需要查询验证
    }
}
```

</details>

### 架构师点评

> **批量更新最佳实践**:
> 1. **事务控制**: 批量操作必须加`@Transactional`
> 2. **分批处理**: 大批量操作建议分批(如每批500条)
> 3. **索引优化**: 更新条件字段必须有索引
> 4. **锁机制**: 注意行锁范围,避免锁表
>
> **UpdateWrapper vs Entity更新**:
> - `updateById`: 需要先查询,适合少量更新
> - `UpdateWrapper`: 直接构建条件,适合批量更新
> - 性能: UpdateWrapper更优,减少一次查询

---

## 练习4: 聚合查询与统计

### 业务场景
商城后台数据统计模块需要:
- 统计各品牌商品数量
- 统计各价格区间商品分布
- 统计各分类商品数量
- 计算平均价格、最高/最低价格

### 技术要点
- `select`指定聚合字段
- `groupBy`分组
- `listMaps`返回Map结果
- 自定义SQL片段

### 思维链

```
原始数据: SKU商品表
    ↓
聚合函数: COUNT, SUM, AVG, MAX, MIN
    ↓
分组维度: 品牌、分类、价格区间
    ↓
返回结果: Map<String, Object>
```

### 步骤分解

1. 构建查询条件
2. 使用`select`指定聚合字段
3. 使用`groupBy`分组
4. 执行`listMaps`查询
5. 解析Map结果

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.mp;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import itcast.cloud.mall.services.product.service.ISkuInfoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 商品统计服务
 * 练习重点: 聚合查询 + groupBy + last()用法详解
 *
 * ==================== 核心API解析 ====================
 *
 * 1. listMaps(): 返回 List<Map<String, Object>>
 *    - 每条记录转为Map，key为数据库字段名(非Java属性名)
 *    - 适用于聚合查询，不需要映射到实体类
 *    - 示例: SELECT brand_name, COUNT(*) FROM sku_info
 *      返回: [{brand_name="Apple", count(*)=10}, ...]
 *
 * 2. getMap(): 返回单条记录 Map<String, Object>
 *    - 只返回第一条记录
 *    - 适用于聚合统计返回单条结果的场景
 *    - 示例: SELECT COUNT(*), AVG(price) FROM sku_info
 *      返回: {count(*)=100, avg(price)=5999.0}
 *
 * 3. last(String sql): 追加SQL片段到查询末尾
 *    - 直接拼接到SQL末尾，不经过MyBatis-Plus处理
 *    - 有SQL注入风险，不要用于用户输入
 *    - ⚠️ 重要: last()是追加，不是替换！会保留Wrapper已构建的SQL
 *    - 常用于: LIMIT子句、ORDER BY固定值
 *    - 错误用法: last("SELECT ...") 会追加到已有SELECT后面，造成语法错误
 *    - 正确用法: last("LIMIT 10")
 *
 * 4. select(): 指定查询字段
 *    - 可以传入Lambda字段引用
 *    - 也可以传入聚合函数字符串(推荐用于聚合查询)
 *    - 示例: select("COUNT(*) as total", "AVG(price) as avgPrice")
 *
 * ==================== 聚合查询两种方式 ====================
 *
 * 方式1: select() + 字符串聚合函数 (推荐)
 *   wrapper.select("COUNT(*) as total", "AVG(price) as avg")
 *          .eq(SkuInfo::getStatus, 0);
 *
 * 方式2: last() + LIMIT (适合分页优化)
 *   wrapper.eq(SkuInfo::getStatus, 0)
 *          .last("LIMIT 10");
 */
@Service
public class ProductStatisticsService {

    @Autowired
    private ISkuInfoService skuInfoService;

    /**
     * 统计各品牌商品数量
     *
     * 【方式1】QueryWrapper + 聚合函数 + groupBy()
     * 注意: LambdaQueryWrapper不支持字符串select，聚合查询需用QueryWrapper
     *
     * @return {品牌名: 数量}
     */
    public Map<String, Long> countByBrand() {
        QueryWrapper<SkuInfo> queryWrapper = new QueryWrapper<>();

        // 生成的SQL: SELECT brand_name, COUNT(*) as cnt FROM sku_info WHERE deleted=0 GROUP BY brand_name
        queryWrapper.select("brand_name", "COUNT(*) as cnt");
        queryWrapper.groupBy("brand_name");

        // listMaps返回: [{brand_name="Apple", cnt=10}, ...]
        // Map的key是数据库字段名或别名
        List<Map<String, Object>> maps = skuInfoService.listMaps(queryWrapper);

        return maps.stream()
                .filter(map -> map.get("brand_name") != null)
                .collect(Collectors.toMap(
                        map -> (String) map.get("brand_name"),
                        map -> ((Number) map.get("cnt")).longValue(),
                        (v1, v2) -> v1
                ));
    }

    /**
     * 计算价格统计信息
     *
     * 【方式1】QueryWrapper + 字符串聚合函数
     * QueryWrapper支持字符串参数，适合聚合查询
     */
    public PriceStatistics getPriceStatistics() {
        // 使用QueryWrapper，支持字符串select
        QueryWrapper<SkuInfo> queryWrapper = new QueryWrapper<>();

        // 【正确用法】QueryWrapper.select()传入聚合函数字符串
        // 生成的SQL: SELECT COUNT(*) as total, AVG(price) as avgPrice, ... FROM sku_info WHERE status=0 AND deleted=0
        queryWrapper.select(
                "COUNT(*) as total",
                "AVG(price) as avgPrice",
                "MAX(price) as maxPrice",
                "MIN(price) as minPrice"
        );
        queryWrapper.eq("status", 0);

        // getMap返回单条记录: {total=100, avgPrice=5999.0, maxPrice=9999.0, minPrice=999.0}
        Map<String, Object> map = skuInfoService.getMap(queryWrapper);

        if (map == null) {
            return new PriceStatistics();
        }

        PriceStatistics stats = new PriceStatistics();
        // 注意: 使用as指定的别名作为key
        stats.setTotal(((Number) map.get("total")).longValue());
        stats.setAvgPrice((Double) map.get("avgPrice"));
        stats.setMaxPrice((Double) map.get("maxPrice"));
        stats.setMinPrice((Double) map.get("minPrice"));

        return stats;
    }

    /**
     * 统计各分类商品数量
     *
     * @return {分类名: 数量}
     */
    public Map<String, Long> countByCategory() {
        QueryWrapper<SkuInfo> queryWrapper = new QueryWrapper<>();
        queryWrapper.select("category_name", "COUNT(*) as cnt")
                .eq("status", 0)
                .groupBy("category_name");

        List<Map<String, Object>> maps = skuInfoService.listMaps(queryWrapper);

        return maps.stream()
                .filter(map -> map.get("category_name") != null)
                .collect(Collectors.toMap(
                        map -> (String) map.get("category_name"),
                        map -> ((Number) map.get("cnt")).longValue(),
                        (v1, v2) -> v1
                ));
    }

    /**
     * 统计各品牌平均价格
     *
     * 【方式1】QueryWrapper + 字符串聚合函数 + groupBy()
     *
     * @return {品牌名: 平均价格}
     */
    public Map<String, Double> avgPriceByBrand() {
        QueryWrapper<SkuInfo> queryWrapper = new QueryWrapper<>();

        // 【正确用法】QueryWrapper支持字符串聚合函数
        // 生成的SQL: SELECT brand_name, AVG(price) as avgPrice FROM sku_info WHERE status=0 AND deleted=0 GROUP BY brand_name
        queryWrapper.select(
                "brand_name",
                "AVG(price) as avgPrice"
        );
        queryWrapper.eq("status", 0);
        queryWrapper.groupBy("brand_name");

        List<Map<String, Object>> maps = skuInfoService.listMaps(queryWrapper);

        return maps.stream()
                .filter(map -> map.get("brand_name") != null)
                .collect(Collectors.toMap(
                        map -> (String) map.get("brand_name"),
                        map -> (Double) map.get("avgPrice"),
                        (v1, v2) -> v1
                ));
    }

    /**
     * 统计库存分布
     *
     * 【方式1】QueryWrapper + CASE WHEN表达式
     */
    public Map<String, Long> stockDistribution() {
        QueryWrapper<SkuInfo> queryWrapper = new QueryWrapper<>();

        // 【正确用法】QueryWrapper.select传入CASE WHEN表达式
        queryWrapper.select(
                "CASE " +
                "  WHEN num < 10 THEN '低库存' " +
                "  WHEN num < 100 THEN '正常库存' " +
                "  ELSE '充足库存' " +
                "END as stockLevel",
                "COUNT(*) as count"
        );
        queryWrapper.eq("status", 0);
        queryWrapper.groupBy("stockLevel");

        List<Map<String, Object>> maps = skuInfoService.listMaps(queryWrapper);

        return maps.stream()
                .filter(map -> map.get("stockLevel") != null)
            .collect(Collectors.toMap(
                map -> (String) map.get("stockLevel"),
                map -> ((Number) map.get("count")).longValue(),
                (v1, v2) -> v1
            ));
    }

    /**
     * last()方法的正确使用示例
     *
     * last()用于追加SQL片段到查询末尾，常用于LIMIT
     */
    public List<SkuInfo> lastExample() {
        LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();

        // 【正确用法】last追加LIMIT子句
        // 生成SQL: SELECT * FROM sku_info WHERE status=0 AND deleted=0 ORDER BY id DESC LIMIT 10
        queryWrapper.eq(SkuInfo::getStatus, 0)
                .orderByDesc(SkuInfo::getId)
                .last("LIMIT 10");  // 追加LIMIT到SQL末尾

        return skuInfoService.list(queryWrapper);
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.mp;

import itcast.cloud.mall.services.product.ProductServiceApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = ProductServiceApplication.class)
class ProductStatisticsServiceTest {

    @Autowired
    private ProductStatisticsService statisticsService;

    @Test
    void testCountByBrand() {
        Map<String, Long> result = statisticsService.countByBrand();

        assertNotNull(result);
        System.out.println("各品牌商品数量:");
        result.forEach((brand, count) -> {
            System.out.println(brand + ": " + count);
            assertTrue(count >= 0);
        });
    }

    @Test
    void testCountByCategory() {
        Map<String, Long> result = statisticsService.countByCategory();

        assertNotNull(result);
        System.out.println("各分类商品数量:");
        result.forEach((category, count) -> {
            System.out.println(category + ": " + count);
        });
    }

    @Test
    void testGetPriceStatistics() {
        ProductStatisticsService.PriceStatistics stats =
            statisticsService.getPriceStatistics();

        assertNotNull(stats);
        System.out.println("价格统计:");
        System.out.println("商品总数: " + stats.getTotal());
        System.out.println("平均价格: " + stats.getAvgPrice());
        System.out.println("最高价格: " + stats.getMaxPrice());
        System.out.println("最低价格: " + stats.getMinPrice());

        assertTrue(stats.getTotal() >= 0);
    }

    @Test
    void testAvgPriceByBrand() {
        Map<String, Double> result = statisticsService.avgPriceByBrand();

        assertNotNull(result);
        System.out.println("各品牌平均价格:");
        result.forEach((brand, avgPrice) -> {
            System.out.println(brand + ": " + avgPrice);
        });
    }

    @Test
    void testStockDistribution() {
        Map<String, Long> result = statisticsService.stockDistribution();

        assertNotNull(result);
        System.out.println("库存分布:");
        result.forEach((level, count) -> {
            System.out.println(level + ": " + count);
        });
    }
}
```

</details>

### 架构师点评

> **聚合查询注意事项**:
> 1. `listMaps`返回的Map键名为数据库字段名,不是Java属性名
> 2. 聚合函数结果类型: COUNT返回Long, AVG返回Double
> 3. `last()`方法直接拼接SQL,注意SQL注入风险
> 4. 复杂聚合建议使用XML自定义SQL
>
> **性能优化建议**:
> - 聚合查询添加索引
> - 大数据量考虑使用缓存
> - 定时任务预计算统计数据
> - 分库分表后需跨库聚合

---

## 练习5: 链式查询与性能优化

### 业务场景
在实际开发中,需要灵活运用MyBatis-Plus提供的多种查询方式:
- `LambdaQueryChainWrapper`链式调用
- 查询性能优化
- N+1查询问题解决
- 索引优化

### 技术要点
- `LambdaQueryChainWrapper`链式API
- `select`字段选择优化
- 分页查询优化
- 查询计划分析

### 思维链

```
链式查询构建
    ↓
条件1: eq/like/in
    ↓
条件2: orderBy
    ↓
条件3: select(指定字段)
    ↓
执行: list/page/one
```

### 步骤分解

1. 使用链式Wrapper构建查询
2. 指定必要的查询字段
3. 添加合适的索引条件
4. 执行查询并分析性能

### 实现代码

<details>
<summary>点击展开/收起代码</summary>

```java
package itcast.cloud.mall.exercise.mp;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.conditions.query.LambdaQueryChainWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import itcast.cloud.mall.services.product.service.ISkuInfoService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 链式查询与性能优化
 * 练习重点: LambdaQueryChainWrapper + 性能优化技巧
 */
@Service
public class ProductChainQueryService {

    @Autowired
    private ISkuInfoService skuInfoService;

    /**
     * 链式查询示例1: 多条件组合
     */
    public List<SkuInfo> chainQuery1() {
        // 【链式调用】创建链式Wrapper
        return new LambdaQueryChainWrapper<>(skuInfoService.getBaseMapper())
                .eq(SkuInfo::getStatus, 0)           // 状态=上架
                .ge(SkuInfo::getPrice, 1000)          // 价格>=1000
                .like(SkuInfo::getSkuName, "iPhone")  // 名称包含iPhone
                .orderByDesc(SkuInfo::getPrice)       // 按价格降序
                .list();                              // 返回列表
    }

    /**
     * 链式查询示例2: 分页查询
     */
    public Page<SkuInfo> chainQuery2(Integer pageNum, Integer pageSize) {
        return new LambdaQueryChainWrapper<>(skuInfoService.getBaseMapper())
                .eq(SkuInfo::getStatus, 0)
                .select(                               // 只查必要字段
                    SkuInfo::getId,
                    SkuInfo::getSkuName,
                    SkuInfo::getPrice,
                    SkuInfo::getSkuDefaultImg
                )
                .orderByDesc(SkuInfo::getId)
                .page(new Page<>(pageNum, pageSize));
    }

    /**
     * 链式查询示例3: 查询一条记录
     */
    public SkuInfo chainQuery3(Long id) {
        return new LambdaQueryChainWrapper<>(skuInfoService.getBaseMapper())
                .eq(SkuInfo::getId, id)
                .select(
                    SkuInfo::getId,
                    SkuInfo::getSkuName,
                    SkuInfo::getPrice
                )
                .one();  // 返回单条记录
    }

    /**
     * 性能优化1: 避免SELECT *
     */
    public List<SkuInfo> optimizedSelect() {
        LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();

        // 【优化】只查询需要的字段
        queryWrapper.select(
            SkuInfo::getId,
            SkuInfo::getSkuName,
            SkuInfo::getPrice,
            SkuInfo::getSkuDefaultImg
        );

        queryWrapper.eq(SkuInfo::getStatus, 0);

        return skuInfoService.list(queryWrapper);
    }

    /**
     * 性能优化2: 使用索引字段查询
     */
    public List<SkuInfo> queryWithIndex(Long categoryId, Long brandId) {
        LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();

        // 【优化】先查索引字段,提高查询效率
        queryWrapper.eq(SkuInfo::getCategoryId, categoryId)  // 分类索引
                   .eq(SkuInfo::getBrandId, brandId)         // 品牌索引
                   .eq(SkuInfo::getStatus, 0);                // 状态索引

        return skuInfoService.list(queryWrapper);
    }

    /**
     * 性能优化3: 深分页优化
     * 问题: LIMIT 10000, 10 会扫描10010条记录
     * 解决: 使用ID游标分页
     */
    public List<SkuInfo> deepPaginationOptimized(Long lastId, Integer pageSize) {
        LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();

        // 【优化】使用ID游标,避免深分页性能问题
        if (lastId != null && lastId > 0) {
            queryWrapper.lt(SkuInfo::getId, lastId);
        }

        queryWrapper.eq(SkuInfo::getStatus, 0)
                   .orderByDesc(SkuInfo::getId)
                   .last("LIMIT " + pageSize);  // 限制返回条数

        return skuInfoService.list(queryWrapper);
    }

    /**
     * 性能优化4: 批量查询避免N+1问题
     *
     * 错误示例:
     * for (SpuInfo spu : spuList) {
     *     List<SkuInfo> skuList = skuInfoService.listBySpuId(spu.getId()); // N次查询
     * }
     *
     * 正确示例: 使用IN查询
     */
    public List<SkuInfo> batchQueryOptimized(List<Long> spuIds) {
        if (spuIds == null || spuIds.isEmpty()) {
            return List.of();
        }

        // 【优化】一次查询所有SPU下的SKU
        return new LambdaQueryChainWrapper<>(skuInfoService.getBaseMapper())
                .in(SkuInfo::getSpuId, spuIds)
                .eq(SkuInfo::getStatus, 0)
                .list();
    }

    /**
     * 性能优化5: 查询字段排除大字段
     */
    public List<SkuInfo> excludeLargeField() {
        LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();

        // 【优化】排除images等大字段
        queryWrapper.select(SkuInfo.class, field -> {
            String columnName = field.getColumn();
            // 排除大字段
            return !"images".equals(columnName)
                && !"sku_attribute".equals(columnName);
        });

        queryWrapper.eq(SkuInfo::getStatus, 0);

        return skuInfoService.list(queryWrapper);
    }

    /**
     * 性能优化6: COUNT查询优化
     */
    public Long countOptimized() {
        // 【优化】COUNT查询不需要SELECT所有字段
        LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(SkuInfo::getStatus, 0);

        return skuInfoService.count(queryWrapper);
    }
}
```

</details>

### 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package itcast.cloud.mall.exercise.mp;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import itcast.cloud.mall.services.product.ProductServiceApplication;
import itcast.cloud.mall.services.product.domain.entity.SkuInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = ProductServiceApplication.class)
class ProductChainQueryServiceTest {

    @Autowired
    private ProductChainQueryService chainQueryService;

    @Test
    void testChainQuery1() {
        List<SkuInfo> result = chainQueryService.chainQuery1();

        assertNotNull(result);
        System.out.println("查询结果数量: " + result.size());
        result.forEach(sku -> {
            assertTrue(sku.getPrice() >= 1000);
            assertTrue(sku.getSkuName().contains("iPhone"));
            assertEquals(0, sku.getStatus());
        });
    }

    @Test
    void testChainQuery2() {
        Page<SkuInfo> result = chainQueryService.chainQuery2(1, 10);

        assertNotNull(result);
        System.out.println("总记录数: " + result.getTotal());
        System.out.println("当前页数据: " + result.getRecords().size());

        result.getRecords().forEach(sku -> {
            assertNotNull(sku.getId());
            assertNotNull(sku.getSkuName());
            assertNotNull(sku.getPrice());
        });
    }

    @Test
    void testChainQuery3() {
        SkuInfo result = chainQueryService.chainQuery3(1L);

        assertNotNull(result);
        assertEquals(1L, result.getId());
        System.out.println("商品名称: " + result.getSkuName());
    }

    @Test
    void testOptimizedSelect() {
        List<SkuInfo> result = chainQueryService.optimizedSelect();

        assertNotNull(result);
        result.forEach(sku -> {
            assertNotNull(sku.getId());
            assertNotNull(sku.getSkuName());
        });
    }

    @Test
    void testQueryWithIndex() {
        List<SkuInfo> result = chainQueryService.queryWithIndex(61L, 1L);

        assertNotNull(result);
        result.forEach(sku -> {
            assertEquals(61L, sku.getCategoryId());
            assertEquals(1L, sku.getBrandId());
        });
    }

    @Test
    void testDeepPaginationOptimized() {
        // 第一页
        List<SkuInfo> page1 = chainQueryService.deepPaginationOptimized(null, 10);
        assertEquals(10, page1.size());

        // 第二页(使用第一页最后一条记录的ID)
        Long lastId = page1.get(page1.size() - 1).getId();
        List<SkuInfo> page2 = chainQueryService.deepPaginationOptimized(lastId, 10);
        assertEquals(10, page2.size());

        // 验证第二页ID都小于第一页最后ID
        page2.forEach(sku -> assertTrue(sku.getId() < lastId));
    }

    @Test
    void testBatchQueryOptimized() {
        List<Long> spuIds = Arrays.asList(1L, 2L, 3L);
        List<SkuInfo> result = chainQueryService.batchQueryOptimized(spuIds);

        assertNotNull(result);
        result.forEach(sku -> {
            assertTrue(spuIds.contains(sku.getSpuId()));
        });
    }

    @Test
    void testExcludeLargeField() {
        List<SkuInfo> result = chainQueryService.excludeLargeField();

        assertNotNull(result);
        System.out.println("查询结果数量: " + result.size());
    }

    @Test
    void testCountOptimized() {
        Long count = chainQueryService.countOptimized();

        assertNotNull(count);
        System.out.println("上架商品总数: " + count);
        assertTrue(count >= 0);
    }
}
```

</details>

### 架构师点评

> **性能优化核心原则**:
> 1. **减少IO**: 只查必要字段,避免SELECT *
> 2. **使用索引**: 查询条件字段必须建立索引
> 3. **避免N+1**: 使用IN批量查询,或在业务层合并
> 4. **深分页**: 使用游标分页代替LIMIT offset
> 5. **大字段**: 查询时排除TEXT/BLOB大字段
>
> **链式调用优势**:
> - 代码简洁,可读性强
> - 支持链式拼接,灵活度高
> - 自动处理Lambda表达式
>
> **生产环境建议**:
> - 开启SQL日志,分析执行计划
> - 使用EXPLAIN分析慢查询
> - 监控查询响应时间
> - 定期优化索引

---

## 总结

本章节通过5个实战练习,深入讲解了MyBatis-Plus条件构造器在商城项目中的应用:

| 练习 | 核心技术 | 业务场景 | 难度 |
|------|---------|---------|------|
| 1. 多条件查询 | LambdaQueryWrapper | 商品列表筛选 | ⭐⭐ |
| 2. 递归查询 | in + Stream | 三级分类查询 | ⭐⭐⭐ |
| 3. 批量更新 | LambdaUpdateWrapper | 批量操作 | ⭐⭐⭐ |
| 4. 聚合统计 | groupBy + listMaps | 数据统计 | ⭐⭐⭐⭐ |
| 5. 性能优化 | ChainWrapper + 优化技巧 | 查询优化 | ⭐⭐⭐⭐ |

### 核心API速查表

```java
// ==================== 查询条件 ====================
eq("等于")
ne("不等于")
gt("大于")
ge("大于等于")
lt("小于")
le("小于等于")
between("区间")
like("模糊")
in("包含")
notIn("不包含")
isNull("为空")
isNotNull("不为空")

// ==================== 排序 ====================
orderByAsc("升序")
orderByDesc("降序")

// ==================== 字段选择 ====================
select("指定字段")

// ==================== 分组聚合 ====================
groupBy("分组")
having("分组条件")

// ==================== 执行方法 ====================
list()      // 返回List
page()      // 返回分页
one()       // 返回单条
count()     // 返回总数
listMaps()  // 返回Map列表
```

### 进阶学习路径

1. **自定义SQL**: 学习XML配置和注解方式
2. **多表关联**: 学习association和collection
3. **插件机制**: 学习分页插件、性能分析插件
4. **代码生成**: 学习MyBatis-Plus代码生成器
