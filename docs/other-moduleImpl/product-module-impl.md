# 商品模块实战指南

> 基于Spring Boot 3.3.2 + MyBatis-Plus 的电商商品系统设计与实现

---

## 模块概述

商品模块是电商系统的基础模块，负责商品的分类管理、品牌管理、SKU/SPU管理、库存管理、商品搜索等核心功能。本模块基于现有代码进行扩展和完善。

### 现有代码结构

```
mall-product-service/
├── src/main/java/itcast/cloud/mall/services/product/
│   ├── ProductServiceApplication.java     # 启动类
│   ├── config/
│   │   └── Knife4jConfig.java            # API文档配置
│   ├── controller/
│   │   ├── BrandController.java          # 品牌控制器
│   │   ├── CategoryController.java       # 分类控制器
│   │   ├── CategoryBrandController.java  # 分类品牌关联
│   │   ├── ProductController.java        # 商品控制器
│   │   ├── SkuInfoController.java        # SKU控制器
│   │   ├── SpuInfoController.java        # SPU控制器
│   │   ├── SaleAttributeController.java  # 销售属性控制器
│   │   └── SaleAttributeValueController.java
│   ├── domain/entity/
│   │   ├── Brand.java                    # 品牌实体
│   │   ├── Category.java                 # 分类实体
│   │   ├── CategoryBrand.java            # 分类品牌关联
│   │   ├── SkuInfo.java                  # SKU实体
│   │   ├── SpuInfo.java                  # SPU实体
│   │   ├── SaleAttribute.java            # 销售属性
│   │   └── SaleAttributeValue.java       # 销售属性值
│   ├── mapper/
│   │   ├── BrandMapper.java
│   │   ├── CategoryMapper.java
│   │   ├── CategoryBrandMapper.java
│   │   ├── SkuInfoMapper.java
│   │   ├── SpuInfoMapper.java
│   │   ├── SaleAttributeMapper.java
│   │   └── SaleAttributeValueMapper.java
│   └── service/
│       ├── IBrandService.java
│       ├── ICategoryService.java
│       ├── ICategoryBrandService.java
│       ├── ISkuInfoService.java
│       ├── ISpuInfoService.java
│       ├── IProductService.java
│       └── impl/
│           ├── BrandServiceImpl.java
│           ├── CategoryServiceImpl.java
│           ├── CategoryBrandServiceImpl.java
│           ├── SkuInfoServiceImpl.java
│           ├── SpuInfoServiceImpl.java
│           ├── ProductServiceImpl.java
│           └── ProductServiceImplOptimized.java
```

### 商品数据模型

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                         商品数据模型关系                                      │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  ┌──────────────┐         ┌──────────────┐                                  │
│  │   Category   │────────▶│ CategoryBrand│◀────────│ Brand │               │
│  │   商品分类    │   1:N   │  分类品牌关联  │   N:1    │ 品牌  │               │
│  └──────┬───────┘         └──────────────┘         └───────┘               │
│         │                                                                   │
│         │ 1:N                                                              │
│         ▼                                                                   │
│  ┌──────────────┐         ┌──────────────┐                                  │
│  │   SpuInfo    │────────▶│SaleAttribute │                                  │
│  │   SPU商品    │   1:N   │  销售属性     │                                  │
│  └──────┬───────┘         └──────┬───────┘                                  │
│         │                        │                                          │
│         │ 1:N                    │ 1:N                                      │
│         ▼                        ▼                                          │
│  ┌──────────────┐         ┌──────────────────┐                              │
│  │   SkuInfo    │────────▶│SaleAttributeValue│                              │
│  │   SKU商品    │   1:N   │   销售属性值      │                              │
│  └──────────────┘         └──────────────────┘                              │
│                                                                             │
│  SPU (Standard Product Unit): 标准产品单位，如 iPhone 15                     │
│  SKU (Stock Keeping Unit): 库存量单位，如 iPhone 15 黑色 128G                │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 商品分类树形结构

```
                    ┌──────────────┐
                    │   一级分类    │
                    │   (手机数码)  │
                    └───────┬──────┘
                            │
            ┌───────────────┼───────────────┐
            │               │               │
            ▼               ▼               ▼
      ┌──────────┐   ┌──────────┐   ┌──────────┐
      │ 二级分类  │   │ 二级分类  │   │ 二级分类  │
      │ (手机)    │   │ (平板)    │   │ (配件)    │
      └────┬─────┘   └────┬─────┘   └────┬─────┘
           │              │              │
     ┌─────┼─────┐        │        ┌─────┼─────┐
     │     │     │        │        │     │     │
     ▼     ▼     ▼        ▼        ▼     ▼     ▼
   三级   三级   三级    三级    三级   三级   三级
   分类   分类   分类    分类    分类   分类   分类
```

---

## 题目列表

| 序号 | 场景分类 | 题目名称 | 难度 |
|------|----------|----------|------|
| 1 | 基础场景 | 商品分类树形结构查询 | ⭐⭐ |
| 2 | 基础场景 | 品牌列表分页查询 | ⭐ |
| 3 | 基础场景 | 商品分页查询（现有代码分析） | ⭐⭐ |
| 4 | 基础场景 | 商品详情查询（SPU+SKU） | ⭐⭐ |
| 5 | 基础场景 | 商品新增（SPU+SKU） | ⭐⭐⭐ |
| 6 | 进阶场景 | 商品上下架管理 | ⭐⭐ |
| 7 | 进阶场景 | 商品库存管理 | ⭐⭐⭐ |
| 8 | 进阶场景 | 商品销售属性管理 | ⭐⭐⭐ |
| 9 | 进阶场景 | 商品规格参数管理 | ⭐⭐⭐ |
| 10 | 进阶场景 | 商品图片管理 | ⭐⭐ |
| 11 | 复杂场景 | 商品搜索（ES集成） | ⭐⭐⭐⭐ |
| 12 | 复杂场景 | 商品库存同步（Redis+MySQL） | ⭐⭐⭐⭐ |
| 13 | 复杂场景 | 商品数据导入导出 | ⭐⭐⭐ |
| 14 | 复杂场景 | 商品审核流程 | ⭐⭐⭐⭐ |
| 15 | 复杂场景 | 商品定时上架 | ⭐⭐⭐ |
| 16 | 异常场景 | 商品信息变更通知 | ⭐⭐⭐ |
| 17 | 异常场景 | 库存扣减并发控制 | ⭐⭐⭐⭐ |
| 18 | 优化场景 | 商品查询缓存优化 | ⭐⭐⭐ |
| 19 | 优化场景 | 商品详情页静态化 | ⭐⭐⭐⭐ |
| 20 | 扩展场景 | 商品推荐系统 | ⭐⭐⭐⭐⭐ |

---

## 题目详解

---

### 题目1：商品分类树形结构查询

#### 📝 用户故事

> 作为一个**用户**，我希望能够看到商品分类的树形结构，方便我快速定位到目标商品分类。

#### 🎯 业务场景描述

商品分类采用三级分类结构，需要：
1. 支持查询完整分类树
2. 支持查询某分类的子分类列表
3. 支持查询某分类的父级路径（面包屑）

#### 🧠 实现思维链路

```
查询分类树
    │
    ▼
┌───────────────────┐
│ 1. 查询所有分类    │
└───────────────────┘
    │
    ▼
┌───────────────────┐
│ 2. 构建树形结构    │
│ 找出根节点        │
│ 递归构建子节点    │
└───────────────────┘
    │
    ▼
┌───────────────────┐
│ 3. 返回树形数据    │
└───────────────────┘
```

#### 💻 具体代码实现

<details>
<summary><b>📁 Category.java - 分类实体（现有代码）</b></summary>

```java
package itcast.cloud.mall.services.product.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 商品分类实体
 * @author Yjson
 */
@Data
@TableName("category")
public class Category implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Integer id;

    /** 分类名称 */
    @TableField("name")
    private String name;

    /** 父分类ID (0表示一级分类) */
    @TableField("parent_id")
    private Integer parentId;

    /** 分类层级 (1/2/3) */
    @TableField("level")
    private Integer level;

    /** 排序 */
    @TableField("sort")
    private Integer sort;

    /** 图标 */
    @TableField("icon")
    private String icon;

    /** 是否显示 */
    @TableField("show_status")
    private Integer showStatus;

    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /** 子分类列表（非数据库字段） */
    @TableField(exist = false)
    private List<Category> children;
}
```
</details>

<details>
<summary><b>📁 CategoryServiceImpl.java - 分类服务实现</b></summary>

```java
package itcast.cloud.mall.services.product.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import itcast.cloud.mall.api.product.dto.CategoryDTO;
import itcast.cloud.mall.api.product.dto.CategoryTreeDTO;
import itcast.cloud.mall.services.product.domain.entity.Category;
import itcast.cloud.mall.services.product.mapper.CategoryMapper;
import itcast.cloud.mall.services.product.service.ICategoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 分类服务实现
 * @author Yjson
 */
@Service
public class CategoryServiceImpl implements ICategoryService {

    @Autowired
    private CategoryMapper categoryMapper;

    /**
     * 查询完整分类树
     */
    @Override
    public List<CategoryTreeDTO> listTree() {
        // 1. 查询所有分类
        List<Category> allCategories = categoryMapper.selectList(
            new LambdaQueryWrapper<Category>()
                .orderByAsc(Category::getSort)
        );

        // 2. 构建树形结构
        return buildTree(allCategories, 0);
    }

    /**
     * 查询某分类的子分类
     */
    @Override
    public List<CategoryDTO> listChildren(Integer parentId) {
        List<Category> children = categoryMapper.selectList(
            new LambdaQueryWrapper<Category>()
                .eq(Category::getParentId, parentId)
                .eq(Category::getShowStatus, 1)
                .orderByAsc(Category::getSort)
        );

        return children.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    /**
     * 查询分类路径（面包屑）
     */
    @Override
    public List<CategoryDTO> getCategoryPath(Integer categoryId) {
        List<CategoryDTO> path = new ArrayList<>();
        Category current = categoryMapper.selectById(categoryId);

        while (current != null) {
            path.add(0, convertToDTO(current));

            if (current.getParentId() == 0) {
                break;
            }
            current = categoryMapper.selectById(current.getParentId());
        }

        return path;
    }

    /**
     * 递归构建树形结构
     */
    private List<CategoryTreeDTO> buildTree(List<Category> allCategories, Integer parentId) {
        List<CategoryTreeDTO> tree = new ArrayList<>();

        for (Category category : allCategories) {
            if (category.getParentId().equals(parentId)) {
                CategoryTreeDTO node = convertToTreeDTO(category);
                // 递归查找子节点
                node.setChildren(buildTree(allCategories, category.getId()));
                tree.add(node);
            }
        }

        return tree;
    }

    /**
     * 转换为树形DTO
     */
    private CategoryTreeDTO convertToTreeDTO(Category category) {
        CategoryTreeDTO dto = new CategoryTreeDTO();
        dto.setId(category.getId());
        dto.setName(category.getName());
        dto.setParentId(category.getParentId());
        dto.setLevel(category.getLevel());
        dto.setIcon(category.getIcon());
        return dto;
    }

    /**
     * 转换为DTO
     */
    private CategoryDTO convertToDTO(Category category) {
        CategoryDTO dto = new CategoryDTO();
        dto.setId(category.getId());
        dto.setName(category.getName());
        dto.setParentId(category.getParentId());
        dto.setLevel(category.getLevel());
        return dto;
    }
}
```
</details>

<details>
<summary><b>📁 CategoryTreeDTO.java - 树形DTO</b></summary>

```java
package itcast.cloud.mall.api.product.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 分类树形DTO
 * @author Yjson
 */
@Data
@Schema(description = "分类树形结构")
public class CategoryTreeDTO {

    @Schema(description = "分类ID")
    private Integer id;

    @Schema(description = "分类名称")
    private String name;

    @Schema(description = "父分类ID")
    private Integer parentId;

    @Schema(description = "分类层级")
    private Integer level;

    @Schema(description = "分类图标")
    private String icon;

    @Schema(description = "子分类列表")
    private List<CategoryTreeDTO> children;
}
```
</details>

<details>
<summary><b>📁 CategoryController.java - 分类控制器</b></summary>

```java
package itcast.cloud.mall.services.product.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import itcast.cloud.mall.api.product.dto.CategoryDTO;
import itcast.cloud.mall.api.product.dto.CategoryTreeDTO;
import itcast.cloud.mall.common.vo.Result;
import itcast.cloud.mall.services.product.service.ICategoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 商品分类控制器
 * @author Yjson
 */
@Tag(name = "商品分类", description = "分类管理接口")
@RestController
@RequestMapping("/product/category")
public class CategoryController {

    @Autowired
    private ICategoryService categoryService;

    @Operation(summary = "查询分类树", description = "获取完整的商品分类树形结构")
    @GetMapping("/tree")
    public Result<List<CategoryTreeDTO>> listTree() {
        return Result.success(categoryService.listTree());
    }

    @Operation(summary = "查询子分类", description = "根据父ID查询子分类列表")
    @GetMapping("/children/{parentId}")
    public Result<List<CategoryDTO>> listChildren(@PathVariable Integer parentId) {
        return Result.success(categoryService.listChildren(parentId));
    }

    @Operation(summary = "查询分类路径", description = "获取分类的完整路径（面包屑）")
    @GetMapping("/path/{categoryId}")
    public Result<List<CategoryDTO>> getCategoryPath(@PathVariable Integer categoryId) {
        return Result.success(categoryService.getCategoryPath(categoryId));
    }
}
```
</details>

#### 🧪 单元测试

<details>
<summary><b>📁 CategoryServiceImplTest.java</b></summary>

```java
package itcast.cloud.mall.services.product.service.impl;

import itcast.cloud.mall.api.product.dto.CategoryDTO;
import itcast.cloud.mall.api.product.dto.CategoryTreeDTO;
import itcast.cloud.mall.services.product.domain.entity.Category;
import itcast.cloud.mall.services.product.mapper.CategoryMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 分类服务测试
 */
@SpringBootTest
class CategoryServiceImplTest {

    @Mock
    private CategoryMapper categoryMapper;

    @InjectMocks
    private CategoryServiceImpl categoryService;

    @Test
    @DisplayName("查询分类树 - 成功")
    void testListTree() {
        // Given
        Category c1 = new Category();
        c1.setId(1);
        c1.setName("手机数码");
        c1.setParentId(0);
        c1.setLevel(1);

        Category c2 = new Category();
        c2.setId(2);
        c2.setName("手机");
        c2.setParentId(1);
        c2.setLevel(2);

        Category c3 = new Category();
        c3.setId(3);
        c3.setName("智能手机");
        c3.setParentId(2);
        c3.setLevel(3);

        when(categoryMapper.selectList(any())).thenReturn(Arrays.asList(c1, c2, c3));

        // When
        List<CategoryTreeDTO> tree = categoryService.listTree();

        // Then
        assertEquals(1, tree.size());
        assertEquals("手机数码", tree.get(0).getName());
        assertEquals(1, tree.get(0).getChildren().size());
        assertEquals("手机", tree.get(0).getChildren().get(0).getName());
    }

    @Test
    @DisplayName("查询子分类 - 成功")
    void testListChildren() {
        // Given
        Category child = new Category();
        child.setId(2);
        child.setName("手机");
        child.setParentId(1);

        when(categoryMapper.selectList(any())).thenReturn(Collections.singletonList(child));

        // When
        List<CategoryDTO> children = categoryService.listChildren(1);

        // Then
        assertEquals(1, children.size());
        assertEquals("手机", children.get(0).getName());
    }
}
```
</details>

#### ❓ 面试官提问

<details>
<summary><b>点击展开面试问答</b></summary>

**Q1: 分类树查询如何优化性能？**

> **答**：
> 1. **缓存策略**：将完整分类树缓存到Redis，设置较长过期时间
> 2. **懒加载**：前端按需加载子分类，减少一次性数据量
> 3. **数据库优化**：添加(parent_id, sort)复合索引
> 4. **预计算**：定时任务预计算树形结构，存储到Redis

**Q2: 如何处理分类的移动操作？**

> **答**：
> - 需要更新被移动节点的parent_id和level
> - 如果移动到新的父节点下，需要递归更新所有子节点的level
> - 使用闭包表(Closure Table)可以简化树形操作

**Q3: 三级分类够用吗？如果需要支持多级分类怎么办？**

> **答**：
> - 可以采用**路径枚举法**：存储完整路径如 `1/2/3/4`
> - 或使用**嵌套集模型**：left/right值表示节点位置
> - 或使用**闭包表**：额外一张表存储所有祖先-后代关系

</details>

#### 🔬 技术原理深挖

<details>
<summary><b>树形结构存储方案对比</b></summary>

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                      树形结构存储方案对比                                      │
├──────────────┬──────────────────┬──────────────────┬────────────────────────┤
│    方案       │      查询        │      插入/移动    │       适用场景         │
├──────────────┼──────────────────┼──────────────────┼────────────────────────┤
│ 邻接表       │ 子节点简单        │ 简单             │ 层级固定，查询简单      │
│ (parent_id)  │ 树形需递归        │                  │                        │
├──────────────┼──────────────────┼──────────────────┼────────────────────────┤
│ 路径枚举     │ 查询子树简单      │ 需更新路径       │ 多层级，频繁查询子树    │
│ (1/2/3)      │                  │                  │                        │
├──────────────┼──────────────────┼──────────────────┼────────────────────────┤
│ 嵌套集       │ 查询子树高效      │ 复杂，需更新多行  │ 读多写少，树形复杂      │
│ (left/right) │                  │                  │                        │
├──────────────┼──────────────────┼──────────────────┼────────────────────────┤
│ 闭包表       │ 所有关系查询高效  │ 需插入多行       │ 频繁移动、复杂查询      │
│ (单独关系表)  │                  │                  │                        │
└──────────────┴──────────────────┴──────────────────┴────────────────────────┘

本系统采用邻接表方案，因为：
1. 电商分类层级固定（3级），递归深度可控
2. 实现简单，维护成本低
3. 查询性能可通过缓存优化
```
</details>

#### 🚀 优化建议

<details>
<summary><b>现有代码优化点</b></summary>

**1. 添加缓存**

```java
@Cacheable(value = "category:tree", key = "'all'")
@Override
public List<CategoryTreeDTO> listTree() {
    // ...
}

@CacheEvict(value = "category:tree", allEntries = true)
@Override
public void updateCategory(Category category) {
    // 更新分类时清除缓存
}
```

**2. 使用Map优化树构建**

```java
private List<CategoryTreeDTO> buildTreeOptimized(List<Category> allCategories) {
    // 使用Map存储，避免每次遍历
    Map<Integer, List<Category>> parentMap = allCategories.stream()
            .collect(Collectors.groupingBy(Category::getParentId));

    return buildTreeFromMap(parentMap, 0);
}
```

**3. 异步预加载**

```java
@Component
public class CategoryCacheLoader {

    @Autowired
    private ICategoryService categoryService;

    @PostConstruct
    public void preload() {
        // 应用启动时预加载分类树到缓存
        categoryService.listTree();
    }
}
```
</details>

---

### 题目2：品牌列表分页查询

#### 💻 具体代码实现

<details>
<summary><b>📁 Brand.java - 品牌实体（现有代码）</b></summary>

```java
package itcast.cloud.mall.services.product.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 品牌实体
 * @author Yjson
 */
@Data
@TableName("brand")
public class Brand implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /** 品牌名称 */
    @TableField("name")
    private String name;

    /** 品牌logo */
    @TableField("logo")
    private String logo;

    /** 品牌描述 */
    @TableField("description")
    private String description;

    /** 是否显示 */
    @TableField("show_status")
    private Integer showStatus;

    /** 首字母 */
    @TableField("first_letter")
    private String firstLetter;

    /** 排序 */
    @TableField("sort")
    private Integer sort;

    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
```
</details>

<details>
<summary><b>📁 BrandController.java</b></summary>

```java
@Tag(name = "品牌管理", description = "品牌相关接口")
@RestController
@RequestMapping("/product/brand")
public class BrandController {

    @Autowired
    private IBrandService brandService;

    @Operation(summary = "分页查询品牌")
    @GetMapping("/page")
    public Result<IPage<BrandVO>> page(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) Integer showStatus,
            @RequestParam(defaultValue = "1") Long pageNum,
            @RequestParam(defaultValue = "10") Long pageSize) {

        BrandQueryDTO query = new BrandQueryDTO();
        query.setName(name);
        query.setShowStatus(showStatus);
        query.setPageNum(pageNum);
        query.setPageSize(pageSize);

        return Result.success(brandService.page(query));
    }

    @Operation(summary = "新增品牌")
    @PostMapping
    public Result<Void> save(@RequestBody @Valid BrandSaveDTO saveDTO) {
        brandService.saveBrand(saveDTO);
        return Result.success();
    }

    @Operation(summary = "更新品牌")
    @PutMapping
    public Result<Void> update(@RequestBody @Valid BrandUpdateDTO updateDTO) {
        brandService.updateBrand(updateDTO);
        return Result.success();
    }
}
```
</details>

---

### 题目3：商品分页查询（现有代码分析）

#### 📝 现有代码分析

现有 `ProductServiceImpl.java` 实现了商品分页查询，支持：
- 商品名称模糊查询
- 品牌筛选
- 分类筛选（一级/二级/三级）
- 价格区间筛选
- 分页排序

<details>
<summary><b>📁 ProductServiceImpl.java - 现有代码分析</b></summary>

```java
@Service
public class ProductServiceImpl implements IProductService {

    @Autowired
    private ISkuInfoService skuInfoService;

    @Autowired
    private ICategoryService categoryService;

    @Override
    public IPage page(ProductQueryDTO queryDTO) {
        // 1. 创建条件构造器
        LambdaQueryChainWrapper<SkuInfo> query =
            new LambdaQueryChainWrapper<>(skuInfoService.getBaseMapper());

        // 2. 拼接查询条件
        buildNameCondition(query, queryDTO);
        buildBrandCondition(query, queryDTO);
        buildCategoryCondition(query, queryDTO);
        buildPriceCondition(query, queryDTO);
        buildStatusCondition(query);

        // 3. 分页查询
        Page<ProductDTO> page = new Page<>(
            queryDTO.getPageNum() != null ? queryDTO.getPageNum() : 1L,
            queryDTO.getPageSize() != null ? queryDTO.getPageSize() : 10L
        );

        return query.page(page);
    }

    // ... 其他条件构建方法
}
```

**优化建议**：

1. **添加索引**：
```sql
CREATE INDEX idx_sku_query ON sku_info(category_id, brand_id, status, price);
```

2. **使用ES优化搜索**：当商品量大时，建议使用Elasticsearch

3. **添加缓存**：热门查询结果可缓存

</details>

---

### 题目4：商品详情查询（SPU+SKU）

#### 📝 用户故事

> 作为一个**用户**，我希望能够查看商品的详细信息，包括商品介绍、规格参数、价格、库存等。

#### 💻 具体代码实现

<details>
<summary><b>📁 ProductServiceImpl.java - 商品详情（现有代码）</b></summary>

```java
/**
 * 获取商品详情
 * 现有代码实现
 */
@Override
public ProductDetailDTO getBySpuId(Long spuId) {
    // 1. 获取SPU信息
    SpuInfo spuInfo = spuInfoService.getById(spuId);

    // 2. 获取SPU销售属性
    Map<String, List<String>> attrMap = saleAttributeValueService.listBySpuId(spuId);

    // 3. 获取SKU商品列表
    List<ProductDTO> productDTOS = skuInfoService.listBySpuId(spuId);

    // 4. 封装返回
    return new ProductDetailDTO(spuInfo.getSpuName(), attrMap, productDTOS);
}
```
</details>

<details>
<summary><b>📁 ProductDetailDTO.java</b></summary>

```java
@Data
@Schema(description = "商品详情DTO")
public class ProductDetailDTO {

    @Schema(description = "商品名称")
    private String spuName;

    @Schema(description = "商品描述")
    private String description;

    @Schema(description = "销售属性")
    private Map<String, List<String>> saleAttributes;

    @Schema(description = "SKU列表")
    private List<SkuDetailVO> skuList;

    @Schema(description = "商品主图")
    private String mainImage;

    @Schema(description = "商品图片列表")
    private List<String> imageList;

    public ProductDetailDTO(String spuName, Map<String, List<String>> attrMap, List<ProductDTO> skuList) {
        this.spuName = spuName;
        this.saleAttributes = attrMap;
        this.skuList = skuList;
    }
}
```
</details>

#### 🔬 技术原理深挖

<details>
<summary><b>SKU规格组合算法</b></summary>

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                       SKU规格组合笛卡尔积                                      │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  销售属性:                                                                   │
│  颜色: [黑色, 白色, 蓝色]                                                     │
│  内存: [128G, 256G, 512G]                                                   │
│  版本: [标准版, 套装版]                                                       │
│                                                                             │
│  SKU组合 = 颜色 × 内存 × 版本 = 3 × 3 × 2 = 18个SKU                          │
│                                                                             │
│  示例:                                                                       │
│  ┌───────────────────────────────────────────────────────────────────────┐  │
│  │ 黑色-128G-标准版 │ 黑色-128G-套装版 │ 黑色-256G-标准版 │ ...           │  │
│  │ 白色-128G-标准版 │ 白色-128G-套装版 │ 白色-256G-标准版 │ ...           │  │
│  │ 蓝色-128G-标准版 │ 蓝色-128G-套装版 │ 蓝色-256G-标准版 │ ...           │  │
│  └───────────────────────────────────────────────────────────────────────┘  │
│                                                                             │
│  前端选择逻辑:                                                               │
│  用户选择"黑色" -> 可用内存: [128G, 256G, 512G]                              │
│  用户选择"黑色" + "128G" -> 可用版本: [标准版, 套装版]                        │
│  用户选择"黑色" + "128G" + "标准版" -> 定位到唯一SKU                          │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

**笛卡尔积生成代码**：

```java
/**
 * 生成SKU规格组合
 */
public List<List<String>> generateSkuCombinations(List<List<String>> attributeValues) {
    List<List<String>> result = new ArrayList<>();
    result.add(new ArrayList<>());

    for (List<String> values : attributeValues) {
        List<List<String>> temp = new ArrayList<>();
        for (List<String> existing : result) {
            for (String value : values) {
                List<String> newList = new ArrayList<>(existing);
                newList.add(value);
                temp.add(newList);
            }
        }
        result = temp;
    }

    return result;
}
```
</details>

---

### 题目5-10：进阶场景实现

<details>
<summary><b>题目5：商品新增（SPU+SKU）</b></summary>

```java
@Service
public class ProductSaveServiceImpl {

    @Autowired
    private SpuInfoMapper spuInfoMapper;

    @Autowired
    private SkuInfoMapper skuInfoMapper;

    @Autowired
    private SaleAttributeValueMapper saleAttrValueMapper;

    /**
     * 保存商品（SPU + SKU）
     */
    @Transactional(rollbackFor = Exception.class)
    public Long saveProduct(ProductSaveDTO saveDTO) {
        // 1. 保存SPU信息
        SpuInfo spuInfo = new SpuInfo();
        spuInfo.setSpuName(saveDTO.getSpuName());
        spuInfo.setDescription(saveDTO.getDescription());
        spuInfo.setCategoryId(saveDTO.getCategoryId());
        spuInfo.setBrandId(saveDTO.getBrandId());
        spuInfoMapper.insert(spuInfo);

        Long spuId = spuInfo.getId();

        // 2. 保存销售属性值
        saveSaleAttributeValues(spuId, saveDTO.getSaleAttributes());

        // 3. 保存SKU列表
        saveSkuList(spuId, saveDTO);

        return spuId;
    }

    /**
     * 保存销售属性值
     */
    private void saveSaleAttributeValues(Long spuId, Map<String, List<String>> saleAttributes) {
        for (Map.Entry<String, List<String>> entry : saleAttributes.entrySet()) {
            String attrName = entry.getKey();
            for (String attrValue : entry.getValue()) {
                SaleAttributeValue sav = new SaleAttributeValue();
                sav.setSpuId(spuId);
                sav.setAttrName(attrName);
                sav.setAttrValue(attrValue);
                saleAttrValueMapper.insert(sav);
            }
        }
    }

    /**
     * 保存SKU列表
     */
    private void saveSkuList(Long spuId, ProductSaveDTO saveDTO) {
        // 生成SKU规格组合
        List<SkuSaveDTO> skuList = saveDTO.getSkuList();

        for (SkuSaveDTO skuDTO : skuList) {
            SkuInfo skuInfo = new SkuInfo();
            skuInfo.setSpuId(spuId);
            skuInfo.setSkuName(generateSkuName(saveDTO.getSpuName(), skuDTO.getSpecs()));
            skuInfo.setPrice(skuDTO.getPrice());
            skuInfo.setNum(skuDTO.getStock());
            skuInfo.setSkuAttribute(JSON.toJSONString(skuDTO.getSpecs()));
            skuInfo.setCategoryId(saveDTO.getCategoryId());
            skuInfo.setBrandId(saveDTO.getBrandId());
            skuInfo.setSkuDefaultImg(skuDTO.getImage());
            skuInfo.setStatus(1); // 默认下架

            skuInfoMapper.insert(skuInfo);
        }
    }

    private String generateSkuName(String spuName, Map<String, String> specs) {
        return spuName + " " + String.join(" ", specs.values());
    }
}
```
</details>

<details>
<summary><b>题目6：商品上下架管理</b></summary>

```java
/**
 * 商品上架
 */
@Override
@Transactional
public void onShelf(Long skuId) {
    SkuInfo skuInfo = skuInfoMapper.selectById(skuId);
    if (skuInfo == null) {
        throw new BusinessException("商品不存在");
    }

    // 1. 校验商品信息完整性
    validateSkuInfo(skuInfo);

    // 2. 校验库存
    if (skuInfo.getNum() <= 0) {
        throw new BusinessException("商品库存不足，无法上架");
    }

    // 3. 更新状态
    skuInfo.setStatus(0); // 上架
    skuInfoMapper.updateById(skuInfo);

    // 4. 同步到ES（商品搜索）
    syncToElasticsearch(skuInfo);

    // 5. 发送消息通知
    rabbitTemplate.convertAndSend("product.exchange", "product.on.shelf", skuId);
}

/**
 * 商品下架
 */
@Override
@Transactional
public void offShelf(Long skuId) {
    SkuInfo skuInfo = skuInfoMapper.selectById(skuId);

    // 1. 更新状态
    skuInfo.setStatus(1); // 下架
    skuInfoMapper.updateById(skuInfo);

    // 2. 从ES删除
    deleteFromElasticsearch(skuId);

    // 3. 发送消息通知（购物车清理等）
    rabbitTemplate.convertAndSend("product.exchange", "product.off.shelf", skuId);
}

/**
 * 批量上架
 */
@Override
public void batchOnShelf(List<Long> skuIds) {
    skuInfoMapper.batchUpdateStatus(skuIds, 0);

    // 批量同步ES
    List<SkuInfo> skuList = skuInfoMapper.selectBatchIds(skuIds);
    elasticsearchRepository.saveAll(skuList);
}
```
</details>

<details>
<summary><b>题目7：商品库存管理</b></summary>

```java
/**
 * 库存管理服务
 */
@Service
public class StockServiceImpl {

    @Autowired
    private SkuInfoMapper skuInfoMapper;

    @Autowired
    private StringRedisTemplate redisTemplate;

    /**
     * 扣减库存
     */
    public boolean deductStock(Long skuId, Integer num) {
        // 乐观锁更新
        int rows = skuInfoMapper.deductStock(skuId, num);
        if (rows > 0) {
            // 更新Redis缓存
            redisTemplate.opsForValue().decrement("stock:" + skuId, num);
            return true;
        }
        return false;
    }

    /**
     * 增加库存
     */
    public void addStock(Long skuId, Integer num) {
        skuInfoMapper.addStock(skuId, num);
        redisTemplate.opsForValue().increment("stock:" + skuId, num);
    }

    /**
     * 查询库存
     */
    public StockVO getStock(Long skuId) {
        // 优先从Redis获取
        String cacheStock = redisTemplate.opsForValue().get("stock:" + skuId);

        if (cacheStock != null) {
            StockVO vo = new StockVO();
            vo.setSkuId(skuId);
            vo.setAvailable(Integer.parseInt(cacheStock));
            return vo;
        }

        // 从数据库获取
        SkuInfo skuInfo = skuInfoMapper.selectById(skuId);
        if (skuInfo != null) {
            redisTemplate.opsForValue().set("stock:" + skuId, skuInfo.getNum().toString());
            StockVO vo = new StockVO();
            vo.setSkuId(skuId);
            vo.setAvailable(skuInfo.getNum());
            return vo;
        }

        return null;
    }
}
```

**Mapper**：
```java
@Update("UPDATE sku_info SET num = num - #{num} WHERE id = #{skuId} AND num >= #{num}")
int deductStock(@Param("skuId") Long skuId, @Param("num") Integer num);

@Update("UPDATE sku_info SET num = num + #{num} WHERE id = #{skuId}")
int addStock(@Param("skuId") Long skuId, @Param("num") Integer num);
```
</details>

<details>
<summary><b>题目8-10：更多实现</b></summary>

**题目8：销售属性管理**
- 属性定义（颜色、尺寸、版本等）
- 属性值管理
- 属性与分类关联

**题目9：规格参数管理**
- 参数模板定义
- 参数值录入
- 参数搜索

**题目10：商品图片管理**
- 主图设置
- 图片排序
- 图片水印
- OSS存储集成

</details>

---

### 题目11-20：复杂场景与优化

<details>
<summary><b>题目11：商品搜索（ES集成）</b></summary>

```java
/**
 * 商品搜索服务
 */
@Service
public class ProductSearchServiceImpl {

    @Autowired
    private ElasticsearchRestTemplate esTemplate;

    /**
     * 商品搜索
     */
    public PageResult<SkuInfoDocument> search(ProductSearchDTO searchDTO) {
        NativeSearchQueryBuilder queryBuilder = new NativeSearchQueryBuilder();

        // 1. 关键词搜索
        if (StringUtils.isNotBlank(searchDTO.getKeyword())) {
            queryBuilder.withQuery(QueryBuilders.multiMatchQuery(searchDTO.getKeyword())
                    .field("skuName", 3.0f)
                    .field("brandName", 2.0f)
                    .field("categoryName", 1.0f));
        }

        // 2. 分类筛选
        if (searchDTO.getCategoryId() != null) {
            queryBuilder.withFilter(QueryBuilders.termQuery("categoryId", searchDTO.getCategoryId()));
        }

        // 3. 品牌筛选
        if (searchDTO.getBrandId() != null) {
            queryBuilder.withFilter(QueryBuilders.termQuery("brandId", searchDTO.getBrandId()));
        }

        // 4. 价格区间
        if (searchDTO.getMinPrice() != null || searchDTO.getMaxPrice() != null) {
            RangeQueryBuilder priceQuery = QueryBuilders.rangeQuery("price");
            if (searchDTO.getMinPrice() != null) {
                priceQuery.gte(searchDTO.getMinPrice());
            }
            if (searchDTO.getMaxPrice() != null) {
                priceQuery.lte(searchDTO.getMaxPrice());
            }
            queryBuilder.withFilter(priceQuery);
        }

        // 5. 排序
        if ("price_asc".equals(searchDTO.getSort())) {
            queryBuilder.withSort(SortBuilders.fieldSort("price").order(SortOrder.ASC));
        } else if ("price_desc".equals(searchDTO.getSort())) {
            queryBuilder.withSort(SortBuilders.fieldSort("price").order(SortOrder.DESC));
        } else {
            queryBuilder.withSort(SortBuilders.fieldSort("id").order(SortOrder.DESC));
        }

        // 6. 分页
        queryBuilder.withPageable(PageRequest.of(searchDTO.getPageNum() - 1, searchDTO.getPageSize()));

        // 7. 执行搜索
        SearchHits<SkuInfoDocument> hits = esTemplate.search(queryBuilder.build(), SkuInfoDocument.class);

        // 8. 封装结果
        List<SkuInfoDocument> documents = hits.stream()
                .map(SearchHit::getContent)
                .collect(Collectors.toList());

        return new PageResult<>(documents, hits.getTotalHits());
    }

    /**
     * 同步商品到ES
     */
    @Async
    public void syncToElasticsearch(Long skuId) {
        SkuInfo skuInfo = skuInfoMapper.selectById(skuId);

        SkuInfoDocument document = new SkuInfoDocument();
        document.setId(skuInfo.getId());
        document.setSkuName(skuInfo.getSkuName());
        document.setPrice(skuInfo.getPrice());
        document.setBrandId(skuInfo.getBrandId());
        document.setBrandName(skuInfo.getBrandName());
        document.setCategoryId(skuInfo.getCategoryId());
        document.setCategoryName(skuInfo.getCategoryName());
        document.setSkuDefaultImg(skuInfo.getSkuDefaultImg());

        esTemplate.save(document);
    }
}
```

**ES索引结构**：
```json
{
  "mappings": {
    "properties": {
      "id": { "type": "long" },
      "skuName": {
        "type": "text",
        "analyzer": "ik_max_word"
      },
      "price": { "type": "double" },
      "brandId": { "type": "long" },
      "brandName": {
        "type": "text",
        "analyzer": "ik_max_word"
      },
      "categoryId": { "type": "long" },
      "categoryName": {
        "type": "text",
        "analyzer": "ik_max_word"
      },
      "skuDefaultImg": { "type": "keyword" }
    }
  }
}
```
</details>

<details>
<summary><b>题目12：商品库存同步</b></summary>

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                        库存同步架构                                          │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  ┌─────────────┐                                                           │
│  │  订单服务    │ ────扣减库存────▶ MySQL ◀────数据同步────▶ Redis         │
│  └─────────────┘                          │                  │             │
│                                          │                  │             │
│                                          ▼                  ▼             │
│                                   ┌─────────────┐    ┌─────────────┐       │
│                                   │   ES库存    │    │ 前端展示    │       │
│                                   └─────────────┘    └─────────────┘       │
│                                                                             │
│  同步策略:                                                                   │
│  1. MySQL作为库存真实数据源                                                  │
│  2. Redis缓存热点库存数据（TTL 1分钟）                                       │
│  3. Canal监听MySQL binlog同步到Redis                                        │
│  4. 定时任务对账修复差异                                                     │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

**Canal监听实现**：
```java
@CanalTable("sku_info")
@Component
public class StockCanalListener implements EntryHandler<SkuInfo> {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Override
    public void update(SkuInfo before, SkuInfo after) {
        // 库存变更，同步到Redis
        if (!before.getNum().equals(after.getNum())) {
            redisTemplate.opsForValue().set(
                "stock:" + after.getId(),
                after.getNum().toString()
            );
        }
    }
}
```
</details>

<details>
<summary><b>题目13-20：更多场景实现</b></summary>

**题目13：商品数据导入导出**
- Excel批量导入商品
- 商品数据导出
- 异步处理大数据量

**题目14：商品审核流程**
- 商品提交审核
- 审核通过/驳回
- 审核历史记录

**题目15：商品定时上架**
- Quartz定时任务
- 延迟队列实现
- 定时上架触发

**题目16：商品信息变更通知**
- 价格变更通知
- 库存预警通知
- MQ消息广播

**题目17：库存扣减并发控制**
- Redis Lua脚本
- 分布式锁
- 乐观锁版本号

**题目18：商品查询缓存优化**
- 本地缓存+Caffeine
- Redis多级缓存
- 缓存穿透/击穿/雪崩处理

**题目19：商品详情页静态化**
- Freemarker模板
- CDN加速
- 增量更新策略

**题目20：商品推荐系统**
- 协同过滤算法
- 用户画像
- 热门推荐

</details>

---

## 附录

### A. 核心数据库设计

```sql
-- 商品分类表
CREATE TABLE `category` (
  `id` int NOT NULL AUTO_INCREMENT,
  `name` varchar(50) NOT NULL,
  `parent_id` int NOT NULL DEFAULT '0',
  `level` int NOT NULL DEFAULT '1',
  `sort` int DEFAULT '0',
  `icon` varchar(255) DEFAULT NULL,
  `show_status` tinyint DEFAULT '1',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_parent_id` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='商品分类表';

-- 品牌表
CREATE TABLE `brand` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(50) NOT NULL,
  `logo` varchar(255) DEFAULT NULL,
  `description` varchar(500) DEFAULT NULL,
  `show_status` tinyint DEFAULT '1',
  `first_letter` char(1) DEFAULT NULL,
  `sort` int DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='品牌表';

-- SKU商品表
CREATE TABLE `sku_info` (
  `id` bigint NOT NULL,
  `spu_id` bigint DEFAULT NULL,
  `price` decimal(12,2) DEFAULT NULL,
  `sku_name` varchar(200) DEFAULT NULL,
  `sku_attribute` varchar(500) DEFAULT NULL COMMENT '规格JSON',
  `num` int DEFAULT '0' COMMENT '库存',
  `brand_id` bigint DEFAULT NULL,
  `brand_name` varchar(50) DEFAULT NULL,
  `category_id` bigint DEFAULT NULL,
  `category_name` varchar(50) DEFAULT NULL,
  `sku_default_img` varchar(255) DEFAULT NULL,
  `images` text COMMENT '图片列表JSON',
  `status` tinyint DEFAULT '1' COMMENT '0上架 1下架',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` tinyint DEFAULT '0',
  PRIMARY KEY (`id`),
  KEY `idx_spu_id` (`spu_id`),
  KEY `idx_category_id` (`category_id`),
  KEY `idx_brand_id` (`brand_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='SKU商品表';

-- SPU商品表
CREATE TABLE `spu_info` (
  `id` bigint NOT NULL,
  `spu_name` varchar(200) NOT NULL,
  `description` text COMMENT '商品详情',
  `category_id` bigint DEFAULT NULL,
  `brand_id` bigint DEFAULT NULL,
  `publish_status` tinyint DEFAULT '0',
  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='SPU商品表';
```

### B. 现有代码优化建议

| 文件 | 优化点 | 建议 |
|------|--------|------|
| ProductServiceImpl.java | 分类查询重复调用 | 缓存分类数据 |
| CategoryServiceImpl.java | 递归查询效率低 | 使用Map优化树构建 |
| SkuInfoServiceImpl.java | 缺少缓存 | 添加Redis缓存 |
| SpuInfoController.java | 接口不完整 | 补充CRUD接口 |

### C. 面试常见问题

<details>
<summary><b>商品模块面试题汇总</b></summary>

**Q1: SPU和SKU的区别？**

> **答**：
> - **SPU** (Standard Product Unit)：标准化产品单位，是商品信息聚合的最小单位，如"iPhone 15"
> - **SKU** (Stock Keeping Unit)：库存量单位，是物理上不可分割的最小存货单元，如"iPhone 15 黑色 128G"
> - 一个SPU对应多个SKU（不同规格组合）

**Q2: 商品库存如何防止超卖？**

> **答**：
> 1. 数据库乐观锁：`UPDATE ... SET num = num - 1 WHERE id = ? AND num > 0`
> 2. Redis预扣：使用Lua脚本原子操作
> 3. 分布式锁：高并发场景下先获取锁再操作
> 4. 消息队列削峰：下单请求先入队，异步处理

**Q3: 商品搜索为什么用ES而不是MySQL？**

> **答**：
> - MySQL全文索引性能差，中文分词不友好
> - ES支持复杂的多字段搜索、聚合分析
> - ES天然分布式，支持水平扩展
> - ES相关性打分更精准

**Q4: 商品分类树如何高效查询？**

> **答**：
> - 方案1：完整树缓存到Redis
> - 方案2：前端懒加载，按需查子节点
> - 方案3：使用闭包表存储所有祖先-后代关系

</details>

---

## 参考资料

- [MyBatis-Plus官方文档](https://baomidou.com/)
- [Elasticsearch官方文档](https://www.elastic.co/guide/en/elasticsearch/reference/current/index.html)
- [Spring Data Elasticsearch](https://spring.io/projects/spring-data-elasticsearch)
- [电商商品模型设计](https://www.infoq.cn/article/product-model-design)

---

*文档版本: v1.0*
*最后更新: 2026-06-17*
*基于现有代码分析与扩展*
