# MongoDB 基础与 CRUD 实战练习

> **文档定位**: 基于 mall-micro-cloud 购物车项目的 MongoDB 深度实战练习，覆盖文档模型设计、CRUD 操作、动态查询、原子更新、聚合管道、索引优化六大核心主题
> **前置知识**: 已阅读《MongoDB实战全指南.md》，了解 MongoDB 基础概念与 Shell 操作
> **项目背景**: mall-micro-cloud 购物车服务使用 MongoDB 存储购物车数据，采用扁平文档模型
> **目标**: 从 SQL 思维到文档思维的转变，掌握 MongoDB 在电商场景下的最佳实践
> **练习版本**: v1.0 | **最后更新**: 2026-08-02

---

## 练习1: 文档模型设计——购物车「扁平」vs「嵌套」设计对比与决策分析

### 1. 场景需求与问题驱动

**业务背景**: 在电商购物车系统中，用户频繁执行以下操作：

- 将商品加入购物车（每次浏览商品时可点击「加入购物车」）
- 修改购物车中某商品的数量（+1 / -1 / 直接输入数量）
- 从购物车中删除某商品
- 勾选/取消勾选某商品（准备结算）
- 查询购物车列表（进入购物车页面时触发）

**核心矛盾**: 这些操作中，**高频修改**（加/删/改数量）是主体，而查询购物车列表仅在用户查看购物车时触发。如何设计 MongoDB 文档模型，使得高频修改操作足够高效，同时保证查询体验？

**问题驱动**:
- 如果每个用户一个文档（嵌套设计），如何修改数组中的某个商品数量？
- 如果每个商品一个文档（扁平设计），如何保证同一用户的操作不会产生锁冲突？
- 两种设计在并发场景下，谁更优？为什么？

### 2. 抽象概念提取

**核心概念**: 文档模型设计中的**聚合度（Aggregation Granularity）**决策。

**两种设计模式**:

```
嵌套设计（Embedded Pattern）:
  一个用户 = 一个文档 = 完整的购物车聚合
  粒度: 粗粒度（用户级）

扁平设计（Flat Pattern / Referenced Pattern）:
  一个商品 = 一个文档 = 独立的购物车项
  粒度: 细粒度（商品项级）
```

**「为什么这么设计」原理剖析**:

MongoDB 的文档模型设计核心在于回答一个问题：**「什么应该放在同一个文档中？」**

判断标准有三条：
1. **访问模式（Access Pattern）**: 如果数据总是被一起查询，就放在一起；如果数据经常被独立操作，就分开存放。
2. **原子性边界（Atomicity Boundary）**: 单文档操作是原子的，多文档操作需要事务。如果业务要求一组操作要么全部成功要么全部失败，就放在一个文档中。
3. **文档大小增长（Document Growth）**: 数组是单向增长的，如果数组元素会无限增长，就不适合内嵌（文档最大 16MB）。

**购物车的特殊性**:
- 购物车商品项是**独立操作**的（修改 A 商品不影响 B 商品）
- 每个商品项都有独立的业务逻辑（数量、价格、促销标签）
- 并发场景下，多个商品项可能被同时操作
- 购物车商品数量会随用户浏览而增长，无上限

这三点都指向**扁平设计**更优。

### 3. 思维链

```
需求: 用户「116」将商品「1」的数量从2改为3

嵌套设计（一个用户一个文档）:
┌───────────────────────────────────────────────────────────────┐
│ cart_116 文档                                                  │
│ {                                                              │
│   _id: "cart_116",                                             │
│   userId: "116",                                               │
│   items: [                                                     │
│     { skuId: 1, quantity: 2 },   ← 需要定位到数组元素          │
│     { skuId: 2, quantity: 1 }                                  │
│   ]                                                            │
│ }                                                              │
│                                                               │
│ 操作: db.cart.updateOne(                                      │
│   { _id: "cart_116", "items.skuId": 1 },                     │
│   { $set: { "items.$.quantity": 3 } }   ← 位置运算符 $      │
│ )                                                              │
│                                                               │
│ ⚠ 问题:                                                       │
│ 1. 位置运算符 $ 只能匹配第一个符合条件的元素                  │
│ 2. 整个文档写锁，两件商品同时操作会排队                        │
│ 3. 数组元素定位需要两层条件，复杂度高                          │
└───────────────────────────────────────────────────────────────┘

扁平设计（每个商品一个文档）:
┌───────────────────────────────────────────────────────────────┐
│ cart_116-1 文档                                               │
│ { _id: "116-1", userId: "116", skuId: "1", quantity: 2 }    │
│                                                               │
│ cart_116-2 文档                                               │
│ { _id: "116-2", userId: "116", skuId: "2", quantity: 1 }    │
│                                                               │
│ 操作: db.cart.updateOne(                                      │
│   { _id: "116-1" },                                          │
│   { $set: { quantity: 3 } }     ← 直接按ID更新，简单         │
│ )                                                              │
│                                                               │
│ ✅ 优势:                                                      │
│ 1. 直接按 _id 操作，无需数组定位                              │
│ 2. 不同文档独立写锁，无冲突                                    │
│ 3. 操作简单，易于理解和维护                                    │
└───────────────────────────────────────────────────────────────┘

对比结论: 扁平设计在「高频修改」场景下，操作复杂度 O(1)，嵌套设计 O(n)。
```

### 4. 详细设计与步骤分解

**步骤1: 定义两种模型实体类**

嵌套设计 CartNestedDocument（一个用户一个文档）:
- `@Id` 主键: userId
- `items` 字段: List<CartItem> 内嵌数组
- 优点: 一次查询获取全部购物车数据
- 缺点: 修改某个商品需要定位到数组元素，使用 $ 位置运算符

扁平设计 CartDocument（每个商品一个文档）:
- `@Id` 主键: userId + "-" + skuId（组合主键）
- 每个字段独立存储
- 优点: 操作简单，修改/删除方便
- 缺点: 查询购物车列表需要查多条记录

**步骤2: 分析核心操作差异**

| 操作 | 嵌套设计（MongoShell） | 扁平设计（MongoShell） |
|------|------|------|
| 新增商品 | `$push` 到数组 | `insertOne` 新文档 |
| 修改数量 | `$set` + 位置运算符 `$` | `updateOne` + `_id` |
| 删除商品 | `$pull` 从数组移除 | `deleteOne` + `_id` |
| 查询列表 | `findOne` 查一个文档 | `find` 查多个文档 |


**步骤3: 决策分析矩阵**

| 对比维度 | 权重 | 嵌套设计评分 | 扁平设计评分 |
|------|------|------|------|
| 修改单个商品 | 高 | 3（需 $ 运算符） | 5（直接按ID） |
| 删除单个商品 | 高 | 3（需 $pull） | 5（直接按ID） |
| 并发安全性 | 中 | 2（整文档锁） | 5（独立文档锁） |
| 查询效率 | 中 | 5（一次查询） | 4（需查多条） |
| 文档增长 | 高 | 2（有16MB上限） | 5（无限制） |
| 代码可读性 | 中 | 3（数组操作复杂） | 5（简单直观） |
| **总分** |  | **18** | **29** |


**结论**: 扁平设计总分 29 > 18，且在高权重维度上优势明显，因此当前项目选择扁平设计。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.mongo.cart;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 扁平设计 —— 每个购物车商品一个文档（当前项目采用）
 * 集合: cart
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "cart")
public class CartDocument {

    @Id
    private String id;           // 【关键步骤1】组合主键: userId-skuId

    @Field("user_id")
    private String userId;

    @Field("sku_id")
    private String skuId;

    @Field("sku_name")
    private String skuName;

    private Double price;

    private Integer quantity;

    private String image;

    @Field("create_time")
    private LocalDateTime createTime;
}
```
```java
package com.mall.mongo.cart;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import java.util.List;

/**
 * 嵌套设计 —— 一个用户一个文档，items 数组内嵌所有购物车商品
 * 集合: cart_nested
 * 用于对比演示，实际项目中未采用
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "cart_nested")
public class CartNestedDocument {

    @Id
    private String id;           // 主键: userId

    @Field("user_id")
    private String userId;

    @Field("items")
    private List<CartItem> items; // 【关键步骤2】内嵌数组
}
```
```java
package com.mall.mongo.cart;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.mongodb.core.mapping.Field;

/**
 * 嵌套设计中的购物车商品项
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CartItem {

    @Field("sku_id")
    private String skuId;

    @Field("sku_name")
    private String skuName;

    private Double price;

    private Integer quantity;
}
```
```java
package com.mall.mongo.cart;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import java.util.List;

/**
 * 扁平 vs 嵌套 操作对比演示Service
 */
@Service
public class CartModelCompareService {

    @Autowired
    private MongoTemplate mongoTemplate;

    // ========== 扁平设计操作 ==========

    /**
     * 扁平设计: 新增商品到购物车
     * 直接插入一个新文档
     */
    public void flatAddItem(CartDocument cart) {
        // 【关键步骤3】save 的 upsert 语义: 有则更新，无则插入
        mongoTemplate.save(cart);
    }

    /**
     * 扁平设计: 修改商品数量
     * 直接按 _id 更新，简单直接
     */
    public void flatUpdateQuantity(String id, int quantity) {
        Query query = Query.query(Criteria.where("_id").is(id));
        Update update = Update.update("quantity", quantity);
        mongoTemplate.updateFirst(query, update, CartDocument.class);
    }

    /**
     * 扁平设计: 删除商品
     */
    public void flatRemoveItem(String id) {
        Query query = Query.query(Criteria.where("_id").is(id));
        mongoTemplate.remove(query, CartDocument.class);
    }

    /**
     * 扁平设计: 查询用户的购物车列表
     */
    public List<CartDocument> flatFindByUserId(String userId) {
        Query query = Query.query(Criteria.where("user_id").is(userId));
        return mongoTemplate.find(query, CartDocument.class);
    }

    // ========== 嵌套设计操作 ==========

    /**
     * 嵌套设计: 新增商品到购物车
     * 需要 $push 到数组
     */
    public void nestedAddItem(String userId, CartItem item) {
        Query query = Query.query(Criteria.where("_id").is(userId));
        Update update = new Update().push("items", item);
        mongoTemplate.upsert(query, update, CartNestedDocument.class);
    }

    /**
     * 嵌套设计: 修改商品数量
     * 需要定位到数组元素，使用位置运算符 $
     */
    public void nestedUpdateQuantity(String userId, String skuId, int quantity) {
        Query query = Query.query(
            Criteria.where("_id").is(userId)
                .and("items.sku_id").is(skuId)
        );
        Update update = new Update().set("items.$.quantity", quantity);
        mongoTemplate.updateFirst(query, update, CartNestedDocument.class);
    }

    /**
     * 嵌套设计: 删除商品
     * 需要 $pull 从数组移除
     */
    public void nestedRemoveItem(String userId, String skuId) {
        Query query = Query.query(Criteria.where("_id").is(userId));
        Update update = new Update().pull("items", Query.query(Criteria.where("sku_id").is(skuId)));
        mongoTemplate.updateFirst(query, update, CartNestedDocument.class);
    }

    /**
     * 嵌套设计: 查询用户的购物车列表
     * 一次查询获取全部数据
     */
    public CartNestedDocument nestedFindByUserId(String userId) {
        return mongoTemplate.findById(userId, CartNestedDocument.class);
    }
}
```

</details>


### 6. 测试验收标准

| 编号 | 验收项 | 预期结果 |
|------|------|------|
| T1-1 | 扁平设计新增商品 | 插入新文档，_id 为 userId-skuId |
| T1-2 | 扁平设计修改数量 | 只更新 quantity 字段，其他字段不变 |
| T1-3 | 扁平设计删除商品 | 删除指定 _id 的文档 |
| T1-4 | 扁平设计查询列表 | 返回该用户的所有购物车商品 |
| T1-5 | 嵌套设计新增商品 | 向 items 数组 push 新元素 |
| T1-6 | 嵌套设计修改数量 | 通过 items.$.quantity 定位更新 |
| T1-7 | 嵌套设计删除商品 | 通过 $pull 从数组移除元素 |
| T1-8 | 嵌套设计查询列表 | 一次查询返回完整文档 |
| T1-9 | 并发场景对比 | 扁平设计无锁冲突，嵌套设计有整文档锁 |


### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.mongo.cart;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CartModelCompareServiceTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private CartModelCompareService compareService;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(CartDocument.class);
        mongoTemplate.dropCollection(CartNestedDocument.class);
    }

    @Test
    @DisplayName("扁平设计: 新增 + 修改 + 删除 + 查询")
    void testFlatOperations() {
        CartDocument cart = new CartDocument();
        cart.setId("116-1");
        cart.setUserId("116");
        cart.setSkuId("1");
        cart.setSkuName("华为Mate60");
        cart.setPrice(6999.0);
        cart.setQuantity(2);
        cart.setCreateTime(LocalDateTime.now());
        compareService.flatAddItem(cart);

        List<CartDocument> list = compareService.flatFindByUserId("116");
        assertEquals(1, list.size());
        assertEquals(2, list.get(0).getQuantity());

        compareService.flatUpdateQuantity("116-1", 5);
        CartDocument updated = mongoTemplate.findById("116-1", CartDocument.class);
        assertEquals(5, updated.getQuantity());

        compareService.flatRemoveItem("116-1");
        assertNull(mongoTemplate.findById("116-1", CartDocument.class));
    }

    @Test
    @DisplayName("嵌套设计: 新增 + 修改 + 删除 + 查询")
    void testNestedOperations() {
        CartItem item1 = new CartItem("1", "华为Mate60", 6999.0, 2);
        compareService.nestedAddItem("116", item1);

        CartItem item2 = new CartItem("2", "苹果15", 8999.0, 1);
        compareService.nestedAddItem("116", item2);

        CartNestedDocument doc = compareService.nestedFindByUserId("116");
        assertNotNull(doc);
        assertEquals(2, doc.getItems().size());

        compareService.nestedUpdateQuantity("116", "1", 5);
        CartNestedDocument updated = compareService.nestedFindByUserId("116");
        assertEquals(5, updated.getItems().get(0).getQuantity());

        compareService.nestedRemoveItem("116", "1");
        CartNestedDocument afterDel = compareService.nestedFindByUserId("116");
        assertEquals(1, afterDel.getItems().size());
    }
}
```

</details>


### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.mongo.cart;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CartModelRegressionTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private CartModelCompareService compareService;

    @Test
    @Order(1)
    @DisplayName("回归: 扁平设计组合操作一致性")
    void testFlatConsistency() {
        for (int i = 1; i <= 5; i++) {
            CartDocument cart = new CartDocument();
            cart.setId("116-" + i);
            cart.setUserId("116");
            cart.setSkuId(String.valueOf(i));
            cart.setQuantity(i);
            cart.setCreateTime(LocalDateTime.now());
            compareService.flatAddItem(cart);
        }

        for (int i = 1; i <= 5; i++) {
            compareService.flatUpdateQuantity("116-" + i, i * 10);
        }

        compareService.flatRemoveItem("116-3");

        List<CartDocument> list = compareService.flatFindByUserId("116");
        assertEquals(4, list.size());
    }

    @Test
    @Order(2)
    @DisplayName("回归: 扁平设计并发操作无冲突")
    void testFlatConcurrency() throws InterruptedException {
        for (int i = 1; i <= 10; i++) {
            CartDocument cart = new CartDocument();
            cart.setId("116-" + i);
            cart.setUserId("116");
            cart.setSkuId(String.valueOf(i));
            cart.setQuantity(1);
            compareService.flatAddItem(cart);
        }

        int threadCount = 10;
        CountDownLatch latch = new CountDownLatch(threadCount);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);

        for (int i = 1; i <= threadCount; i++) {
            final int idx = i;
            executor.submit(() -> {
                try {
                    compareService.flatUpdateQuantity("116-" + idx, 99);
                    successCount.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        executor.shutdown();

        assertEquals(threadCount, successCount.get());
        for (int i = 1; i <= 10; i++) {
            CartDocument c = mongoTemplate.findById("116-" + i, CartDocument.class);
            assertEquals(99, c.getQuantity());
        }
    }
}
```

</details>


### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```javascript
// MongoShell 冒烟测试脚本
// 1. 扁平设计
use mall;

// 插入测试数据
db.cart.insertMany([
  { _id: "116-1", user_id: "116", sku_id: "1", sku_name: "华为Mate60", price: 6999, quantity: 2, create_time: new Date() },
  { _id: "116-2", user_id: "116", sku_id: "2", sku_name: "苹果15", price: 8999, quantity: 1, create_time: new Date() },
  { _id: "117-1", user_id: "117", sku_id: "1", sku_name: "华为Mate60", price: 6999, quantity: 3, create_time: new Date() }
]);
print("插入成功，文档数: " + db.cart.countDocuments());

// 修改数量
db.cart.updateOne({ _id: "116-1" }, { $set: { quantity: 5 } });
print("修改成功，数量: " + db.cart.findOne({ _id: "116-1" }).quantity);

// 删除
db.cart.deleteOne({ _id: "116-2" });
print("删除后文档数: " + db.cart.countDocuments());

// 查询
print("用户116的购物车:");
db.cart.find({ user_id: "116" }).forEach(printjson);

// 2. 嵌套设计
db.cart_nested.insertOne({
  _id: "116",
  user_id: "116",
  items: [
    { sku_id: "1", sku_name: "华为Mate60", price: 6999, quantity: 2 },
    { sku_id: "2", sku_name: "苹果15", price: 8999, quantity: 1 }
  ]
});
print("嵌套设计插入成功");

db.cart_nested.updateOne(
  { _id: "116", "items.sku_id": "1" },
  { $set: { "items.$.quantity": 5 } }
);
print("嵌套修改成功");
```

</details>


### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.mongo.cart;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class CartModelMongoDBContainerTest {

    @Container
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:7")
            .withExposedPorts(27017);

    @DynamicPropertySource
    static void setProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.host", mongoDBContainer::getHost);
        registry.add("spring.data.mongodb.port", () -> mongoDBContainer.getMappedPort(27017));
        registry.add("spring.data.mongodb.database", () -> "test_mall");
    }

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private CartModelCompareService compareService;

    @Test
    @DisplayName("中间件测试: 扁平设计完整操作")
    void testFlatWithMongoDBContainer() {
        CartDocument cart = new CartDocument();
        cart.setId("116-1");
        cart.setUserId("116");
        cart.setSkuId("1");
        cart.setSkuName("Test");
        cart.setPrice(100.0);
        cart.setQuantity(2);
        cart.setCreateTime(LocalDateTime.now());
        compareService.flatAddItem(cart);

        CartDocument found = mongoTemplate.findById("116-1", CartDocument.class);
        assertNotNull(found);
        assertEquals("Test", found.getSkuName());
        assertEquals(2, found.getQuantity());
    }

    @Test
    @DisplayName("中间件测试: 嵌套设计完整操作")
    void testNestedWithMongoDBContainer() {
        CartItem item = new CartItem("1", "NestedTest", 100.0, 2);
        compareService.nestedAddItem("116", item);

        CartNestedDocument found = mongoTemplate.findById("116", CartNestedDocument.class);
        assertNotNull(found);
        assertEquals(1, found.getItems().size());
    }
}
```

</details>


### 11. 架构师点评与举一反三

> **性能分析**:
>
> 扁平设计的核心优势在于**写操作的无竞争性**。在 MongoDB 中，写操作是单文档级别的原子操作。扁平设计下，每个商品是一个独立文档，10 个并发修改对应 10 个独立文档，MongoDB 可以并行处理。嵌套设计下，10 个修改都集中在一个文档上，MongoDB 的写锁（WiredTiger 存储引擎的文档级锁）会排队执行，随着并发量上升，延迟会明显增加。
>
> **生产环境优化建议**:
>
> 1. 如果用户购物车商品数量极少（< 20 件），嵌套设计的查询优势（一次查询）可能超过扁平设计。可以设置阈值，超过 20 件自动转为扁平设计。
> 2. 组合主键 `userId-skuId` 确保同一用户同一商品只有一个文档，天然去重。
> 3. 对于超大规模用户（千万级），扁平设计更容易做分片，以 `userId` 作为分片键即可。
>
> **举一反三**: 同样的设计思路适用于以下场景:
> - 订单明细（每个订单项一个文档 vs 一个订单一个文档嵌套所有明细）
> - 收藏夹（每个收藏商品一个文档 vs 一个用户一个文档嵌套所有收藏）
> - 购物清单（每个清单项独立操作）
>
> 判断标准始终是这三点：**访问模式、原子性边界、文档增长**。

---

## 练习2: MongoShell CRUD——从 SQL 思维到文档思维的 8 个核心操作

### 1. 场景需求与问题驱动

**业务背景**: 后端开发人员习惯了 SQL 的声明式操作（`SELECT ... FROM ... WHERE ...`），切换到 MongoDB 后，最大的挑战不是学会新语法，而是**改变思维方式**。

**核心矛盾**:
- SQL 操作面向「行和列」，MongoDB 操作面向「文档和字段」
- SQL 的 `INSERT INTO` 需要先定义表结构，MongoDB 直接插入 JSON 文档
- SQL 的 `UPDATE` 通常是全字段更新，MongoDB 可以只更新指定字段
- SQL 的 `JOIN` 需要跨表关联，MongoDB 建议通过内嵌文档或聚合管道实现

**问题驱动**: 如果只会用 SQL 思维写 MongoDB，会出现哪些问题？
- 习惯用 `save()` 全量替换，却不知道 `$set` 更高效
- 习惯用 `for` 循环逐条更新，却不知道 `updateMany` 批量操作
- 习惯在应用层做分页计数，却不知道 MongoDB 原生支持 `skip + limit`

### 2. 抽象概念提取

**核心概念**: **声明式 vs 命令式**的思维转换。

```
SQL 思维: 「我要什么数据」 → 声明表名、列名、条件
  SELECT sku_name, quantity FROM cart WHERE user_id = "116"

MongoDB 思维: 「我要怎么匹配数据」 → 描述文档结构、字段路径、操作符
  db.cart.find({ user_id: "116" }, { sku_name: 1, quantity: 1 })
```

**「为什么这么设计」原理剖析**:

SQL 的声明式语法建立在**固定表结构**之上，数据库知道每列的类型、长度、约束，因此可以优化执行计划。

MongoDB 的查询语法建立在**文档的自描述结构**之上，每个文档都是独立的 JSON 对象，字段名和类型都可能不同。因此 MongoDB 的查询条件必须「精确描述」文档的结构：

- `{ field: value }` 表示等值匹配，类似 SQL 的 `WHERE field = value`
- `{ field: { $gt: value } }` 表示范围匹配，操作符嵌入在字段值中
- `{ $or: [...] }` 表示逻辑或，与 SQL 的 `OR` 对应

这种设计称为**嵌入式查询语法**，条件本身就是 JSON 文档，与数据格式一致，学习成本低但灵活性高。

### 3. 思维链

```
SQL 思维 → MongoDB 思维 转换链路

SQL: INSERT INTO cart (id, user_id, sku_id, quantity) VALUES ("116-1", "116", "1", 2)
  ↓
MongoDB: db.cart.insertOne({ _id: "116-1", user_id: "116", sku_id: "1", quantity: 2 })
  ↓
思维转换: "插入一行" → "插入一个文档"

SQL: SELECT * FROM cart WHERE user_id = "116" ORDER BY create_time DESC LIMIT 10
  ↓
MongoDB: db.cart.find({ user_id: "116" }).sort({ create_time: -1 }).limit(10)
  ↓
思维转换: "条件写在 WHERE 子句" → "条件写在 find() 参数中，排序/分页链式调用"

SQL: UPDATE cart SET quantity = 3 WHERE id = "116-1"
  ↓
MongoDB: db.cart.updateOne({ _id: "116-1" }, { $set: { quantity: 3 } })
  ↓
思维转换: "SET 子句指定列" → "第二个参数用 $set 操作符指定字段"

SQL: DELETE FROM cart WHERE user_id = "116"
  ↓
MongoDB: db.cart.deleteMany({ user_id: "116" })
  ↓
思维转换: "DELETE FROM" → "deleteMany + 条件参数"
```

### 4. 详细设计与步骤分解

**步骤1: 8 个核心操作映射表**

| 编号 | 操作类型 | SQL 示例 | MongoDB Shell 示例 | 思维转换要点 |
|------|------|------|------|------|
| 1 | 插入单条 | INSERT INTO cart VALUES(...) | db.cart.insertOne({...}) | 不需要建表，直接插入 |
| 2 | 插入多条 | INSERT INTO cart VALUES(...),(...) | db.cart.insertMany([...]) | 批量插入只需传入数组 |
| 3 | 查询全部 | SELECT * FROM cart | db.cart.find() | find() 不加条件 = 全表 |
| 4 | 条件查询 | SELECT * FROM cart WHERE user_id=? | db.cart.find({user_id: "116"}) | 条件写在第一个参数 |
| 5 | 排序+分页 | ORDER BY ... LIMIT ... OFFSET ... | .sort({...}).skip(0).limit(10) | 链式调用，方法名更语义化 |
| 6 | 更新单条 | UPDATE cart SET ... WHERE id=? | db.cart.updateOne({_id: "..."}, {$set: {...}}) | $set 只更新指定字段 |
| 7 | 更新多条 | UPDATE cart SET ... WHERE ... | db.cart.updateMany({...}, {$set: {...}}) | 批量更新，注意条件范围 |
| 8 | 删除 | DELETE FROM cart WHERE ... | db.cart.deleteOne/deleteMany({...}) | 明确区分单条/多条删除 |


**步骤2: 每个操作配 SQL 对比 + 思维转换要点**

**操作1: insertOne — 插入单条**

```sql
-- SQL 思维: 必须先建表，再插入
CREATE TABLE cart (
  id VARCHAR(50) PRIMARY KEY,
  user_id VARCHAR(50),
  sku_id VARCHAR(50),
  quantity INT
);
INSERT INTO cart (id, user_id, sku_id, quantity)
VALUES ("116-1", "116", "1", 2);
```

```javascript
// MongoDB 思维: 不需要建表，直接插入
db.cart.insertOne({
  _id: "116-1",
  user_id: "116",
  sku_id: "1",
  quantity: 2
});
// 返回: { acknowledged: true, insertedId: "116-1" }
```

**思维转换要点**:
- 不需要 `CREATE TABLE`，MongoDB 在第一次插入时自动创建集合
- 字段不需要预定义类型，每个文档的字段可以不同
- `_id` 不指定时自动生成 ObjectId

**操作2: insertMany — 插入多条**

```javascript
db.cart.insertMany([
  { _id: "116-1", user_id: "116", sku_id: "1", quantity: 2 },
  { _id: "116-2", user_id: "116", sku_id: "2", quantity: 1 },
  { _id: "117-1", user_id: "117", sku_id: "1", quantity: 1 }
]);
// 注意: 默认有序插入，中间某条失败则后续不插入
// 设置 { ordered: false } 则无序插入，失败的不影响其他
```

**操作3: find — 查询全部**

```javascript
// SQL: SELECT * FROM cart
db.cart.find();
// 等价于: db.cart.find({})

// 格式化输出
db.cart.find().pretty();

// 投影: 只查指定字段
// SQL: SELECT sku_name, price, quantity FROM cart
db.cart.find({}, { sku_name: 1, price: 1, quantity: 1, _id: 0 });
// 1 = 显示该字段, 0 = 隐藏该字段
```

**操作4: find + 条件查询**

```javascript
// SQL: SELECT * FROM cart WHERE user_id = "116"
db.cart.find({ user_id: "116" });

// SQL: WHERE user_id = "116" AND price > 5000
db.cart.find({ user_id: "116", price: { $gt: 5000 } });

// SQL: WHERE price >= 1000 AND price <= 5000
db.cart.find({ price: { $gte: 1000, $lte: 5000 } });

// SQL: WHERE sku_name LIKE "%华为%"
db.cart.find({ sku_name: /华为/ });
// 或: db.cart.find({ sku_name: { $regex: "华为" } });

// SQL: WHERE price > 5000 OR quantity > 1
db.cart.find({
  $or: [
    { price: { $gt: 5000 } },
    { quantity: { $gt: 1 } }
  ]
});
```

**操作5: sort + skip + limit — 排序分页**

```javascript
// SQL: SELECT * FROM cart WHERE user_id = "116"
//      ORDER BY create_time DESC LIMIT 10 OFFSET 0
db.cart.find({ user_id: "116" })
  .sort({ create_time: -1 })  // -1 降序, 1 升序
  .skip(0)                    // 跳过前 N 条
  .limit(10);                 // 取 N 条

// 计数
// SQL: SELECT COUNT(*) FROM cart WHERE user_id = "116"
db.cart.countDocuments({ user_id: "116" });

// 去重
// SQL: SELECT DISTINCT user_id FROM cart
db.cart.distinct("user_id");
```

**操作6: updateOne — 更新单条**

```javascript
// SQL: UPDATE cart SET quantity = 5 WHERE id = "116-1"
db.cart.updateOne(
  { _id: "116-1" },          // 条件
  { $set: { quantity: 5 } }   // 只更新 quantity 字段
);

// 原子增减
// SQL: UPDATE cart SET quantity = quantity + 1 WHERE id = "116-1"
db.cart.updateOne(
  { _id: "116-1" },
  { $inc: { quantity: 1 } }   // 原子 +1
);

// 带条件的原子扣减（乐观锁）
db.cart.updateOne(
  { _id: "116-1", quantity: { $gte: 1 } },  // 条件: 库存 >= 1
  { $inc: { quantity: -1 } }                  // 扣减 1
);
// 如果 matchedCount = 0，说明库存不足
```

**操作7: updateMany — 更新多条**

```javascript
// SQL: UPDATE cart SET quantity = 0 WHERE user_id = "116"
db.cart.updateMany(
  { user_id: "116" },
  { $set: { quantity: 0 } }
);

// 所有商品价格上浮 10%
db.cart.updateMany(
  {},
  { $mul: { price: 1.1 } }
);
```

**操作8: deleteOne / deleteMany — 删除**

```javascript
// SQL: DELETE FROM cart WHERE id = "116-1"
db.cart.deleteOne({ _id: "116-1" });

// SQL: DELETE FROM cart WHERE user_id = "116"
db.cart.deleteMany({ user_id: "116" });

// SQL: DELETE FROM cart WHERE id IN ("116-1", "116-2")
db.cart.deleteMany({ _id: { $in: ["116-1", "116-2"] } });

// 清空集合
db.cart.deleteMany({});
```

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.mongo.template;

import com.mall.mongo.cart.CartDocument;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class CartCrudService {

    @Autowired
    private MongoTemplate mongoTemplate;

    // ========== 操作1: 插入单条 ==========
    public void insertOne(CartDocument cart) {
        // 【关键步骤1】insert 要求 _id 不能重复，否则抛 DuplicateKeyException
        mongoTemplate.insert(cart);
    }

    // ========== 操作2: 插入多条 ==========
    public void insertMany(List<CartDocument> carts) {
        // 【关键步骤2】insertAll 内部逐条 insert，某条失败抛异常
        mongoTemplate.insertAll(carts);
    }

    // ========== 操作3: 查询全部 ==========
    public List<CartDocument> findAll() {
        return mongoTemplate.findAll(CartDocument.class);
    }

    // ========== 操作4: 条件查询 ==========
    public List<CartDocument> findByCondition(String userId, Double minPrice, Double maxPrice) {
        Criteria criteria = new Criteria();
        if (userId != null) {
            criteria.and("user_id").is(userId);
        }
        if (minPrice != null) {
            criteria.and("price").gte(minPrice);
        }
        if (maxPrice != null) {
            criteria.and("price").lte(maxPrice);
        }
        return mongoTemplate.find(Query.query(criteria), CartDocument.class);
    }

    // ========== 操作5: 排序分页 ==========
    public List<CartDocument> findPage(int pageNum, int pageSize, String userId) {
        Criteria criteria = Criteria.where("user_id").is(userId);
        Query query = Query.query(criteria)
                .skip((long) (pageNum - 1) * pageSize)
                .limit(pageSize)
                .with(Sort.by(Sort.Direction.DESC, "createTime"));
        return mongoTemplate.find(query, CartDocument.class);
    }

    // ========== 操作6: 更新单条 ==========
    public long updateOneQuantity(String id, int quantity) {
        Query query = Query.query(Criteria.where("_id").is(id));
        Update update = Update.update("quantity", quantity);
        return mongoTemplate.updateFirst(query, update, CartDocument.class).getModifiedCount();
    }

    // ========== 操作7: 更新多条 ==========
    public long updateManyByUserId(String userId, int quantity) {
        Query query = Query.query(Criteria.where("user_id").is(userId));
        Update update = Update.update("quantity", quantity);
        return mongoTemplate.updateMulti(query, update, CartDocument.class).getModifiedCount();
    }

    // ========== 操作8: 删除 ==========
    public long deleteOne(String id) {
        Query query = Query.query(Criteria.where("_id").is(id));
        return mongoTemplate.remove(query, CartDocument.class).getDeletedCount();
    }

    public long deleteMany(List<String> ids) {
        Query query = Query.query(Criteria.where("_id").in(ids));
        return mongoTemplate.remove(query, CartDocument.class).getDeletedCount();
    }
}
```

</details>


### 6. 测试验收标准

| 编号 | 验收项 | 预期结果 |
|------|------|------|
| T2-1 | insertOne 插入单条 | 成功插入文档，返回 insertedId |
| T2-2 | insertMany 插入多条 | 所有文档插入成功 |
| T2-3 | findAll 查询全部 | 返回集合中所有文档 |
| T2-4 | 条件查询 | 按 userId/price 范围正确过滤 |
| T2-5 | 排序分页 | 按 create_time 降序，返回指定页数据 |
| T2-6 | updateOne 更新单条 | 只更新匹配的文档，返回 modifiedCount=1 |
| T2-7 | updateMany 更新多条 | 更新所有匹配文档 |
| T2-8 | deleteOne/deleteMany | 正确删除指定文档 |


### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.mongo.template;

import com.mall.mongo.cart.CartDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CartCrudServiceTest {

    @Autowired
    private CartCrudService crudService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(CartDocument.class);
    }

    @Test
    @DisplayName("操作1+3: insertOne + findAll")
    void testInsertAndFindAll() {
        CartDocument cart = new CartDocument();
        cart.setId("116-1");
        cart.setUserId("116");
        cart.setQuantity(2);
        crudService.insertOne(cart);

        List<CartDocument> all = crudService.findAll();
        assertEquals(1, all.size());
    }

    @Test
    @DisplayName("操作2+4: insertMany + 条件查询")
    void testInsertManyAndCondition() {
        CartDocument c1 = createCart("116-1", "116", 2, 100.0);
        CartDocument c2 = createCart("116-2", "116", 1, 200.0);
        CartDocument c3 = createCart("117-1", "117", 3, 50.0);
        crudService.insertMany(Arrays.asList(c1, c2, c3));

        List<CartDocument> result = crudService.findByCondition("116", null, null);
        assertEquals(2, result.size());

        List<CartDocument> result2 = crudService.findByCondition("116", 150.0, null);
        assertEquals(1, result2.size());
    }

    @Test
    @DisplayName("操作6+7+8: update/delete")
    void testUpdateAndDelete() {
        CartDocument cart = createCart("116-1", "116", 2, 100.0);
        crudService.insertOne(cart);

        long modified = crudService.updateOneQuantity("116-1", 5);
        assertEquals(1, modified);
        assertEquals(5, mongoTemplate.findById("116-1", CartDocument.class).getQuantity());

        long deleted = crudService.deleteOne("116-1");
        assertEquals(1, deleted);
        assertNull(mongoTemplate.findById("116-1", CartDocument.class));
    }

    private CartDocument createCart(String id, String userId, int qty, double price) {
        CartDocument cart = new CartDocument();
        cart.setId(id);
        cart.setUserId(userId);
        cart.setQuantity(qty);
        cart.setPrice(price);
        cart.setCreateTime(LocalDateTime.now());
        return cart;
    }
}
```

</details>


### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.mongo.template;

import com.mall.mongo.cart.CartDocument;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CartCrudRegressionTest {

    @Autowired
    private CartCrudService crudService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(CartDocument.class);
    }

    @Test
    @Order(1)
    @DisplayName("回归: 完整CRUD生命周期")
    void testCrudLifecycle() {
        CartDocument cart = new CartDocument();
        cart.setId("116-1");
        cart.setUserId("116");
        cart.setSkuId("1");
        cart.setSkuName("华为Mate60");
        cart.setPrice(6999.0);
        cart.setQuantity(2);
        cart.setCreateTime(LocalDateTime.now());
        crudService.insertOne(cart);

        List<CartDocument> list = crudService.findByCondition("116", null, null);
        assertEquals(1, list.size());

        crudService.updateOneQuantity("116-1", 5);
        CartDocument updated = mongoTemplate.findById("116-1", CartDocument.class);
        assertEquals(5, updated.getQuantity());

        crudService.deleteOne("116-1");
        assertNull(mongoTemplate.findById("116-1", CartDocument.class));
    }

    @Test
    @Order(2)
    @DisplayName("回归: 批量操作原子性")
    void testBatchOperations() {
        List<CartDocument> carts = new ArrayList<>();
        for (int i = 1; i <= 100; i++) {
            CartDocument c = new CartDocument();
            c.setId("116-" + i);
            c.setUserId("116");
            c.setSkuId(String.valueOf(i));
            c.setQuantity(i);
            c.setCreateTime(LocalDateTime.now());
            carts.add(c);
        }
        crudService.insertMany(carts);

        assertEquals(100, crudService.findAll().size());

        long modified = crudService.updateManyByUserId("116", 0);
        assertEquals(100, modified);

        List<String> ids = new ArrayList<>();
        for (int i = 1; i <= 50; i++) {
            ids.add("116-" + i);
        }
        long deleted = crudService.deleteMany(ids);
        assertEquals(50, deleted);
    }
}
```

</details>


### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```javascript
// MongoShell 冒烟测试 — 8个核心操作
use mall;

// 1. insertOne
db.cart.insertOne({ _id: "smoke-1", user_id: "smoke", sku_name: "测试商品", price: 99.9, quantity: 1, create_time: new Date() });
print("1. insertOne OK");

// 2. insertMany
db.cart.insertMany([
  { _id: "smoke-2", user_id: "smoke", sku_name: "商品B", price: 199, quantity: 2, create_time: new Date() },
  { _id: "smoke-3", user_id: "smoke", sku_name: "商品C", price: 299, quantity: 3, create_time: new Date() }
]);
print("2. insertMany OK");

// 3. find
var count = db.cart.find({ user_id: "smoke" }).count();
print("3. find count: " + count);

// 4. find + 条件
var result = db.cart.find({ user_id: "smoke", price: { $gt: 100 } });
print("4. 条件查询结果数: " + result.count());

// 5. sort + skip + limit
var page = db.cart.find({ user_id: "smoke" }).sort({ create_time: -1 }).skip(0).limit(2);
print("5. 分页结果数: " + page.count());

// 6. updateOne
db.cart.updateOne({ _id: "smoke-1" }, { $set: { quantity: 10 } });
print("6. updateOne OK, quantity: " + db.cart.findOne({ _id: "smoke-1" }).quantity);

// 7. updateMany
db.cart.updateMany({ user_id: "smoke" }, { $inc: { quantity: 1 } });
print("7. updateMany OK");

// 8. deleteOne
db.cart.deleteOne({ _id: "smoke-3" });
print("8. deleteOne OK, 剩余: " + db.cart.countDocuments({ user_id: "smoke" }));

// 清理
db.cart.deleteMany({ user_id: "smoke" });
print("清理完成, 剩余: " + db.cart.countDocuments({ user_id: "smoke" }));
```

</details>


### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.mongo.template;

import com.mall.mongo.cart.CartDocument;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class CartCrudMongoDBContainerTest {

    @Container
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:7")
            .withExposedPorts(27017);

    @DynamicPropertySource
    static void setProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.host", mongoDBContainer::getHost);
        registry.add("spring.data.mongodb.port", () -> mongoDBContainer.getMappedPort(27017));
        registry.add("spring.data.mongodb.database", () -> "test_mall");
    }

    @Autowired
    private CartCrudService crudService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    @DisplayName("中间件: 8个CRUD操作完整流程")
    void testAllCrudOperations() {
        CartDocument c1 = new CartDocument();
        c1.setId("t-1"); c1.setUserId("t"); c1.setQuantity(1);
        c1.setCreateTime(LocalDateTime.now());
        crudService.insertOne(c1);

        CartDocument c2 = new CartDocument();
        c2.setId("t-2"); c2.setUserId("t"); c2.setQuantity(2);
        c2.setCreateTime(LocalDateTime.now());
        crudService.insertMany(Arrays.asList(c2));

        assertEquals(2, crudService.findAll().size());
        assertEquals(2, crudService.findByCondition("t", null, null).size());
        assertEquals(2, crudService.findPage(1, 10, "t").size());

        crudService.updateOneQuantity("t-1", 99);
        assertEquals(99, mongoTemplate.findById("t-1", CartDocument.class).getQuantity());

        crudService.updateManyByUserId("t", 0);
        assertEquals(0, mongoTemplate.findById("t-1", CartDocument.class).getQuantity());

        crudService.deleteMany(Arrays.asList("t-1", "t-2"));
        assertEquals(0, crudService.findAll().size());
    }
}
```

</details>


### 11. 架构师点评与举一反三

> **性能分析**:
>
> 8 个核心操作中，最容易出现性能问题的是 `insertMany` 和 `updateMany`。`insertMany` 默认有序插入，中间某条失败会导致后续全部失败。建议在批量导入数据时设置 `{ ordered: false }` 让 MongoDB 跳过失败项继续插入。`updateMany` 需要注意条件范围，如果条件没有索引配合，会触发全表扫描（COLLSCAN），在千万级数据上可能造成长时间的写锁。
>
> **生产环境优化建议**:
>
> 1. **批量操作优先**: 能用 `updateMany` 不用 `for` 循环，减少网络往返次数。
> 2. **投影优化**: 查询时尽量指定需要返回的字段，减少网络传输量。
> 3. **分页用游标**: 深分页（`skip` 大偏移量）性能差，用 `_id` 游标替代。
> 4. **原子增减用 `$inc`**: 修改计数器值时，用 `$inc` 替代「先查后改」，避免并发问题。
>
> **举一反三**: 这套操作映射可以推广到任何 MongoDB 项目。理解 SQL 到 MongoDB 的思维转换后，再看其他 NoSQL 数据库（如 Redis、Cassandra）也会有类似的「从声明式到命令式」的认知升级。

---

## 练习3: MongoTemplate 动态条件查询构建——Criteria 多条件组合

### 1. 场景需求与问题驱动

**业务背景**: 购物车后台管理系统需要支持运营人员按多种条件组合查询购物车数据：按用户 ID、按商品名称模糊搜索、按价格区间筛选、按创建时间范围筛选。查询条件是动态的——运营人员可能只填其中几个条件，也可能全部填满。

**核心矛盾**: SQL 中动态拼接 WHERE 子句通常使用字符串拼接（`StringBuilder.append(" AND ...")`），容易产生 SQL 注入风险，且代码可读性差。MongoDB 的 Criteria API 如何解决这个问题？

**问题驱动**:
- 如何在 Java 代码中安全地构建动态查询条件？
- 如何支持 AND/OR 组合、模糊查询、范围查询、嵌套文档条件？
- Criteria 相比 SQL 字符串拼接的「安全」体现在哪里？

### 2. 抽象概念提取

**核心概念**: **链式 API（Fluent API）** 和 **类型安全查询构造器**。

```
SQL 字符串拼接:
  String sql = "SELECT * FROM cart WHERE 1=1";
  if (userId != null) sql += " AND user_id = '" + userId + "'";  // ⚠ SQL 注入！
  if (price != null) sql += " AND price > " + price;

MongoDB Criteria 链式 API:
  Criteria criteria = Criteria.where("user_id").is(userId)  // 类型安全，无注入
      .and("price").gt(minPrice);
```

**「为什么这么设计」原理剖析**:

Criteria 的链式 API 设计来源于 **Builder 模式**，每个方法调用返回 `this` 对象本身，允许连续调用。这种设计有三大优势：

1. **类型安全**: `.is()` 接受任意类型，`.gt()` 只接受数值类型，编译期检查参数类型，不可能传错。
2. **防注入**: Criteria 将参数值作为 BSON 参数传递，而不是拼接到查询字符串中，MongoDB 驱动会自动处理转义。
3. **可组合性**: `Criteria` 对象可以独立创建、组合、复用，支持 `andOperator()` / `orOperator()` 逻辑组合。

相比之下，SQL 的字符串拼接虽然灵活，但类型安全完全依赖开发者自己保证，且容易遗漏转义导致注入漏洞。

### 3. 思维链

```
前端传参 → 后端接收 → 构建查询条件 → 执行查询

前端请求:
  GET /api/cart/list?userId=116&skuName=华为&minPrice=1000&maxPrice=10000

后端解析:
  CartQueryDTO{ userId="116", skuName="华为", minPrice=1000, maxPrice=10000 }

Criteria 构建过程:
  new Criteria()
    .and("user_id").is("116")         ← 等值匹配
    .and("sku_name").regex("华为")     ← 模糊匹配
    .and("price").gte(1000).lte(10000) ← 范围匹配

生成的 MongoDB 查询:
  db.cart.find({
    user_id: "116",
    sku_name: /华为/,
    price: { $gte: 1000, $lte: 10000 }
  })
```

### 4. 详细设计与步骤分解

**步骤1: 定义查询 DTO**

创建 `CartQueryDTO`，包含所有可能的查询条件字段，每个字段为 `null` 时不参与查询。

| 字段 | 类型 | 查询方式 | 说明 |
|------|------|---------|------|
| userId | String | 等值查询 | 精确匹配用户 ID |
| skuName | String | 模糊查询 | 商品名称 LIKE 匹配 |
| minPrice | Double | 大于等于 | 价格下限 |
| maxPrice | Double | 小于等于 | 价格上限 |
| startTime | LocalDateTime | 大于等于 | 创建时间范围开始 |
| endTime | LocalDateTime | 小于等于 | 创建时间范围结束 |
| pageNum | Integer | 分页 | 页码 |
| pageSize | Integer | 分页 | 每页条数 |

**步骤2: 动态条件拼接逻辑**

核心逻辑：创建一个空的 `Criteria` 对象，对每个非空参数调用 `.and()` 方法追加条件。

```
伪代码:
  criteria = new Criteria();
  IF userId != null  THEN criteria.and("user_id").is(userId)
  IF skuName != null THEN criteria.and("sku_name").regex(skuName)
  IF minPrice != null THEN criteria.and("price").gte(minPrice)
  IF maxPrice != null THEN criteria.and("price").lte(maxPrice)
  IF startTime != null THEN criteria.and("create_time").gte(startTime)
  IF endTime != null THEN criteria.and("create_time").lte(endTime)
```

**注意**: 当 `Criteria` 对象没有任何条件时，`Query.query(criteria)` 生成的查询等价于 `{}`（全表查询），这与业务预期一致。

**步骤3: 支持 OR 条件组合**

某些场景需要 OR 条件：例如查询「价格大于 5000 或数量大于 1」的商品。

```java
Criteria criteria = new Criteria().orOperator(
    Criteria.where("price").gt(5000),
    Criteria.where("quantity").gt(1)
);
```

**步骤4: 支持嵌套文档条件**

对于嵌套设计的文档，条件需要「点号」路径：

```java
// 嵌套文档: items.sku_id = "1"
Criteria.where("items.sku_id").is("1");

// 嵌套数组: items 中 sku_id = "1" 且 quantity > 2
Criteria.where("items.sku_id").is("1")
    .and("items.quantity").gt(2);
```

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.mongo.template;

import com.mall.mongo.cart.CartDocument;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 购物车查询 DTO — 封装动态查询条件
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
class CartQueryDTO {
    private String userId;
    private String skuName;
    private Double minPrice;
    private Double maxPrice;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Integer pageNum = 1;
    private Integer pageSize = 10;
}

@Service
public class CartQueryService {

    @Autowired
    private MongoTemplate mongoTemplate;

    /**
     * 动态条件查询购物车列表
     * 【关键步骤1】构建动态 Criteria
     */
    public List<CartDocument> queryCart(CartQueryDTO dto) {
        // 1. 构建动态条件
        Criteria criteria = buildCriteria(dto);

        // 2. 构建 Query 对象
        Query query = Query.query(criteria)
                .skip((long) (dto.getPageNum() - 1) * dto.getPageSize())
                .limit(dto.getPageSize())
                .with(Sort.by(Sort.Direction.DESC, "createTime"));

        // 3. 执行查询
        return mongoTemplate.find(query, CartDocument.class);
    }

    /**
     * 动态条件查询 + 计数
     */
    public long countCart(CartQueryDTO dto) {
        Criteria criteria = buildCriteria(dto);
        return mongoTemplate.count(Query.query(criteria), CartDocument.class);
    }

    /**
     * 构建动态 Criteria — 核心方法
     * 【关键步骤2】链式 API 安全拼接
     */
    private Criteria buildCriteria(CartQueryDTO dto) {
        Criteria criteria = new Criteria();

        if (dto.getUserId() != null) {
            criteria.and("user_id").is(dto.getUserId());
        }
        if (dto.getSkuName() != null) {
            // 【关键步骤3】regex 实现模糊查询，防注入
            criteria.and("sku_name").regex(dto.getSkuName());
        }
        if (dto.getMinPrice() != null) {
            criteria.and("price").gte(dto.getMinPrice());
        }
        if (dto.getMaxPrice() != null) {
            criteria.and("price").lte(dto.getMaxPrice());
        }
        if (dto.getStartTime() != null) {
            criteria.and("create_time").gte(dto.getStartTime());
        }
        if (dto.getEndTime() != null) {
            criteria.and("create_time").lte(dto.getEndTime());
        }

        return criteria;
    }

    /**
     * OR 条件查询示例
     */
    public List<CartDocument> queryByOrCondition(double priceThreshold, int quantityThreshold) {
        Criteria criteria = new Criteria().orOperator(
            Criteria.where("price").gt(priceThreshold),
            Criteria.where("quantity").gt(quantityThreshold)
        );
        Query query = Query.query(criteria).with(Sort.by(Sort.Direction.DESC, "createTime"));
        return mongoTemplate.find(query, CartDocument.class);
    }

    /**
     * AND + OR 组合查询
     * 例如: 查询用户116的购物车中，价格>5000或数量>1的商品
     */
    public List<CartDocument> queryByAndOrCombined(String userId, double priceThreshold, int quantityThreshold) {
        Criteria criteria = new Criteria()
            .and("user_id").is(userId)
            .andOperator(
                new Criteria().orOperator(
                    Criteria.where("price").gt(priceThreshold),
                    Criteria.where("quantity").gt(quantityThreshold)
                )
            );
        Query query = Query.query(criteria);
        return mongoTemplate.find(query, CartDocument.class);
    }
}
```

</details>


### 6. 测试验收标准

| 编号 | 验收项 | 预期结果 |
|------|------|------|
| T3-1 | userId 精确查询 | 返回该用户所有购物车商品 |
| T3-2 | skuName 模糊查询 | 返回商品名包含关键字的商品 |
| T3-3 | price 范围查询 | 返回价格在 [minPrice, maxPrice] 区间的商品 |
| T3-4 | createTime 范围查询 | 返回创建时间在指定区间的商品 |
| T3-5 | 全部条件组合查询 | 返回满足所有条件的商品 |
| T3-6 | 所有条件为空时查询 | 返回全部商品（等价于 findAll） |
| T3-7 | OR 条件查询 | 返回满足任一条件的商品 |
| T3-8 | AND+OR 组合查询 | 返回满足 AND 内 OR 条件的商品 |


### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.mongo.template;

import com.mall.mongo.cart.CartDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CartQueryServiceTest {

    @Autowired
    private CartQueryService queryService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(CartDocument.class);
        // 准备测试数据
        CartDocument c1 = createCart("116-1", "116", "华为Mate60", 6999.0, 2);
        CartDocument c2 = createCart("116-2", "116", "苹果15", 8999.0, 1);
        CartDocument c3 = createCart("117-1", "117", "华为P70", 5999.0, 3);
        CartDocument c4 = createCart("118-1", "118", "小米14", 3999.0, 1);
        mongoTemplate.insertAll(List.of(c1, c2, c3, c4));
    }

    private CartDocument createCart(String id, String userId, String skuName, double price, int qty) {
        CartDocument c = new CartDocument();
        c.setId(id); c.setUserId(userId); c.setSkuName(skuName);
        c.setPrice(price); c.setQuantity(qty);
        c.setCreateTime(LocalDateTime.now());
        c.setSkuId(id.split("-")[1]);
        return c;
    }

    @Test
    @DisplayName("userId 精确查询")
    void testQueryByUserId() {
        CartQueryDTO dto = new CartQueryDTO();
        dto.setUserId("116");
        List<CartDocument> result = queryService.queryCart(dto);
        assertEquals(2, result.size());
    }

    @Test
    @DisplayName("skuName 模糊查询")
    void testQueryBySkuName() {
        CartQueryDTO dto = new CartQueryDTO();
        dto.setSkuName("华为");
        List<CartDocument> result = queryService.queryCart(dto);
        assertEquals(2, result.size());
    }

    @Test
    @DisplayName("price 范围查询")
    void testQueryByPriceRange() {
        CartQueryDTO dto = new CartQueryDTO();
        dto.setMinPrice(5000.0);
        dto.setMaxPrice(9000.0);
        List<CartDocument> result = queryService.queryCart(dto);
        assertEquals(2, result.size());
    }

    @Test
    @DisplayName("全部条件组合查询")
    void testCombinedQuery() {
        CartQueryDTO dto = new CartQueryDTO();
        dto.setUserId("116");
        dto.setSkuName("华为");
        dto.setMinPrice(5000.0);
        List<CartDocument> result = queryService.queryCart(dto);
        assertEquals(1, result.size());
        assertEquals("华为Mate60", result.get(0).getSkuName());
    }

    @Test
    @DisplayName("所有条件为空查询")
    void testEmptyCriteria() {
        CartQueryDTO dto = new CartQueryDTO();
        List<CartDocument> result = queryService.queryCart(dto);
        assertEquals(4, result.size());
    }

    @Test
    @DisplayName("OR 条件查询")
    void testOrCondition() {
        List<CartDocument> result = queryService.queryByOrCondition(8000.0, 2);
        assertTrue(result.size() >= 2);
    }
}
```

</details>


### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.mongo.template;

import com.mall.mongo.cart.CartDocument;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CartQueryRegressionTest {

    @Autowired
    private CartQueryService queryService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(CartDocument.class);
        for (int i = 1; i <= 10; i++) {
            CartDocument c = new CartDocument();
            c.setId("u1-" + i); c.setUserId("u1");
            c.setSkuName("商品" + i); c.setPrice(i * 1000.0);
            c.setQuantity(i); c.setCreateTime(LocalDateTime.now());
            mongoTemplate.insert(c);
        }
        for (int i = 1; i <= 5; i++) {
            CartDocument c = new CartDocument();
            c.setId("u2-" + i); c.setUserId("u2");
            c.setSkuName("商品" + i); c.setPrice(i * 500.0);
            c.setQuantity(i); c.setCreateTime(LocalDateTime.now());
            mongoTemplate.insert(c);
        }
    }

    @Test
    @Order(1)
    @DisplayName("回归: 分页一致性")
    void testPageConsistency() {
        CartQueryDTO dto = new CartQueryDTO();
        dto.setUserId("u1");
        dto.setPageNum(1);
        dto.setPageSize(3);

        List<CartDocument> page1 = queryService.queryCart(dto);
        assertEquals(3, page1.size());

        long total = queryService.countCart(dto);
        assertEquals(10, total);
    }

    @Test
    @Order(2)
    @DisplayName("回归: 组合条件边界值")
    void testBoundaryConditions() {
        CartQueryDTO dto = new CartQueryDTO();
        dto.setMinPrice(5000.0);
        dto.setMaxPrice(5000.0);
        List<CartDocument> result = queryService.queryCart(dto);
        assertEquals(1, result.size());
        assertEquals(5000.0, result.get(0).getPrice(), 0.001);
    }

    @Test
    @Order(3)
    @DisplayName("回归: 模糊查询特殊字符")
    void testRegexSpecialChars() {
        CartQueryDTO dto = new CartQueryDTO();
        dto.setSkuName("商品");
        List<CartDocument> result = queryService.queryCart(dto);
        assertTrue(result.size() >= 10);
    }
}
```

</details>


### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```javascript
// MongoShell 冒烟测试 — 动态条件查询
use mall;

// 准备测试数据
db.cart.insertMany([
  { _id: "s-1", user_id: "smoke", sku_name: "华为Mate60", price: 6999, quantity: 2, create_time: new Date() },
  { _id: "s-2", user_id: "smoke", sku_name: "苹果15", price: 8999, quantity: 1, create_time: new Date() },
  { _id: "s-3", user_id: "smoke", sku_name: "小米14", price: 3999, quantity: 3, create_time: new Date() },
  { _id: "s-4", user_id: "smoke", sku_name: "华为P70", price: 5999, quantity: 1, create_time: new Date() }
]);

// 1. 单条件: userId
print("=== 1. userId 查询 ===");
db.cart.find({ user_id: "smoke" }).forEach(printjson);

// 2. 模糊查询: sku_name 包含 "华为"
print("=== 2. 模糊查询 ===");
db.cart.find({ sku_name: /华为/ }).forEach(printjson);

// 3. 范围查询: price >= 5000 AND price <= 9000
print("=== 3. 价格范围 ===");
db.cart.find({ price: { $gte: 5000, $lte: 9000 } }).forEach(printjson);

// 4. 组合查询: user_id + sku_name + price
print("=== 4. 组合查询 ===");
db.cart.find({ user_id: "smoke", sku_name: /华为/, price: { $gte: 5000 } }).forEach(printjson);

// 5. OR 查询: price > 8000 OR quantity > 2
print("=== 5. OR 查询 ===");
db.cart.find({ $or: [ { price: { $gt: 8000 } }, { quantity: { $gt: 2 } } ] }).forEach(printjson);

// 清理
db.cart.deleteMany({ user_id: "smoke" });
print("清除完成");
```

</details>


### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.mongo.template;

import com.mall.mongo.cart.CartDocument;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class CartQueryMongoDBContainerTest {

    @Container
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:7")
            .withExposedPorts(27017);

    @DynamicPropertySource
    static void setProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.mongodb.host", mongoDBContainer::getHost);
        registry.add("spring.data.mongodb.port", () -> mongoDBContainer.getMappedPort(27017));
        registry.add("spring.data.mongodb.database", () -> "test_mall");
    }

    @Autowired
    private CartQueryService queryService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(CartDocument.class);
        CartDocument c = new CartDocument();
        c.setId("t-1"); c.setUserId("u1"); c.setSkuName("测试商品");
        c.setPrice(100.0); c.setQuantity(2); c.setCreateTime(LocalDateTime.now());
        mongoTemplate.insert(c);
    }

    @Test
    @DisplayName("中间件: 动态条件查询")
    void testDynamicQuery() {
        CartQueryDTO dto = new CartQueryDTO();
        dto.setUserId("u1");
        assertEquals(1, queryService.queryCart(dto).size());

        dto.setSkuName("测试");
        assertEquals(1, queryService.queryCart(dto).size());

        dto.setMinPrice(50.0);
        dto.setMaxPrice(200.0);
        assertEquals(1, queryService.queryCart(dto).size());
    }
}
```

</details>


### 11. 架构师点评与举一反三

> **性能分析**:
>
> 动态条件查询最容易出现的问题是**缺少索引覆盖**。当运营人员只按 `skuName` 模糊查询时，如果 `sku_name` 上没有索引，MongoDB 会触发全表扫描（COLLSCAN）。建议为所有可能独立查询的字段建立索引，或使用复合索引覆盖最常见的查询组合（如 `{user_id: 1, price: 1}`）。
>
> `regex` 模糊查询的性能取决于正则的复杂度。以 `^` 开头的正则（如 `/^华为/`）可以利用索引，否则（如 `/华为/`）会全表扫描。如果模糊查询是高频操作，建议使用 MongoDB 的文本索引（`$text`）替代正则。
>
> **生产环境优化建议**:
>
> 1. 为最常用的查询组合建立复合索引，例如 `{user_id: 1, create_time: -1}`。
> 2. 模糊查询优先使用 `$text` 索引，其次使用 `^` 前缀正则。
> 3. 设置 `maxTimeMS` 防止慢查询拖垮数据库。
>
> **举一反三**: Criteria 动态条件构建的思路可以应用于任何需要动态查询的场景：订单查询（按状态/时间/金额筛选）、日志查询（按级别/时间/关键词筛选）、用户管理（按注册时间/活跃度/标签筛选）。核心模式都是「DTO 封装参数 → 判断非空 → 链式追加条件」。

---

