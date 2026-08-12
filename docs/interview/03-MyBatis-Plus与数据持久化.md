# MyBatis-Plus与数据持久化——实训项目面试题精讲

> 本文档基于"云商城商品服务"项目实战源码，深度剖析MyBatis-Plus核心原理与最佳实践。涵盖从基础CRUD到插件机制、从性能优化到架构设计的全链路知识体系，适用于Java后端初中高级面试准备。

---

## 目录

- [基础篇](#基础篇)
  - [1. MyBatis vs MyBatis-Plus：核心区别与设计哲学](#1-mybatis-vs-mybatis-plus核心区别与设计哲学)
  - [2. 常用实体类注解详解](#2-常用实体类注解详解)
  - [3. BaseMapper内置方法体系](#3-basemapper内置方法体系)
  - [4. 条件构造器使用全解](#4-条件构造器使用全解)
- [进阶篇](#进阶篇)
  - [5. 分页插件原理与源码分析](#5-分页插件原理与源码分析)
  - [6. 自动填充与MetaObjectHandler](#6-自动填充与metaobjecthandler)
  - [7. 逻辑删除原理与实战](#7-逻辑删除原理与实战)
  - [8. 条件构造器源码深度分析](#8-条件构造器源码深度分析)
  - [9. 主键策略选择与分布式ID](#9-主键策略选择与分布式id)
- [高级篇](#高级篇)
  - [10. 插件机制与拦截器链](#10-插件机制与拦截器链)
  - [11. 自定义TypeHandler：数据加密/解密实战](#11-自定义typehandler数据加密解密实战)
  - [12. 多数据源配置方案](#12-多数据源配置方案)
  - [13. 分库分表设计思路](#13-分库分表设计思路)
  - [14. SQL性能分析与优化](#14-sql性能分析与优化)
  - [15. 非法SQL拦截的设计思想](#15-非法sql拦截的设计思想)

---

## 基础篇

### 1. MyBatis vs MyBatis-Plus：核心区别与设计哲学

#### 面试题

> 请从设计思想、开发效率、扩展性三个维度，对比分析 MyBatis 与 MyBatis-Plus 的核心区别。项目中为什么选择 MyBatis-Plus？

#### 考察点

- 对ORM框架的理解深度
- 对"约定优于配置"思想的认知
- 架构取舍的辩证思维

#### 参考答案

**1. 设计思想对比**

| 维度 | MyBatis | MyBatis-Plus |
|------|---------|--------------|
| 定位 | 半自动ORM框架，SQL由开发者完全掌控 | MyBatis的增强工具，在MyBatis基础上只做增强不做改变 |
| 核心哲学 | 手写SQL，最大灵活性 | 自动CRUD，减少样板代码 |
| 侵入性 | 完全自主控制SQL | 零侵入，可与MyBatis混合使用 |

**2. 开发效率对比**

```java
// MyBatis方式：需要手动编写Mapper接口 + XML映射文件
// 接口定义
public interface UserMapper {
    User selectById(Long id);
    List<User> selectByName(String name);
    int insert(User user);
    int updateById(User user);
}

// XML映射文件：需要手动编写SQL
// <select id="selectById">SELECT * FROM user WHERE id = #{id}</select>

// MyBatis-Plus方式：继承BaseMapper，零SQL
public interface UserMapper extends BaseMapper<User> {
    // 无需编写任何方法，BaseMapper已提供
}
// 直接使用：userMapper.selectById(1L);
// userMapper.selectList(new LambdaQueryWrapper<>().eq(User::getName, "张三"));
```

**3. 扩展性对比**

- **MyBatis**：强项在于复杂SQL、多表联查、存储过程等场景，开发者可以精细控制每一条SQL。
- **MyBatis-Plus**：在保留MyBatis全部能力的基础上，通过条件构造器、分页插件、自动填充等机制大幅提升开发效率。对于复杂查询，仍可使用MyBatis的XML映射方式。

**4. 项目中的选择理由**

在云商城项目中，商品服务包含大量单表CRUD操作（如SKU信息、品牌、分类等），MyBatis-Plus的BaseMapper可以消除约70%的重复SQL编写工作。同时，对于复杂统计查询（如`ProductStatisticsService`中的聚合查询），仍可通过QueryWrapper或原生XML灵活处理，两者互补。

---

### 2. 常用实体类注解详解

#### 面试题

> 请逐一说明 MyBatis-Plus 中 @TableName、@TableId、@TableField 三个注解的核心属性与使用场景，并结合项目中的SkuInfo实体类举例。

#### 考察点

- 对ORM映射机制的掌握
- 注解属性的细节理解
- 实际项目中的最佳实践

#### 参考答案

**1. @TableName —— 表名映射**

```java
@TableName("sku_info")
public class SkuInfo implements Serializable {
    // ...
}
```

| 属性 | 说明 | 默认值 |
|------|------|--------|
| `value` | 数据库表名 | 实体类名（驼峰转下划线） |
| `schema` | 数据库Schema | 无 |
| `autoResultMap` | 是否自动构建ResultMap | `false` |
| `keepGlobalPrefix` | 是否保持全局表前缀 | `false` |

**设计要点**：当实体类名与表名不一致时使用。MyBatis-Plus默认开启驼峰转下划线（`userName` -> `user_name`），若表名不遵循此规则，需显式指定`value`。

**2. @TableId —— 主键注解**

```java
@TableId(value = "id", type = IdType.ASSIGN_ID)
private Long id;
```

| 属性 | 说明 | 使用场景 |
|------|------|----------|
| `value` | 数据库主键字段名 | 字段名与属性名不一致时 |
| `type` | 主键生成策略 | 见主键策略面试题 |

**IdType枚举的核心选项**：

| IdType | 说明 | 适用场景 |
|--------|------|----------|
| `AUTO` | 数据库自增 | MySQL单库，ID连续 |
| `ASSIGN_ID` | 雪花算法（分布式ID） | 分布式环境，推荐 |
| `ASSIGN_UUID` | UUID | 无需有序的场景 |
| `INPUT` | 手动输入 | 业务自定义ID |
| `NONE` | 无状态 | 跟随全局配置 |

**3. @TableField —— 非主键字段映射**

```java
@TableField(value = "create_time", fill = FieldFill.INSERT)
private LocalDateTime createTime;

@TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
private LocalDateTime updateTime;

@TableField(value = "deleted", fill = FieldFill.INSERT)
@TableLogic
private Integer deleted;

@TableField("sku_name")
private String skuName;

// 非数据库字段: 无@TableField注解且无对应列
private String htmlUrl;
```

| 属性 | 说明 | 典型场景 |
|------|------|----------|
| `value` | 数据库字段名 | 字段名与属性名不一致时 |
| `exist` | 是否为数据库字段，默认为true | `exist = false`标记非数据库字段 |
| `fill` | 自动填充策略 | 时间、状态等自动填充字段 |
| `select` | 是否参与查询 | `select = false`排除敏感字段 |
| `update` | 更新时的SQL片段 | 自增等特殊更新逻辑 |

**4. 项目实战源码分析**

从SkuInfo实体类中可以看到完整的最佳实践模式：

```java
@TableName("sku_info")
public class SkuInfo implements Serializable {
    @TableId("id")           // 主键，使用默认策略
    private Long id;

    @TableField("sku_name")  // 显式指定字段映射
    private String skuName;

    @TableField(value = "create_time", fill = FieldFill.INSERT)  // 插入时自动填充
    private LocalDateTime createTime;

    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE) // 插入+更新时填充
    private LocalDateTime updateTime;

    @TableField(value = "deleted", fill = FieldFill.INSERT)
    @TableLogic              // 逻辑删除
    private Integer deleted;

    private String htmlUrl;  // 无@TableField注解且无对应数据库列 → 非数据库字段
}
```

**关键注意点**：对于非数据库字段，无需添加`@TableField(exist = false)`，MyBatis-Plus会自动识别无对应列的字段并进行忽略。但建议显式标注以增加可读性。

---

### 3. BaseMapper内置方法体系

#### 面试题

> BaseMapper<T> 提供了哪些核心方法？请按CRUD分类说明，并指出每类方法的最佳实践。

#### 考察点

- 对MyBatis-Plus基础能力的全面掌握
- 方法使用场景的辨别能力

#### 参考答案

**BaseMapper核心方法分类**（以项目中SkuInfoMapper为例）：

```java
public interface SkuInfoMapper extends BaseMapper<SkuInfo> {
    // 无需额外定义任何方法
}
```

**1. Insert 插入方法**

| 方法 | 说明 | 最佳实践 |
|------|------|----------|
| `int insert(T entity)` | 插入一条记录 | 实体类中配置@TableId和@TableField(fill)可自动处理主键和填充字段 |

**2. Delete 删除方法**

| 方法 | 说明 | 最佳实践 |
|------|------|----------|
| `int deleteById(Serializable id)` | 根据主键删除 | 开启逻辑删除后，实际执行UPDATE |
| `int deleteByMap(Map<String, Object>)` | 根据Map条件删除 | 不推荐，可读性差 |
| `int delete(Wrapper<T> wrapper)` | 根据Wrapper条件删除 | 批量删除推荐使用 |
| `int deleteBatchIds(Collection<?>)` | 批量删除 | 项目中使用：`skuInfoMapper.deleteBatchIds(skuIds)` |

**3. Update 更新方法**

| 方法 | 说明 | 最佳实践 |
|------|------|----------|
| `int updateById(T entity)` | 根据主键更新 | 只会更新非null字段 |
| `int update(T entity, Wrapper<T> wrapper)` | 根据Wrapper条件更新 | 批量更新推荐，如`ProductBatchService`中的批量上架/下架 |

**4. Select 查询方法**

| 方法 | 说明 | 最佳实践 |
|------|------|----------|
| `T selectById(Serializable id)` | 根据主键查询 | 单条记录查询 |
| `List<T> selectList(Wrapper<T> wrapper)` | 查询列表 | 配合LambdaQueryWrapper动态条件 |
| `List<T> selectBatchIds(Collection<?>)` | 批量主键查询 | IN查询，注意ID数量限制 |
| `T selectOne(Wrapper<T> wrapper)` | 查询一条记录 | 预期只有一条结果时使用 |
| `Integer selectCount(Wrapper<T> wrapper)` | 查询总数 | 优化：COUNT查询不需要SELECT所有字段 |
| `List<Map<String, Object>> selectMaps(Wrapper<T> wrapper)` | 查询Map列表 | 聚合查询专用，如品牌统计 |
| `Page<T> selectPage(Page<T> page, Wrapper<T> wrapper)` | 分页查询 | 配合PaginationInnerInterceptor使用 |

**5. 项目实战中的典型用法**

```java
// 1. 分页查询 ProductQueryService
Page<SkuInfo> page = new Page<>(queryDTO.getPageNum(), queryDTO.getPageSize());
return skuInfoMapper.selectPage(page, queryWrapper);

// 2. 聚合查询 ProductStatisticsService
QueryWrapper<SkuInfo> queryWrapper = new QueryWrapper<>();
queryWrapper.select("brand_name", "COUNT(*) as cnt");
queryWrapper.groupBy("brand_name");
List<Map<String, Object>> maps = skuInfoMapper.selectMaps(queryWrapper);

// 3. 批量更新 ProductBatchService
LambdaUpdateWrapper<SkuInfo> updateWrapper = new LambdaUpdateWrapper<>();
updateWrapper.in(SkuInfo::getId, skuIds).set(SkuInfo::getStatus, 0);
skuInfoMapper.update(null, updateWrapper);
```

---

### 4. 条件构造器使用全解

#### 面试题

> MyBatis-Plus 提供了 QueryWrapper、LambdaQueryWrapper、LambdaQueryChainWrapper 三种条件构造器，请说明它们之间的区别与适用场景，并结合项目中的ProductQueryService分析LambdaQueryWrapper的最佳实践。

#### 考察点

- 条件构造器体系的理解
- Lambda表达式的运用
- 动态SQL拼接能力

#### 参考答案

**1. 三种Wrapper对比**

| 类型 | 特点 | 优势 | 劣势 | 适用场景 |
|------|------|------|------|----------|
| `QueryWrapper` | 字符串字段名 | 灵活，支持聚合函数 | 字段名硬编码，无编译期检查 | 聚合查询（如`ProductStatisticsService`） |
| `LambdaQueryWrapper` | Lambda字段引用 | 编译期类型安全，重构友好 | 不支持聚合函数字符串 | 绝大多数动态条件查询 |
| `LambdaQueryChainWrapper` | 链式调用+直接执行 | 无需传参给Mapper，代码更简洁 | 需持有Mapper引用 | 简单查询，快速开发 |

**2. LambdaQueryWrapper动态条件拼接 —— ProductQueryService源码分析**

```java
@Service
public class ProductQueryService {
    private final SkuInfoMapper skuInfoMapper;

    public Page<SkuInfo> queryProducts(ProductQueryDTO queryDTO) {
        // 步骤1：创建Lambda条件构造器
        LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();

        // 步骤2：动态拼接条件（核心：null值判断）
        if (StringUtils.hasText(queryDTO.getProductName())) {
            queryWrapper.like(SkuInfo::getSkuName, queryDTO.getProductName());
        }
        if (queryDTO.getBrandId() != null) {
            queryWrapper.eq(SkuInfo::getBrandId, queryDTO.getBrandId());
        }
        if (queryDTO.getCategoryId() != null) {
            queryWrapper.eq(SkuInfo::getCategoryId, queryDTO.getCategoryId());
        }
        // 价格区间：智能判断三个边界情况
        if (queryDTO.getMinPrice() != null && queryDTO.getMaxPrice() != null) {
            queryWrapper.between(SkuInfo::getPrice, queryDTO.getMinPrice(), queryDTO.getMaxPrice());
        } else if (queryDTO.getMinPrice() != null) {
            queryWrapper.gt(SkuInfo::getPrice, queryDTO.getMinPrice());
        } else if (queryDTO.getMaxPrice() != null) {
            queryWrapper.le(SkuInfo::getPrice, queryDTO.getMaxPrice());
        }
        // 默认条件：商品状态为正常
        queryWrapper.eq(SkuInfo::getStatus, 0);

        // 步骤3：排序
        if ("price_asc".equals(queryDTO.getSort())) {
            queryWrapper.orderByAsc(SkuInfo::getPrice);
        } else if ("price_desc".equals(queryDTO.getSort())) {
            queryWrapper.orderByDesc(SkuInfo::getPrice);
        } else {
            queryWrapper.orderByDesc(SkuInfo::getId);
        }

        // 步骤4：指定查询字段（性能优化）
        queryWrapper.select(
            SkuInfo::getId, SkuInfo::getSkuName, SkuInfo::getPrice,
            SkuInfo::getSkuDefaultImg, SkuInfo::getBrandName
        );

        // 步骤5：执行分页查询
        Page<SkuInfo> page = new Page<>(queryDTO.getPageNum(), queryDTO.getPageSize());
        return skuInfoMapper.selectPage(page, queryWrapper);
    }
}
```

**3. LambdaQueryChainWrapper 链式调用示例**

```java
// ProductChainQueryService 中的链式查询
public List<SkuInfo> chainQuery1() {
    return new LambdaQueryChainWrapper<>(skuInfoMapper)
            .eq(SkuInfo::getStatus, 0)
            .ge(SkuInfo::getPrice, 1000)
            .like(SkuInfo::getSkuName, "iPhone")
            .orderByDesc(SkuInfo::getPrice)
            .list();
}
```

**4. 常用条件方法速查表**

| 方法 | 说明 | SQL片段 |
|------|------|---------|
| `eq` | 等于 | `column = value` |
| `ne` | 不等于 | `column <> value` |
| `gt` / `ge` | 大于 / 大于等于 | `column > value` / `column >= value` |
| `lt` / `le` | 小于 / 小于等于 | `column < value` / `column <= value` |
| `between` | 区间 | `column BETWEEN v1 AND v2` |
| `like` | 模糊匹配 | `column LIKE '%value%'` |
| `likeLeft` | 左模糊 | `column LIKE '%value'` |
| `likeRight` | 右模糊（推荐，可走索引） | `column LIKE 'value%'` |
| `in` | IN查询 | `column IN (v1, v2, ...)` |
| `isNull` | IS NULL | `column IS NULL` |
| `orderByAsc` / `orderByDesc` | 排序 | `ORDER BY column ASC/DESC` |
| `groupBy` | 分组 | `GROUP BY column` |
| `last` | 追加SQL片段 | 直接拼接到SQL末尾（注意SQL注入风险） |
| `select` | 指定查询字段 | 替代`SELECT *`，优化性能 |

**5. 聚合查询时为什么用QueryWrapper而非LambdaQueryWrapper？**

LambdaQueryWrapper通过Lambda表达式引用字段，但聚合函数（如`COUNT(*)`、`AVG(price)`）不是实体类的字段，无法通过Lambda引用。因此聚合查询必须使用QueryWrapper：

```java
// 正确：QueryWrapper支持字符串聚合函数
QueryWrapper<SkuInfo> qw = new QueryWrapper<>();
qw.select("brand_name", "COUNT(*) as cnt", "AVG(price) as avgPrice");
qw.groupBy("brand_name");

// 错误：LambdaQueryWrapper不支持聚合函数字符串
// LambdaQueryWrapper<SkuInfo> lqw = new LambdaQueryWrapper<>();
// lqw.select(SkuInfo::getBrandName); // 只能引用实体类字段
```

---

## 进阶篇

### 5. 分页插件原理与源码分析

#### 面试题

> MyBatis-Plus 的分页插件是如何工作的？请从MyBatis拦截器机制讲起，说明分页插件拦截了什么、做了什么，以及项目中如何配置和使用。

#### 考察点

- MyBatis插件机制的理解
- 分页实现原理
- 物理分页与逻辑分页的区别

#### 参考答案

**1. 物理分页 vs 逻辑分页**

| 类型 | 原理 | 性能 | 代表 |
|------|------|------|------|
| 物理分页 | 数据库层分页，SQL层面执行LIMIT | 高，只传输需要的数据 | MyBatis-Plus分页插件 |
| 逻辑分页 | 一次性查询全部数据，内存中截取 | 低，数据量大时OOM风险 | RowBounds |

**2. 分页插件原理（三步走）**

```
请求发起 → MyBatis-Plus拦截器 → SQL解析与改写 → 执行 → 返回
```

**第一步：拦截StatementHandler.prepare()**

`PaginationInnerInterceptor`实现了MyBatis的`Interceptor`接口，拦截`StatementHandler`的`prepare`方法。当检测到`MappedStatement`的返回类型是`Page`时，触发拦截逻辑。

**第二步：SQL改写**

```sql
-- 原始SQL（MyBatis-Plus自动生成）
SELECT * FROM sku_info WHERE status = 0 ORDER BY id DESC

-- 改写后的SQL1：COUNT查询（自动包裹）
SELECT COUNT(*) FROM sku_info WHERE status = 0

-- 改写后的SQL2：分页查询（自动拼接LIMIT）
SELECT * FROM sku_info WHERE status = 0 ORDER BY id DESC LIMIT 0, 10
```

**第三步：组装Page对象**

将COUNT结果和分页数据组装到`Page<T>`对象中，返回给调用方。

**3. 项目中的配置**

```java
@Configuration
public class MyBatisPlusConfig {
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        // 添加分页拦截器
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor());
        // 添加非法SQL拦截器
        interceptor.addInnerInterceptor(new IllegalSQLInnerInterceptor());
        return interceptor;
    }
}
```

**4. 客户端使用**

```java
Page<SkuInfo> page = new Page<>(queryDTO.getPageNum(), queryDTO.getPageSize());
return skuInfoMapper.selectPage(page, queryWrapper);
```

**5. 深分页优化（来自ProductChainQueryService）**

```java
// 传统分页问题：LIMIT 100000, 10 会扫描100010条记录
// 优化方案：游标分页（基于ID）
public List<SkuInfo> deepPaginationOptimized(Long lastId, Integer pageSize) {
    LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();
    if (lastId != null && lastId > 0) {
        queryWrapper.lt(SkuInfo::getId, lastId);  // 游标条件
    }
    queryWrapper.eq(SkuInfo::getStatus, 0)
            .orderByDesc(SkuInfo::getId)
            .last("LIMIT " + pageSize);
    return skuInfoMapper.selectList(queryWrapper);
}
```

**6. 核心源码解析（PaginationInnerInterceptor）**

```java
// 伪代码：核心拦截逻辑
public void beforeQuery(Executor executor, MappedStatement ms, Object parameter,
                        RowBounds rowBounds, ResultHandler resultHandler, BoundSql boundSql) {
    // 1. 判断是否为分页查询
    if (parameter instanceof Page) {
        Page<?> page = (Page<?>) parameter;
        // 2. 自动生成COUNT查询
        if (page.isSearchCount()) {
            String countSql = buildCountSql(boundSql.getSql());
            // 执行COUNT查询
        }
        // 3. 改写SQL添加LIMIT
        String pageSql = buildPageSql(boundSql.getSql(), page);
        // 通过反射修改BoundSql中的SQL
        ReflectUtil.setFieldValue(boundSql, "sql", pageSql);
    }
}
```

---

### 6. 自动填充与MetaObjectHandler

#### 面试题

> MyBatis-Plus 的自动填充功能是如何实现的？MetaObjectHandler 接口的核心方法是什么？在云商城项目中，哪些字段使用了自动填充？如果填充失败会有什么影响？

#### 考察点

- 自动填充的实现机制
- 元数据对象操作
- 项目中字段设计规范

#### 参考答案

**1. 自动填充原理**

MyBatis-Plus通过`MetaObjectHandler`接口，在SQL执行前拦截插入/更新操作，通过`MetaObject`（MyBatis的元数据对象，基于反射操作实体属性）来设置字段值。

**核心流程**：
```
执行insert/update → TableInfo解析字段fill属性 → 调用MetaObjectHandler → MetaObject反射设置值 → 生成完整SQL
```

**2. MetaObjectHandler接口方法**

```java
public interface MetaObjectHandler {
    // 插入时填充
    void insertFill(MetaObject metaObject);
    // 更新时填充
    void updateFill(MetaObject metaObject);

    // 严格填充（推荐）：字段值为null或不存在时才填充
    default boolean strictInsertFill(MetaObject metaObject, String fieldName, 
                                      Class<?> fieldType, Object fieldVal) { ... }
    default boolean strictUpdateFill(MetaObject metaObject, String fieldName,
                                      Class<?> fieldType, Object fieldVal) { ... }
}
```

**3. 项目中自动填充的实现**

```java
class AutoFieldFillHandler implements MetaObjectHandler {
    @Override
    public void insertFill(MetaObject metaObject) {
        // 插入时填充：创建时间、修改时间、删除标记、状态
        strictInsertFill(metaObject, "createTime", LocalDateTime.class, LocalDateTime.now());
        strictInsertFill(metaObject, "updateTime", LocalDateTime.class, LocalDateTime.now());
        strictInsertFill(metaObject, "deleted", Integer.class, 0);      // 未删除
        strictInsertFill(metaObject, "status", Integer.class, 0);       // 正常
        strictInsertFill(metaObject, "defaultStatus", Integer.class, 1); // 默认
        strictInsertFill(metaObject, "payType", Integer.class, 0);      // 待付款
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        // 更新时填充：只修改更新时间
        strictUpdateFill(metaObject, "updateTime", LocalDateTime.class, LocalDateTime.now());
    }
}
```

**4. 实体类中的Fill配置**

```java
@TableField(value = "create_time", fill = FieldFill.INSERT)       // 仅插入时填充
private LocalDateTime createTime;

@TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE) // 插入+更新时填充
private LocalDateTime updateTime;

@TableField(value = "deleted", fill = FieldFill.INSERT)            // 逻辑删除初始值
private Integer deleted;
```

**FieldFill枚举取值**：

| 值 | 说明 | 使用场景 |
|----|------|----------|
| `DEFAULT` | 默认不处理 | 普通字段 |
| `INSERT` | 插入时填充 | 创建时间、初始状态 |
| `UPDATE` | 更新时填充 | 更新时间 |
| `INSERT_UPDATE` | 插入和更新时填充 | 需要双向维护的字段 |

**5. 注意事项**

- **`strictInsertFill` vs `insertFill`**：严格模式会在字段已有值时跳过填充，避免覆盖手动设置的值；非严格模式会强制覆盖。
- **性能影响**：严格模式需通过反射检查字段值，轻微性能损耗，安全性更高。
- **字段类型必须匹配**：`strictInsertFill`的`fieldType`参数必须与实体类字段类型一致，否则填充失败。

---

### 7. 逻辑删除原理与实战

#### 面试题

> 请说明 MyBatis-Plus 逻辑删除的实现原理。项目中是如何配置的？逻辑删除后的查询会自动加上什么条件？如何查询已删除的数据？

#### 考察点

- 逻辑删除的实现机制
- SQL拦截与改写
- 数据恢复与审计场景

#### 参考答案

**1. 逻辑删除原理**

MyBatis-Plus的逻辑删除并非通过删除操作拦截，而是通过**全局的SQL注入器**，在自动生成的SQL中自动追加`deleted=0`条件。

**核心机制**：
```
delete操作 → 被改写为update操作（UPDATE table SET deleted=1 WHERE id=?）
select操作 → 自动追加WHERE条件: AND deleted=0
```

**2. 项目中的配置**

```java
// 实体类配置（SkuInfo.java）
@TableField(value = "deleted", fill = FieldFill.INSERT)
@TableLogic
private Integer deleted;
```

无需额外全局配置，只要实体类字段上标注`@TableLogic`即可生效。

**3. 自动填充初始值**

通过`MetaObjectHandler`在插入时自动设置`deleted=0`：

```java
strictInsertFill(metaObject, "deleted", Integer.class, 0);
```

**4. 逻辑删除后的SQL变化**

| 操作 | 原生SQL | 逻辑删除后SQL |
|------|---------|---------------|
| `deleteById(1)` | `DELETE FROM sku_info WHERE id=1` | `UPDATE sku_info SET deleted=1 WHERE id=1` |
| `selectList()` | `SELECT * FROM sku_info` | `SELECT * FROM sku_info WHERE deleted=0` |
| `selectById(1)` | `SELECT * FROM sku_info WHERE id=1` | `SELECT * FROM sku_info WHERE id=1 AND deleted=0` |
| `deleteBatchIds(ids)` | `DELETE FROM sku_info WHERE id IN (...)` | `UPDATE sku_info SET deleted=1 WHERE id IN (...)` |

**5. 如何查询已删除的数据？**

```java
// 方式1：在Mapper XML中手动编写SQL，忽略逻辑删除条件
@Select("SELECT * FROM sku_info WHERE deleted = 1")
List<SkuInfo> selectDeletedList();

// 方式2：使用原生MyBatis方式，不经过MyBatis-Plus的SQL注入器
// 方式3：全局配置逻辑删除字段后，也可以通过Wrapper的last()方法追加条件
// 但注意不会有自动过滤
```

**6. 批量逻辑删除在项目中的使用（ProductBatchService）**

```java
@Transactional(rollbackFor = Exception.class)
public boolean batchDelete(List<Long> skuIds) {
    if (skuIds == null || skuIds.isEmpty()) {
        return false;
    }
    // 配置@TableLogic后，deleteBatchIds会自动转换为UPDATE
    return skuInfoMapper.deleteBatchIds(skuIds) > 0;
}
```

**7. 逻辑删除的优缺点**

| 优点 | 缺点 |
|------|------|
| 数据可恢复，误删可找回 | 查询性能下降（索引效率降低） |
| 保留数据历史轨迹，便于审计 | 唯一索引约束受影响（重复数据问题） |
| 实现软删除，业务语义清晰 | 需要额外的存储空间和索引维护 |

---

### 8. 条件构造器源码深度分析

#### 面试题

> LambdaQueryWrapper 是如何通过 Lambda 表达式获取字段名的？请从源码层面分析 `SkuInfo::getSkuName` 是如何转换为数据库列名 `sku_name` 的。

#### 考察点

- Java反射与Lambda表达式原理
- 序列化与SerializedLambda
- MyBatis-Plus底层实现

#### 参考答案

**1. 核心原理：SerializedLambda**

`LambdaQueryWrapper`通过Java的`SerializedLambda`机制解析Lambda表达式，获取方法引用信息，进而推导出字段名。

**2. 源码链路分析**

```java
// 第一步：用户调用
queryWrapper.eq(SkuInfo::getSkuName, "iPhone");

// 第二步：eq方法接收SFunction参数
// SFunction<T, R> 是一个函数式接口，继承了Serializable
@FunctionalInterface
public interface SFunction<T, R> extends Function<T, R>, Serializable {
    // 继承了Serializable，使得Lambda对象可以被序列化
}

// 第三步：LambdaMeta解析
// 核心类：LambdaMeta
// 通过SerializedLambda获取方法信息
public class LambdaMeta {
    // 获取SerializedLambda
    SerializedLambda lambda = SerializedLambda.resolve(function);

    // 从SerializedLambda中提取信息
    String implMethodName = lambda.getImplMethodName();  // "getSkuName"
    String implClassName = lambda.getImplClassName();     // "itcast.cloud.mall...SkuInfo"

    // 方法名 → 属性名
    // "getSkuName" → "SkuName" → "skuName"
    String propertyName = PropertyNamer.methodToProperty(implMethodName);

    // 属性名 → 数据库列名
    // "skuName" → "sku_name"（驼峰转下划线）
    String columnName = camelToUnderline(propertyName);
}
```

**3. 完整转换链路**

```
SkuInfo::getSkuName
    → SerializedLambda.getImplMethodName() = "getSkuName"
    → PropertyNamer.methodToProperty("getSkuName") = "skuName"
    → camelToUnderline("skuName") = "sku_name"
    → 最终SQL: WHERE sku_name = 'iPhone'
```

**4. 为什么SFunction要继承Serializable？**

```java
// 关键点：Lambda表达式在Java中默认不会生成SerializedLambda
// 只有函数式接口继承了Serializable，编译器才会生成writeReplace方法
// 通过writeReplace可以获取SerializedLambda对象

// 对比：
// Function<T, R> → 不继承Serializable → 无法获取Lambda元信息
// SFunction<T, extends Serializable> → 继承Serializable → 可获取Lambda元信息
```

**5. 为什么LambdaQueryWrapper比QueryWrapper更安全？**

```java
// QueryWrapper：字符串方式，编译期无法检查
QueryWrapper<SkuInfo> qw = new QueryWrapper<>();
qw.eq("sku_name", "iPhone");   // 编译通过，但若字段名拼写错误，运行时才报错
qw.eq("sku_nme", "iPhone");    // 编译通过，运行时报错（列不存在）

// LambdaQueryWrapper：Lambda方式，编译期检查
LambdaQueryWrapper<SkuInfo> lqw = new LambdaQueryWrapper<>();
lqw.eq(SkuInfo::getSkuName, "iPhone");  // 编译期检查，重构友好
// lqw.eq(SkuInfo::getSkuNme, "iPhone"); // 编译时报错，尽早发现问题
```

---

### 9. 主键策略选择与分布式ID

#### 面试题

> MyBatis-Plus 提供了多种主键生成策略，请说明 IdType.ASSIGN_ID（雪花算法）的实现原理及其在分布式场景下的优势。项目中为什么使用 ASSIGN_ID 而非 AUTO？

#### 考察点

- 分布式ID生成策略
- 雪花算法原理
- 数据库分片场景下的主键设计

#### 参考答案

**1. 主键策略对比**

| 策略 | 原理 | 优势 | 劣势 | 推荐场景 |
|------|------|------|------|----------|
| `AUTO` | 数据库自增ID | 简单，有序 | 分库分表ID冲突，依赖数据库 | 单库单表 |
| `ASSIGN_ID` | 雪花算法（Snowflake） | 分布式唯一，趋势递增，高可用 | 时钟回拨问题 | 分布式系统（推荐） |
| `ASSIGN_UUID` | 32位UUID | 绝对唯一，生成简单 | 无序，索引性能差，存储空间大 | 无需排序的场景 |
| `INPUT` | 手动输入 | 完全由业务控制 | 需自行保证唯一性 | 业务ID有特殊规则 |

**2. 雪花算法原理**

雪花算法生成的ID是一个64位Long型整数，结构如下：

```
 0 | 0000000000 | 00000 | 00000 | 000000000000
 符号位(1bit) | 时间戳(41bit) | 机器ID(10bit) | 序列号(12bit)
```

- **符号位**：1bit，始终为0（正数）
- **时间戳**：41bit，毫秒级时间戳（可自定义起始时间，约可用69年）
- **机器ID**：10bit，可部署1024个节点
- **序列号**：12bit，同一毫秒内可生成4096个ID

```
ID组成 = 1bit(0) + 41bit(时间戳差值) + 10bit(机器ID) + 12bit(序列号)
```

**3. 项目中为什么使用ASSIGN_ID？**

```java
// SkuInfo、SpuInfo、Brand、Category等所有实体类均使用
@TableId(value = "id", type = IdType.ASSIGN_ID)
private Long id;
```

原因：
- **分布式环境**：云商城是微服务架构，多个服务独立部署，AUTO自增在分库分表场景下ID会冲突
- **趋势递增**：雪花算法生成的ID是趋势递增的，对B+树索引友好，插入性能高于UUID
- **Long类型**：占用8字节，比UUID（16字节）节省一半存储空间，索引效率更高
- **无需额外依赖**：不像发号器方案（Redis/数据库Sequence）需要额外组件，降低系统复杂度

**4. 雪花算法的时钟回拨问题**

```java
// 问题：服务器时钟回拨会导致ID重复
// MyBatis-Plus的解决方案：
// 1. 短暂回拨（<1秒）：等待时钟追上
// 2. 大幅回拨：抛出异常
// 3. 也可通过自定义WorkId规避（如使用Redis/数据库记录上次时间戳）

// 生产环境建议：使用NTP服务并开启时钟步进（slew）模式，而非跳跃（step）模式
// 或使用第三方ID生成服务（如美团的Leaf、百度的UidGenerator）
```

---

## 高级篇

### 10. 插件机制与拦截器链

#### 面试题

> MyBatis-Plus 的插件机制基于 MyBatis 的拦截器链实现。请详细说明 MybatisPlusInterceptor 的设计原理，以及分页拦截器和非法SQL拦截器在同一个拦截器链中是如何协同工作的。

#### 考察点

- MyBatis拦截器机制深度理解
- 责任链设计模式
- 插件协同工作原理

#### 参考答案

**1. MyBatis的四大拦截对象**

MyBatis允许拦截器中拦截以下四个核心接口：

| 拦截对象 | 作用 | 拦截方法 |
|----------|------|----------|
| `Executor` | SQL执行器 | `update`, `query`, `commit`, `rollback` |
| `StatementHandler` | SQL语句处理器 | `prepare`, `parameterize`, `batch`, `update`, `query` |
| `ParameterHandler` | 参数处理器 | `getParameterObject`, `setParameters` |
| `ResultSetHandler` | 结果集处理器 | `handleResultSets`, `handleOutputParameters` |

**2. MybatisPlusInterceptor 的设计原理**

MyBatis-Plus将多个内置拦截器统一管理，采用**责任链模式**：

```java
public class MybatisPlusInterceptor implements Interceptor {
    // 内部维护一个有序的拦截器列表
    private List<InnerInterceptor> interceptors = new ArrayList<>();

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        // 按顺序执行每个InnerInterceptor
        for (InnerInterceptor inner : interceptors) {
            inner.beforeQuery(...);  // 查询前拦截
            inner.beforeUpdate(...); // 更新前拦截
        }
        // 执行原始SQL
        Object result = invocation.proceed();
        // 后置处理
        for (InnerInterceptor inner : interceptors) {
            inner.afterQuery(...);   // 查询后处理
        }
        return result;
    }
}
```

**3. 项目中插件的注册顺序**

```java
@Bean
public MybatisPlusInterceptor mybatisPlusInterceptor() {
    MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
    // 先注册分页拦截器
    interceptor.addInnerInterceptor(new PaginationInnerInterceptor());
    // 再注册非法SQL拦截器
    interceptor.addInnerInterceptor(new IllegalSQLInnerInterceptor());
    return interceptor;
}
```

**拦截器链执行顺序**：
```
请求 → MybatisPlusInterceptor.intercept()
    → PaginationInnerInterceptor.beforeQuery()  // 1. 改写SQL加分页
    → IllegalSQLInnerInterceptor.beforeQuery()  // 2. 检查SQL合法性
    → invocation.proceed()                      // 3. 执行SQL
    → PaginationInnerInterceptor.afterQuery()   // 4. 组装Page结果
    → IllegalSQLInnerInterceptor.afterQuery()   // 5. 后置检查
    → 返回结果
```

**4. 多个拦截器如何处理冲突？**

MyBatis-Plus通过`InnerInterceptor`接口统一了拦截点，各个拦截器只关注自己的逻辑：

```java
public interface InnerInterceptor {
    // 查询前处理（分页、非法SQL检查都在此阶段）
    default void beforeQuery(Executor executor, MappedStatement ms, Object parameter,
                             RowBounds rowBounds, ResultHandler resultHandler, BoundSql boundSql) {
        // 各拦截器各自实现
    }
    // 更新前处理
    default void beforeUpdate(Executor executor, MappedStatement ms, Object parameter) {
        // 各拦截器各自实现
    }
}
```

**5. 自定义拦截器示例**

```java
// 自定义SQL执行时间监控拦截器
@Component
@Intercepts({
    @Signature(type = StatementHandler.class, method = "query", args = {Statement.class, ResultHandler.class}),
    @Signature(type = StatementHandler.class, method = "update", args = {Statement.class})
})
public class SqlCostInterceptor implements Interceptor {
    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        long startTime = System.currentTimeMillis();
        try {
            return invocation.proceed();
        } finally {
            long cost = System.currentTimeMillis() - startTime;
            if (cost > 1000) {
                // 慢SQL告警
                log.warn("Slow SQL detected, cost: {}ms", cost);
            }
        }
    }
}
```

---

### 11. 自定义TypeHandler：数据加密/解密实战

#### 面试题

> 在实际项目中，手机号、身份证号等敏感数据需要加密存储。请设计一个基于 MyBatis-Plus TypeHandler 的字段加密方案，说明如何实现透明加密/解密。

#### 考察点

- TypeHandler原理
- 数据安全设计
- AOP思想在持久层的应用

#### 参考答案

**1. TypeHandler原理**

MyBatis的`TypeHandler`用于实现Java类型与JDBC类型之间的转换。MyBatis-Plus继承了这一机制，可以在数据入库和出库时自动进行转换。

```
入库时：Java String → TypeHandler.setParameter() → 加密 → JDBC VARCHAR
出库时：JDBC VARCHAR → TypeHandler.getResult() → 解密 → Java String
```

**2. 实现方案**

```java
/**
 * 数据加密/解密TypeHandler
 * 透明加密：应用层无感知，数据库存储密文
 */
public class EncryptTypeHandler extends BaseTypeHandler<String> {

    // 加密密钥（实际应配置在密钥管理服务中）
    private static final String SECRET_KEY = "YourSecretKey";

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i,
                                     String parameter, JdbcType jdbcType) throws SQLException {
        // 入库时加密
        ps.setString(i, encrypt(parameter));
    }

    @Override
    public String getNullableResult(ResultSet rs, String columnName) throws SQLException {
        // 出库时解密
        String value = rs.getString(columnName);
        return value == null ? null : decrypt(value);
    }

    @Override
    public String getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        String value = rs.getString(columnIndex);
        return value == null ? null : decrypt(value);
    }

    @Override
    public String getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        String value = cs.getString(columnIndex);
        return value == null ? null : decrypt(value);
    }

    private String encrypt(String value) {
        // 使用AES加密
        // return AES.encrypt(value, SECRET_KEY);
        return value;
    }

    private String decrypt(String value) {
        // 使用AES解密
        // return AES.decrypt(value, SECRET_KEY);
        return value;
    }
}
```

**3. 在实体类中使用**

```java
@TableName("user")
public class User {
    @TableId
    private Long id;

    @TableField(typeHandler = EncryptTypeHandler.class)
    private String phone;  // 手机号，数据库中存储为密文

    @TableField(typeHandler = EncryptTypeHandler.class)
    private String idCard; // 身份证号，数据库中存储为密文

    private String username; // 普通字段，明文存储
}
```

**4. 注意事项**

| 要点 | 说明 |
|------|------|
| 索引失效 | 加密后的字段无法进行模糊查询和范围查询 |
| 批量操作 | 批量更新时TypeHandler依然生效，需注意性能 |
| 密钥管理 | 密钥不应硬编码在代码中，应使用配置中心或KMS |
| 查询限制 | 如需按加密字段查询，需提供加密后的值进行精确匹配 |

**5. 扩展方案：注解驱动**

```java
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface EncryptField {
    String algorithm() default "AES";
}

// 在MyBatis-Plus配置中注册全局TypeHandler，扫描@EncryptField注解自动处理
```

---

### 12. 多数据源配置方案

#### 面试题

> 在微服务架构中，一个服务可能需要连接多个数据库。请说明基于 MyBatis-Plus 的多数据源配置方案，包括动态数据源切换的实现思路。

#### 考察点

- 多数据源架构设计
- AbstractRoutingDataSource原理
- 事务管理

#### 参考答案

**1. 多数据源方案对比**

| 方案 | 原理 | 适用场景 | 复杂度 |
|------|------|----------|--------|
| 分包方式 | 不同包路径使用不同数据源 | 数据源固定，职责清晰 | 低 |
| 注解方式 | @DS注解动态切换 | 方法级别灵活切换 | 中 |
| 动态路由 | AbstractRoutingDataSource | 动态数据源切换，如租户隔离 | 高 |

**2. 基于MyBatis-Plus-Plus的@DS注解方案**

推荐使用`dynamic-datasource-spring-boot-starter`（MyBatis-Plus官方推荐）：

```yaml
spring:
  datasource:
    dynamic:
      primary: master # 默认数据源
      datasource:
        master:
          url: jdbc:mysql://localhost:3306/mall_product
          username: root
          password: root
        slave:
          url: jdbc:mysql://localhost:3306/mall_product_slave
          username: root
          password: root
        order:
          url: jdbc:mysql://localhost:3306/mall_order
          username: root
          password: root
```

```java
@Service
@DS("master")  // 类级别默认数据源
public class ProductService {

    @DS("slave")  // 方法级别：读操作走从库
    public Page<SkuInfo> queryProducts(ProductQueryDTO dto) {
        // ...
    }

    @DS("master")  // 方法级别：写操作走主库
    @Transactional
    public boolean batchOnline(List<Long> skuIds) {
        // ...
    }
}
```

**3. AbstractRoutingDataSource 原理**

```java
public class DynamicDataSource extends AbstractRoutingDataSource {
    // 使用ThreadLocal保存当前线程的数据源key
    private static final ThreadLocal<String> DATASOURCE_HOLDER = new ThreadLocal<>();

    @Override
    protected Object determineCurrentLookupKey() {
        return DATASOURCE_HOLDER.get();  // 返回当前线程的数据源key
    }

    public static void setDataSource(String key) {
        DATASOURCE_HOLDER.set(key);
    }

    public static void clear() {
        DATASOURCE_HOLDER.remove();
    }
}
```

**4. 事务注意事项**

```java
// 重要：事务中数据源切换不生效！
// 事务开启时，Connection已经获取，@DS注解无法切换数据源

@Transactional
@DS("slave")  // 此时@DS不会生效，事务内仍使用master数据源
public void doSomething() {
    // ...
}

// 解决方法：将不同数据源的操作放到不同方法中，分别开启事务
```

---

### 13. 分库分表设计思路

#### 面试题

> 云商城项目随着业务增长，商品表数据量可能达到千万甚至亿级。请设计一个合理的分库分表方案，并说明与 MyBatis-Plus 的集成方式。

#### 考察点

- 分库分表策略设计
- 分片键选择
- 与ORM框架的集成

#### 参考答案

**1. 分库分表策略设计**

**垂直分库**：按业务域拆分
```
mall_product（商品库）→ 商品表、SKU表、品牌表、分类表
mall_order（订单库）  → 订单表、订单详情表
mall_user（用户库）   → 用户表、地址表
```

**水平分表**：按分片键拆分
```
sku_info_0, sku_info_1, sku_info_2, ..., sku_info_15  （共16张表）
```

**2. 分片键选择**

| 分片键 | 方案 | 优势 | 劣势 |
|--------|------|------|------|
| 商品ID | ID取模分片 | 查询指定商品时精准定位 | 范围查询跨分片 |
| 分类ID | 分类维度分片 | 同一分类数据集中 | 热门分类数据倾斜 |
| 品牌ID | 品牌维度分片 | 品牌维度查询高效 | 大品牌数据倾斜 |

**推荐方案**：使用**商品ID（雪花算法生成）** 作为分片键，取模分片。

**3. 基于Apache ShardingSphere的集成**

```yaml
# ShardingSphere 配置
spring:
  shardingsphere:
    datasource:
      names: ds0, ds1
      ds0:
        url: jdbc:mysql://localhost:3306/mall_product_0
      ds1:
        url: jdbc:mysql://localhost:3306/mall_product_1
    rules:
      sharding:
        tables:
          sku_info:
            actual-data-nodes: ds$->{0..1}.sku_info_$->{0..7}
            table-strategy:
              standard:
                sharding-column: id
                sharding-algorithm-name: table-mod
            database-strategy:
              standard:
                sharding-column: id
                sharding-algorithm-name: db-mod
        sharding-algorithms:
          table-mod:
            type: MOD
            props:
              sharding-count: 8
          db-mod:
            type: MOD
            props:
              sharding-count: 2
```

**4. 分片后的查询限制**

```java
// 支持：基于分片键的查询
skuInfoMapper.selectById(182734918234L);  // 精准定位到单表，高效

// 支持：分片键IN查询
skuInfoMapper.selectBatchIds(idList);     // 路由到多个表，UNION ALL

// 不支持（或性能差）：非分片键查询
LambdaQueryWrapper<SkuInfo> wrapper = new LambdaQueryWrapper<>();
wrapper.eq(SkuInfo::getSkuName, "iPhone");  // 需广播到所有分片，全表扫描

// 解决方案：建立索引表（分片键 → 非分片键的映射关系）
// 或使用Elasticsearch做全文搜索
```

**5. 分页查询的挑战**

分库分表后的分页不再是简单的LIMIT OFFSET，而是需要在多个分片上分别查询、再合并排序，复杂度随分片数量增长。

---

### 14. SQL性能分析与优化

#### 面试题

> 请结合项目中的EXPLAIN执行计划详解文档，说明如何分析SQL性能瓶颈，并给出至少5条具体的SQL优化建议，结合MyBatis-Plus的实现方式说明。

#### 考察点

- SQL执行计划分析能力
- 索引优化策略
- MyBatis-Plus层面的性能优化手段

#### 参考答案

**1. EXPLAIN执行计划核心指标**

| 列名 | 说明 | 优化目标 |
|------|------|----------|
| `type` | 访问类型 | 避免ALL，达到ref或range |
| `key` | 实际使用的索引 | 确认使用了预期的索引 |
| `rows` | 预估扫描行数 | 越小越好 |
| `Extra` | 额外信息 | 避免Using filesort和Using temporary |

**type访问类型排序**（从优到劣）：
```
system > const > eq_ref > ref > range > index > ALL
```

**2. 项目中常见的性能问题与优化方案**

**优化1：避免SELECT *，只查询必要字段**

```java
// 优化前：SELECT * FROM sku_info WHERE status = 0
queryWrapper.select();  // 默认查询所有字段

// 优化后：SELECT id, sku_name, price FROM sku_info WHERE status = 0
queryWrapper.select(SkuInfo::getId, SkuInfo::getSkuName, SkuInfo::getPrice);
```

**优化2：排除大字段，减少IO**

```java
// 优化：排除images等大字段
queryWrapper.select(SkuInfo.class, field -> {
    String columnName = field.getColumn();
    return !"images".equals(columnName) && !"sku_attribute".equals(columnName);
});
```

**优化3：使用索引字段查询**

```java
public List<SkuInfo> queryWithIndex(Long categoryId, Long brandId) {
    LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();
    // 先查索引字段，提高查询效率
    queryWrapper.eq(SkuInfo::getCategoryId, categoryId)  // 分类索引
            .eq(SkuInfo::getBrandId, brandId)            // 品牌索引
            .eq(SkuInfo::getStatus, 0);                  // 状态索引
    return skuInfoMapper.selectList(queryWrapper);
}
```

**优化4：深分页用游标代替OFFSET**

```java
// 问题：LIMIT 100000, 10 会扫描100010条记录
// 优化：使用ID游标，每次从上次查询的最后一条开始
public List<SkuInfo> deepPaginationOptimized(Long lastId, Integer pageSize) {
    LambdaQueryWrapper<SkuInfo> queryWrapper = new LambdaQueryWrapper<>();
    if (lastId != null && lastId > 0) {
        queryWrapper.lt(SkuInfo::getId, lastId);  // 游标
    }
    queryWrapper.eq(SkuInfo::getStatus, 0)
            .orderByDesc(SkuInfo::getId)
            .last("LIMIT " + pageSize);
    return skuInfoMapper.selectList(queryWrapper);
}
```

**优化5：批量查询避免N+1问题**

```java
// 错误示例：N+1次查询
for (SpuInfo spu : spuList) {
    List<SkuInfo> skuList = skuInfoService.listBySpuId(spu.getId()); // N次查询
}

// 优化：一次IN查询
public List<SkuInfo> batchQueryOptimized(List<Long> spuIds) {
    if (spuIds == null || spuIds.isEmpty()) return List.of();
    return new LambdaQueryChainWrapper<>(skuInfoMapper)
            .in(SkuInfo::getSpuId, spuIds)
            .eq(SkuInfo::getStatus, 0)
            .list();  // 一次查询
}
```

**优化6：COUNT查询优化**

```java
// COUNT查询不需要SELECT所有字段，MyBatis-Plus会自动优化
// SELECT COUNT(*) 比 SELECT * 效率高
Long count = skuInfoMapper.selectCount(
    new LambdaQueryWrapper<SkuInfo>().eq(SkuInfo::getStatus, 0)
);
```

**优化7：联合索引遵循最左前缀**

```sql
-- 创建联合索引
CREATE INDEX idx_brand_category ON sku_info_test(brand_id, category_id);

-- 有效：使用联合索引第一列
SELECT * FROM sku_info_test WHERE brand_id = 1;  -- type: ref

-- 有效：使用联合索引两列
SELECT * FROM sku_info_test WHERE brand_id = 1 AND category_id = 1;  -- type: ref

-- 失效：跳过第一列，只使用第二列（违反最左前缀）
SELECT * FROM sku_info_test WHERE category_id = 1;  -- type: ALL（全表扫描）
```

**3. 索引失效场景汇总**

| 场景 | 错误示例 | 正确写法 |
|------|----------|----------|
| 对索引列运算 | `WHERE price + 100 > 3000` | `WHERE price > 2900` |
| 前缀模糊查询 | `WHERE sku_name LIKE '%Pro'` | `WHERE sku_name LIKE 'Pro%'` |
| 隐式类型转换 | `WHERE brand_name = 123` | `WHERE brand_name = '123'` |
| OR条件部分无索引 | `WHERE a = 1 OR b = 2` | 拆分UNION或给b加索引 |

---

### 15. 非法SQL拦截的设计思想

#### 面试题

> MyBatis-Plus 提供了 IllegalSQLInnerInterceptor 用于拦截非法SQL。请说明它拦截了哪些类型的SQL，设计思想是什么？在云商城项目中，为什么要配置这个拦截器？

#### 考察点

- 安全防护意识
- 拦截器设计思想
- 全表扫描与数据风险的识别

#### 参考答案

**1. IllegalSQLInnerInterceptor 拦截的SQL类型**

| 拦截类型 | 具体场景 | 风险 |
|----------|----------|------|
| 全表更新 | `UPDATE sku_info SET status = 1`（无WHERE条件） | 误操作导致所有数据被修改 |
| 全表删除 | `DELETE FROM sku_info`（无WHERE条件） | 误操作导致所有数据被删除 |
| 全表查询 | `SELECT * FROM sku_info`（无WHERE条件，数据量大时） | 内存溢出、数据库压力过大 |
| 全表排序 | `SELECT * FROM sku_info ORDER BY price`（无WHERE条件） | 全表扫描+文件排序 |

**2. 设计思想**

**核心思想：防御性编程 + 安全兜底**

```
用户操作 → MyBatis-Plus拦截器链 → IllegalSQLInnerInterceptor
    → 解析SQL语句（JSqlParser）
    → 判断是否包含WHERE条件
    → 无WHERE条件且是UPDATE/DELETE/SELECT大表 → 拦截并抛出异常
    → 有WHERE条件或非危险操作 → 放行
```

**3. 项目中配置的意义**

```java
@Bean
public MybatisPlusInterceptor mybatisPlusInterceptor() {
    MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
    interceptor.addInnerInterceptor(new PaginationInnerInterceptor());
    interceptor.addInnerInterceptor(new IllegalSQLInnerInterceptor());  // 安全兜底
    return interceptor;
}
```

在云商城项目中，非法SQL拦截器起到以下作用：

- **防止生产事故**：避免开发或运维人员在控制台或脚本中执行无WHERE条件的UPDATE/DELETE
- **代码审查兜底**：即使代码审查遗漏了危险操作，拦截器也能在运行时拦截
- **数据安全**：防止API调用方通过SQL注入等方式执行全表操作

**4. 底层实现原理**

```java
// 伪代码：IllegalSQLInnerInterceptor 核心逻辑
public class IllegalSQLInnerInterceptor implements InnerInterceptor {

    @Override
    public void beforeQuery(Executor executor, MappedStatement ms, Object parameter,
                            RowBounds rowBounds, ResultHandler resultHandler, BoundSql boundSql) {
        // 1. 获取原始SQL
        String sql = boundSql.getSql();

        // 2. 使用JSqlParser解析SQL，获取语法树
        Statement statement = CCJSqlParserUtil.parse(sql);

        // 3. 判断SQL类型
        if (statement instanceof Update) {
            Update update = (Update) statement;
            // 4. 检查是否存在WHERE条件
            if (update.getWhere() == null) {
                throw new MybatisPlusException("Prohibition of full table update");
            }
        } else if (statement instanceof Delete) {
            Delete delete = (Delete) statement;
            if (delete.getWhere() == null) {
                throw new MybatisPlusException("Prohibition of full table deletion");
            }
        } else if (statement instanceof Select) {
            // 对于SELECT，检查是否可能造成全表扫描
            // ...
        }
    }
}
```

**5. 扩展思考：自定义SQL安全策略**

```java
// 在IllegalSQLInnerInterceptor基础上，可以扩展更多安全策略：
// 1. 超时拦截：超过指定时间阈值的SQL自动终止
// 2. 行数限制：返回结果超过N行的SQL自动截断
// 3. 敏感表保护：对特定表（如user表）的DELETE操作二次确认
// 4. 慢SQL日志：记录执行时间超过阈值的SQL
```

---

## 总结

MyBatis-Plus在云商城商品服务中的运用，体现了"增强而非替代、简化而非削弱"的设计哲学。从基础的BaseMapper CRUD到高级的插件机制、从Lambda条件构造器到分页拦截器，每一层都在MyBatis的坚实基础上提供了更有生产力的抽象。

**面试核心要点回顾**：

| 层次 | 重点 | 项目实践 |
|------|------|----------|
| 基础 | 实体注解、BaseMapper、条件构造器 | SkuInfo实体、ProductQueryService |
| 进阶 | 分页原理、自动填充、逻辑删除、主键策略 | MyBatisPlusConfig、AutoFieldFillHandler |
| 高级 | 插件机制、性能优化、安全拦截、分库分表 | ProductChainQueryService、EXPLAIN分析 |

在面试中，不仅要展示对API的熟练使用，更要体现对底层原理的理解和架构设计的思考。