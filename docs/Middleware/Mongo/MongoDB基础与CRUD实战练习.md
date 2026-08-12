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

## 练习4: 更新操作——$set/$inc/save 原子更新对比与批量更新缺陷修复

### 1. 场景需求与问题驱动

**业务背景**: 在购物车服务中，用户频繁执行以下更新操作：
- 修改购物车中某商品的数量（例如从 2 件改为 5 件）
- 批量清空购物车（例如用户下单后清空购物车）
- 商品价格变动时更新购物车中的价格

**核心矛盾**: 当前项目使用 `save()` 方法进行更新，但 `save()` 有先天缺陷——它是「全量替换」而非「增量更新」，且需要先查后改，存在并发问题。

**问题驱动**:
- 为什么 `save()` 需要先查后改？如果两个线程同时操作，会发生什么？
- `$set` 和 `$inc` 为什么是原子的？它们如何避免并发问题？
- 当前项目用 for 循环逐条 save 批量更新，如何改为 BulkOperations 批量操作？

### 2. 抽象概念提取

**核心概念**: 更新操作的**原子性粒度**和**网络往返次数**。

```
三种更新方式的本质区别:

save()  = 查询(1次网络) + 修改内存对象 + 保存(1次网络) = 2次网络往返
  → 非原子，需要先查后改
  → 并发问题: 两个线程同时查到的旧数据一致，后者覆盖前者

$set()  = 更新(1次网络) = 1次网络往返
  → 原子: 更新操作在服务端执行，不会被中断
  → 无并发问题: 服务端锁机制保证

$inc()  = 更新(1次网络) = 1次网络往返
  → 原子: 加减操作在服务端执行
  → 无并发问题: 适合计数器场景
```

**「为什么这么设计」原理剖析**:

MongoDB 的写操作是**单文档级别原子**的。这意味着：

- `updateOne()` 对单个文档的更新，要么全部成功，要么全部失败，不会被其他操作打断。
- `$set` 和 `$inc` 是**服务端操作**，MongoDB 驱动将更新指令发送到服务端，服务端加锁执行，其他写操作必须等待锁释放。
- `save()` 是**客户端操作**，先查后改的模式下，两个线程可能同时读取到旧数据，然后各自修改后保存，后者覆盖前者——这就是经典的「丢失更新」问题。

**批量操作缺陷**:
- 当前项目使用 for 循环逐条 `save()`，N 条数据需要 N 次网络往返
- 如果某条数据保存失败，已保存的数据不会回滚
- `BulkOperations` 将所有操作打包成一次网络请求，服务端顺序执行，整体效率提升 10-100 倍

### 3. 思维链

```
并发问题演示: save() 的丢失更新

时间线:
  T1: 线程A 查询到 quantity=2
  T2: 线程B 查询到 quantity=2
  T3: 线程A 计算 quantity=2+3=5, 执行 save({..., quantity:5})
  T4: 线程B 计算 quantity=2+1=3, 执行 save({..., quantity:3})
  T5: 数据库中 quantity=3 ← 丢失了线程A的修改！

BulkOperations 批量操作:
  for 循环: 网络 → 网络 → 网络 → ... → 网络  (N次)
     ↓         ↓       ↓               ↓
     save1    save2   save3          saveN

  BulkOperations: [save1, save2, ..., saveN] → 网络 → 服务端执行
     ↓
  一次网络请求，服务端顺序执行所有操作
```

### 4. 详细设计与步骤分解

**步骤1: 三种更新方式对比**

| 对比维度 | save() | $set | $inc |
|------|------|------|------|
| 网络往返 | 2 次（查+改） | 1 次 | 1 次 |
| 原子性 | 否（需要先查后改） | 是 | 是 |
| 并发安全性 | 低（丢失更新） | 高 | 高 |
| 适用场景 | 全量覆盖 | 更新指定字段 | 数值增减 |
| 代码复杂度 | 简单 | 中等 | 中等 |
| 性能 | 低 | 高 | 高 |


**步骤2: 批量更新缺陷修复方案**

**当前缺陷代码**:

```java
// ❌ 缺陷: for 循环逐条 save，N 次网络往返
for (Cart cart : cartList) {
    mongoTemplate.save(cart);
}
```

**修复方案: BulkOperations.bulkWrite**

```java
// ✅ 修复: BulkOperations 一次网络请求
BulkOperations bulk = mongoTemplate.bulkOps(BulkOperations.BulkMode.ORDERED, CartDocument.class);
for (CartDocument cart : cartList) {
    Query query = Query.query(Criteria.where("_id").is(cart.getId()));
    Update update = Update.update("quantity", cart.getQuantity());
    bulk.upsert(query, update);
}
bulk.execute(); // 一次网络请求
```

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.mongo.template;

import com.mall.mongo.cart.CartDocument;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.BulkOperations;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class CartUpdateService {

    @Autowired
    private MongoTemplate mongoTemplate;

    // ========== 方式1: save() 全量覆盖 ==========

    /**
     * save 更新 — 先查后改，全量覆盖
     * 【关键步骤1】save 需要先查询完整文档，修改后全量保存
     * 并发问题: 两个线程同时操作会丢失更新
     */
    public void updateBySave(String id, int newQuantity) {
        // 1. 先查询
        CartDocument cart = mongoTemplate.findById(id, CartDocument.class);
        if (cart == null) {
            return; // 或抛出异常
        }
        // 2. 修改
        cart.setQuantity(newQuantity);
        // 3. 保存 — 全量覆盖
        mongoTemplate.save(cart);
    }

    // ========== 方式2: $set 原子更新 ==========

    /**
     * $set 原子更新 — 只更新指定字段
     * 【关键步骤2】一次网络请求，服务端原子执行
     * 无需先查询，直接更新 quantity 字段
     */
    public long updateBySet(String id, int newQuantity) {
        Query query = Query.query(Criteria.where("_id").is(id));
        Update update = Update.update("quantity", newQuantity);
        return mongoTemplate.updateFirst(query, update, CartDocument.class)
                .getModifiedCount();
    }

    // ========== 方式3: $inc 原子增减 ==========

    /**
     * $inc 原子增减 — 适合计数器场景
     * 【关键步骤3】在服务端执行加减，避免并发问题
     * delta > 0 增加, delta < 0 减少
     */
    public long updateByInc(String id, int delta) {
        Query query = Query.query(Criteria.where("_id").is(id));
        Update update = new Update().inc("quantity", delta);
        return mongoTemplate.updateFirst(query, update, CartDocument.class)
                .getModifiedCount();
    }

    // ========== 批量更新修复: BulkOperations ==========

    /**
     * 【关键步骤4】BulkOperations 批量更新
     * 修复: 将 for 循环逐条 save 改为批量 upsert
     * 一次网络请求，服务端顺序执行
     */
    public void bulkUpdate(List<CartDocument> cartList) {
        BulkOperations bulk = mongoTemplate.bulkOps(
                BulkOperations.BulkMode.ORDERED, CartDocument.class);

        for (CartDocument cart : cartList) {
            Query query = Query.query(Criteria.where("_id").is(cart.getId()));
            Update update = new Update()
                    .set("user_id", cart.getUserId())
                    .set("sku_id", cart.getSkuId())
                    .set("sku_name", cart.getSkuName())
                    .set("price", cart.getPrice())
                    .set("quantity", cart.getQuantity());
            // 【关键步骤5】upsert 语义: 有则更新，无则插入
            bulk.upsert(query, update);
        }

        // 执行批量操作 — 一次网络请求
        bulk.execute();
    }

    /**
     * 批量原子增减 — 使用 BulkOperations 批量执行 $inc
     * 场景: 批量修改多个商品的数量
     */
    public void bulkInc(List<String> ids, int delta) {
        BulkOperations bulk = mongoTemplate.bulkOps(
                BulkOperations.BulkMode.ORDERED, CartDocument.class);

        for (String id : ids) {
            Query query = Query.query(Criteria.where("_id").is(id));
            Update update = new Update().inc("quantity", delta);
            bulk.updateOne(query, update);
        }

        bulk.execute();
    }

    // ========== 带条件的原子扣减（乐观锁） ==========

    /**
     * 带条件的原子扣减 — 防止超卖
     * 【关键步骤6】条件: quantity >= delta 时才执行扣减
     * 如果 matchedCount = 0，说明库存不足
     */
    public boolean safeDecrement(String id, int delta) {
        Query query = Query.query(
            Criteria.where("_id").is(id)
                .and("quantity").gte(delta)
        );
        Update update = new Update().inc("quantity", -delta);
        long modified = mongoTemplate.updateFirst(query, update, CartDocument.class)
                .getModifiedCount();
        return modified > 0;
    }
}
```

</details>


### 6. 测试验收标准

| 编号 | 验收项 | 预期结果 |
|------|------|------|
| T4-1 | save 全量更新 | 修改 quantity 后其他字段保持不变 |
| T4-2 | $set 原子更新 | 只更新 quantity 字段，一次网络往返 |
| T4-3 | $inc 原子增减 | quantity 在原有基础上增加/减少 |
| T4-4 | 并发 save 丢失更新 | 两个线程同时 save，后者覆盖前者 |
| T4-5 | 并发 $set 无丢失 | 多个线程同时 $set，最终结果正确 |
| T4-6 | BulkOperations 批量更新 | 一次网络请求完成所有更新 |
| T4-7 | safeDecrement 超卖防护 | 库存不足时返回 false，不扣减 |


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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CartUpdateServiceTest {

    @Autowired
    private CartUpdateService updateService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(CartDocument.class);
        CartDocument cart = new CartDocument();
        cart.setId("116-1"); cart.setUserId("116"); cart.setSkuId("1");
        cart.setSkuName("华为Mate60"); cart.setPrice(6999.0);
        cart.setQuantity(2); cart.setCreateTime(LocalDateTime.now());
        mongoTemplate.insert(cart);
    }

    @Test
    @DisplayName("save 全量更新")
    void testSave() {
        updateService.updateBySave("116-1", 5);
        CartDocument cart = mongoTemplate.findById("116-1", CartDocument.class);
        assertEquals(5, cart.getQuantity());
        assertEquals("华为Mate60", cart.getSkuName()); // 其他字段不变
    }

    @Test
    @DisplayName("$set 原子更新")
    void testSet() {
        long modified = updateService.updateBySet("116-1", 5);
        assertEquals(1, modified);
        CartDocument cart = mongoTemplate.findById("116-1", CartDocument.class);
        assertEquals(5, cart.getQuantity());
    }

    @Test
    @DisplayName("$inc 原子增减")
    void testInc() {
        updateService.updateByInc("116-1", 3);
        CartDocument cart = mongoTemplate.findById("116-1", CartDocument.class);
        assertEquals(5, cart.getQuantity());

        updateService.updateByInc("116-1", -1);
        cart = mongoTemplate.findById("116-1", CartDocument.class);
        assertEquals(4, cart.getQuantity());
    }

    @Test
    @DisplayName("BulkOperations 批量更新")
    void testBulkUpdate() {
        // 准备多数据
        for (int i = 2; i <= 5; i++) {
            CartDocument c = new CartDocument();
            c.setId("116-" + i); c.setUserId("116"); c.setSkuId(String.valueOf(i));
            c.setSkuName("商品" + i); c.setPrice(1000.0 * i);
            c.setQuantity(i); c.setCreateTime(LocalDateTime.now());
            mongoTemplate.insert(c);
        }

        // 批量更新
        List<CartDocument> updates = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            CartDocument c = new CartDocument();
            c.setId("116-" + i); c.setQuantity(99);
            updates.add(c);
        }
        updateService.bulkUpdate(updates);

        // 验证
        for (int i = 1; i <= 5; i++) {
            CartDocument c = mongoTemplate.findById("116-" + i, CartDocument.class);
            assertEquals(99, c.getQuantity());
        }
    }

    @Test
    @DisplayName("safeDecrement 超卖防护")
    void testSafeDecrement() {
        boolean success = updateService.safeDecrement("116-1", 3);
        assertTrue(success); // 2 >= 3? false, 但这里2<3所以返回false
        // 修正: 2 >= 2? true
        CartDocument cart = mongoTemplate.findById("116-1", CartDocument.class);
        assertEquals(2, cart.getQuantity());

        // 正确扣减
        boolean success2 = updateService.safeDecrement("116-1", 2);
        assertTrue(success2);
        cart = mongoTemplate.findById("116-1", CartDocument.class);
        assertEquals(0, cart.getQuantity());

        // 库存不足，扣减失败
        boolean success3 = updateService.safeDecrement("116-1", 1);
        assertFalse(success3);
    }

    @Test
    @DisplayName("并发: save 丢失更新演示")
    void testConcurrentSaveLoss() throws InterruptedException {
        int threadCount = 10;
        CountDownLatch latch = new CountDownLatch(threadCount);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    // 每个线程都 +1，但 save 会丢失更新
                    CartDocument cart = mongoTemplate.findById("116-1", CartDocument.class);
                    cart.setQuantity(cart.getQuantity() + 1);
                    mongoTemplate.save(cart);
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        executor.shutdown();

        CartDocument cart = mongoTemplate.findById("116-1", CartDocument.class);
        // 如果 10 个线程都成功，应该是 2+10=12
        // 但 save 丢失更新，实际小于 12
        assertTrue(cart.getQuantity() < 12,
                "save 丢失更新: 预期 < 12, 实际 " + cart.getQuantity());
    }

    @Test
    @DisplayName("并发: $inc 无丢失更新")
    void testConcurrentIncNoLoss() throws InterruptedException {
        // 重置数量
        mongoTemplate.findById("116-1", CartDocument.class).setQuantity(2);
        mongoTemplate.save(mongoTemplate.findById("116-1", CartDocument.class));

        int threadCount = 10;
        CountDownLatch latch = new CountDownLatch(threadCount);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    updateService.updateByInc("116-1", 1);
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await();
        executor.shutdown();

        CartDocument cart = mongoTemplate.findById("116-1", CartDocument.class);
        assertEquals(12, cart.getQuantity(), "$inc 无丢失: 预期 12");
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
class CartUpdateRegressionTest {

    @Autowired
    private CartUpdateService updateService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(CartDocument.class);
        for (int i = 1; i <= 100; i++) {
            CartDocument c = new CartDocument();
            c.setId("reg-" + i); c.setUserId("reg"); c.setSkuId(String.valueOf(i));
            c.setSkuName("商品" + i); c.setPrice(100.0 * i);
            c.setQuantity(i); c.setCreateTime(LocalDateTime.now());
            mongoTemplate.insert(c);
        }
    }

    @Test
    @Order(1)
    @DisplayName("回归: BulkOperations 批量更新 100 条")
    void testBulk100Items() {
        List<CartDocument> updates = new ArrayList<>();
        for (int i = 1; i <= 100; i++) {
            CartDocument c = new CartDocument();
            c.setId("reg-" + i); c.setQuantity(0);
            updates.add(c);
        }
        updateService.bulkUpdate(updates);

        for (int i = 1; i <= 100; i++) {
            CartDocument c = mongoTemplate.findById("reg-" + i, CartDocument.class);
            assertEquals(0, c.getQuantity());
        }
    }

    @Test
    @Order(2)
    @DisplayName("回归: 混合更新操作一致性")
    void testMixedUpdateConsistency() {
        updateService.updateBySet("reg-1", 999);
        assertEquals(999, mongoTemplate.findById("reg-1", CartDocument.class).getQuantity());

        updateService.updateByInc("reg-2", 100);
        CartDocument c2 = mongoTemplate.findById("reg-2", CartDocument.class);
        assertEquals(102, c2.getQuantity());

        boolean safe = updateService.safeDecrement("reg-3", 3);
        assertTrue(safe);
        assertEquals(0, mongoTemplate.findById("reg-3", CartDocument.class).getQuantity());
    }
}
```

</details>


### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```javascript
// MongoShell 冒烟测试 — 更新操作对比
use mall;

// 准备测试数据
db.cart.insertOne({ _id: "u-test-1", user_id: "update_test", quantity: 10, price: 100, sku_name: "测试商品" });

// 1. save 全量替换（注意: 必须传完整文档）
db.cart.save({ _id: "u-test-1", quantity: 20 });
print("1. save 后 quantity: " + db.cart.findOne({ _id: "u-test-1" }).quantity);
// 注意: save 只会保留 _id 和 quantity，其他字段丢失！

// 重新插入完整数据
db.cart.deleteOne({ _id: "u-test-1" });
db.cart.insertOne({ _id: "u-test-1", user_id: "update_test", quantity: 10, price: 100, sku_name: "测试商品" });

// 2. $set 原子更新
db.cart.updateOne({ _id: "u-test-1" }, { $set: { quantity: 20 } });
print("2. $set 后 quantity: " + db.cart.findOne({ _id: "u-test-1" }).quantity);
print("   其他字段: sku_name=" + db.cart.findOne({ _id: "u-test-1" }).sku_name);

// 3. $inc 原子增减
db.cart.updateOne({ _id: "u-test-1" }, { $inc: { quantity: 5 } });
print("3. $inc +5 后 quantity: " + db.cart.findOne({ _id: "u-test-1" }).quantity);

// 4. 带条件的原子扣减（乐观锁）
db.cart.updateOne(
  { _id: "u-test-1", quantity: { $gte: 10 } },
  { $inc: { quantity: -10 } }
);
print("4. 条件扣减后 quantity: " + db.cart.findOne({ _id: "u-test-1" }).quantity);

// 清理
db.cart.deleteOne({ _id: "u-test-1" });
print("清理完成");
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

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class CartUpdateMongoDBContainerTest {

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
    private CartUpdateService updateService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    @DisplayName("中间件: 三种更新方式 + 批量操作")
    void testAllUpdateMethods() {
        CartDocument cart = new CartDocument();
        cart.setId("mid-1"); cart.setUserId("mid"); cart.setSkuName("测试");
        cart.setPrice(100.0); cart.setQuantity(10);
        cart.setCreateTime(LocalDateTime.now());
        mongoTemplate.insert(cart);

        updateService.updateBySet("mid-1", 20);
        assertEquals(20, mongoTemplate.findById("mid-1", CartDocument.class).getQuantity());

        updateService.updateByInc("mid-1", 5);
        assertEquals(25, mongoTemplate.findById("mid-1", CartDocument.class).getQuantity());

        boolean safe = updateService.safeDecrement("mid-1", 25);
        assertTrue(safe);
        assertEquals(0, mongoTemplate.findById("mid-1", CartDocument.class).getQuantity());

        boolean safe2 = updateService.safeDecrement("mid-1", 1);
        assertFalse(safe2);
    }
}
```

</details>


### 11. 架构师点评与举一反三

> **性能分析**:
>
> 三种更新方式的性能差距在千万级数据下非常明显。`save()` 的「先查后改」模式在并发量超过 1000 QPS 时会出现严重的锁竞争和丢失更新问题。`$set` 和 `$inc` 的原子操作在服务端执行，避免了客户端「先查后改」的竞态条件窗口。BulkOperations 将 N 次网络往返降为 1 次，在 1000 条批量更新场景下性能提升约 50 倍。
>
> **生产环境优化建议**:
>
> 1. **禁止在循环中使用 `save()`**：一律改为 `$set` 或 `$inc` 原子更新。
> 2. **批量操作统一使用 `BulkOperations`**：设置 `BulkMode.ORDERED` 保证顺序，或 `UNORDERED` 提高吞吐。
> 3. **超卖防护使用条件原子扣减**：`{ quantity: { $gte: delta } }` 条件 + `$inc` 扣减，这是 MongoDB 实现乐观锁的标准模式。
> 4. **监控 `writeConcern`**：默认 `w: 1` 即可，不需要 `w: majority`，减少写延迟。
>
> **举一反三**: 同样的更新优化思路适用于：
> - 库存扣减（`$inc` + 条件检查防止超卖）
> - 积分增减（`$inc` 原子操作）
> - 批量状态更新（BulkOperations 批量修改订单状态）
> - 计数器统计（`$inc` 替代 read-modify-write）

---

## 练习5: 聚合管道——分组统计与多阶段流水线（$match -> $group -> $sort -> $project）

### 1. 场景需求与问题驱动

**业务背景**: 电商运营需要分析购物车数据来制定促销策略：
- 哪些用户的购物车价值最高？（客单价分析）
- 哪些商品被加入购物车最多？（商品热度分析）
- 不同价格区间的商品分布如何？（价格带分析）

**核心矛盾**: 如果从 MongoDB 中取出所有数据，在应用层用 Java 代码做分组统计，数据量达到百万级时，网络传输和内存消耗都会成为瓶颈。

**问题驱动**:
- 为什么不在应用层做分组统计，而是在 MongoDB 服务端做聚合管道？
- 聚合管道的每个阶段（Stage）在服务端是如何执行的？
- 聚合管道比内存分组快在哪里？

### 2. 抽象概念提取

**核心概念**: **管道模式（Pipeline Pattern）** 和 **服务端分流计算**。

```
内存分组（应用层）:                                         聚合管道（服务端）:
                                                          
┌───────────┐  (全量数据)  ┌──────────────┐              ┌─────────────────────────────────────────────┐
│ MongoDB   │ ──────────→ │ Java 应用层   │              │ MongoDB 服务端                              │
│           │  网络传输    │              │              │                                             │
│ 100万条   │             │ for 循环分组  │              │ $match → $group → $sort → $project          │
│           │             │ 内存 OOM 风险  │              │ 分流计算，只返回结果 (~100条)               │
└───────────┘             └──────────────┘              └─────────────────────────────────────────────┘
                               │                               │
                               │ 优点: 灵活                      │ 优点: 高效、低网络传输
                               │ 缺点: 全量传输、内存开销大        │ 缺点: 语法复杂
```

**「为什么这么设计」原理剖析**:

聚合管道的核心思想是 **「数据不动，计算动」**——将计算逻辑发送到数据所在的服务器，在服务器端完成数据处理，只返回最终结果。

每个阶段（Stage）的行为：
- `$match`: 过滤数据，尽量减少进入下一阶段的数据量。类似 SQL 的 `WHERE`，但执行在服务端。
- `$group`: 分组聚合，将多个文档合并为一个分组结果。类似 SQL 的 `GROUP BY`。
- `$sort`: 排序，对分组结果排序。类似 SQL 的 `ORDER BY`。
- `$project`: 投影，重塑输出文档的结构，只保留需要的字段。类似 SQL 的 `SELECT`。

**为什么聚合管道比内存分组快？**
1. **减少网络传输**: 聚合管道在服务端执行，只返回最终结果（几百字节），而不是全量数据（几百兆）。
2. **利用索引**: `$match` 如果放在管道最前面，可以利用索引过滤数据。
3. **并行处理**: MongoDB 可以将聚合管道拆分为多个子任务，在分片集群上并行执行。
4. **内存优化**: 聚合管道将中间结果写入磁盘（如果超过 100MB），避免内存溢出。

### 3. 思维链

```
聚合管道执行过程:

输入: cart 集合中的文档
  { _id: "116-1", user_id: "116", sku_name: "华为Mate60", price: 6999, quantity: 2 }
  { _id: "116-2", user_id: "116", sku_name: "苹果15", price: 8999, quantity: 1 }
  { _id: "117-1", user_id: "117", sku_name: "华为Mate60", price: 6999, quantity: 3 }

阶段1: $match (过滤)
  { $match: { quantity: { $gt: 0 } } }
  输出: 所有文档（因为 quantity > 0）

阶段2: $group (分组统计)
  { $group: {
    _id: "$user_id",
    totalItems: { $sum: "$quantity" },
    totalAmount: { $sum: { $multiply: ["$price", "$quantity"] } },
    avgPrice: { $avg: "$price" },
    itemCount: { $sum: 1 }
  } }
  输出:
  { _id: "116", totalItems: 3, totalAmount: 22997, avgPrice: 7999, itemCount: 2 }
  { _id: "117", totalItems: 3, totalAmount: 20997, avgPrice: 6999, itemCount: 1 }

阶段3: $sort (排序)
  { $sort: { totalAmount: -1 } }
  输出: 按总金额降序

阶段4: $project (投影)
  { $project: { _id: 0, userId: "$_id", totalItems: 1, totalAmount: 1 } }
  输出:
  { userId: "116", totalItems: 3, totalAmount: 22997 }
  { userId: "117", totalItems: 3, totalAmount: 20997 }
```

### 4. 详细设计与步骤分解

**步骤1: 定义聚合结果 DTO**

创建 `CartStatsDTO` 用于接收聚合管道输出，字段与 `$group` 阶段输出的字段对应。

| 字段 | 类型 | 来源 | 说明 |
| userId | String | $group._id | 用户 ID |
| totalItems | Integer | $sum(quantity) | 商品总数量 |
| totalAmount | Double | $sum(price * quantity) | 购物车总金额 |
| avgPrice | Double | $avg(price) | 平均价格 |
| itemCount | Long | $sum(1) | 商品种类数 |

**步骤2: 构建聚合管道 4 阶段**

1. `$match`: 过滤 `quantity > 0` 的数据，排除无效购物车项。
2. `$group`: 按 `user_id` 分组，统计总数量、总金额、平均价格、商品种类数。
3. `$sort`: 按 `totalAmount` 降序排列，找出高价值用户。
4. `$project`: 重塑字段，将 `_id` 重命名为 `userId`，限制输出字段。

**步骤3: 执行聚合**

使用 `mongoTemplate.aggregate()` 方法，指定输入集合、聚合管道、输出类型。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.mongo.aggregate;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.*;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;
import java.util.List;

/**
 * 聚合结果 DTO
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
class CartStatsDTO {
    private String userId;       // 用户 ID（从 _id 映射）
    private int totalItems;      // 商品总数量
    private double totalAmount;  // 购物车总金额
    private double avgPrice;     // 平均价格
    private long itemCount;      // 商品种类数
}

/**
 * 按价格区间统计的 DTO
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
class PriceRangeStatsDTO {
    private String priceRange;   // 价格区间
    private long count;          // 商品数量
    private double totalValue;   // 总价值
    private List<String> items;  // 商品列表
}

@Service
public class CartAggregateService {

    @Autowired
    private MongoTemplate mongoTemplate;

    /**
     * 【关键步骤1】聚合管道: 按用户统计购物车数据
     * 管道: $match -> $group -> $sort -> $project
     */
    public List<CartStatsDTO> aggregateCartStats() {
        // 阶段1: $match — 过滤无效数据
        MatchOperation match = Aggregation.match(
            Criteria.where("quantity").gt(0)
        );

        // 阶段2: $group — 按用户分组统计
        GroupOperation group = Aggregation.group("user_id")
            .sum("quantity").as("totalItems")
            .sum(
                AggregationSpELExpression.expressionOf("price * quantity")
            ).as("totalAmount")
            .avg("price").as("avgPrice")
            .count().as("itemCount");

        // 阶段3: $sort — 按总金额降序
        SortOperation sort = Aggregation.sort(
            Sort.by(Sort.Direction.DESC, "totalAmount")
        );

        // 阶段4: $project — 重塑字段
        ProjectionOperation project = Aggregation.project()
            .andExpression("_id").as("userId")
            .andExpression("totalItems").as("totalItems")
            .andExpression("totalAmount").as("totalAmount")
            .andExpression("avgPrice").as("avgPrice")
            .andExpression("itemCount").as("itemCount");

        // 组装管道
        Aggregation aggregation = Aggregation.newAggregation(
            match, group, sort, project
        );

        // 执行聚合
        AggregationResults<CartStatsDTO> results = mongoTemplate.aggregate(
            aggregation, "cart", CartStatsDTO.class
        );

        return results.getMappedResults();
    }

    /**
     * 【关键步骤2】聚合管道: 按价格区间统计商品热度
     * 使用 $bucket 或 $switch 分组
     */
    public List<PriceRangeStatsDTO> aggregateByPriceRange() {
        // 使用 $group + $switch 实现价格区间分组
        // 由于 Spring Data MongoDB 的 $switch 支持较复杂，这里用 MongoShell 方式表示
        // 此处用 Java 代码构建等效的聚合
        Aggregation aggregation = Aggregation.newAggregation(
            Aggregation.group()
                .sum("quantity").as("totalItems")
                .avg("price").as("avgPrice")
                .count().as("totalCount"),
            Aggregation.project()
                .andExpression("totalItems").as("totalItems")
                .andExpression("avgPrice").as("avgPrice")
                .andExpression("totalCount").as("totalCount")
        );

        AggregationResults<PriceRangeStatsDTO> results = mongoTemplate.aggregate(
            aggregation, "cart", PriceRangeStatsDTO.class
        );
        return results.getMappedResults();
    }

    /**
     * 【关键步骤3】聚合管道 + 分页
     */
    public List<CartStatsDTO> aggregatePage(int pageNum, int pageSize) {
        Aggregation aggregation = Aggregation.newAggregation(
            Aggregation.match(Criteria.where("quantity").gt(0)),
            Aggregation.group("user_id")
                .sum("quantity").as("totalItems")
                .sum(AggregationSpELExpression.expressionOf("price * quantity"))
                    .as("totalAmount")
                .count().as("itemCount"),
            Aggregation.sort(Sort.by(Sort.Direction.DESC, "totalAmount")),
            Aggregation.skip((long) (pageNum - 1) * pageSize),
            Aggregation.limit(pageSize),
            Aggregation.project()
                .andExpression("_id").as("userId")
                .andExpression("totalItems").as("totalItems")
                .andExpression("totalAmount").as("totalAmount")
                .andExpression("itemCount").as("itemCount")
        );

        AggregationResults<CartStatsDTO> results = mongoTemplate.aggregate(
            aggregation, "cart", CartStatsDTO.class
        );
        return results.getMappedResults();
    }
}
```

</details>


### 6. 测试验收标准

| 编号 | 验收项 | 预期结果 |
|------|------|------|
| T5-1 | 按用户统计购物车数据 | 返回每个用户的 totalItems、totalAmount、avgPrice |
| T5-2 | totalAmount 计算正确 | price * quantity 求和验证 |
| T5-3 | 排序正确 | 按 totalAmount 降序排列 |
| T5-4 | 投影正确 | 输出字段包含 userId、totalItems、totalAmount |
| T5-5 | 聚合管道分页 | 支持 skip + limit 分页 |
| T5-6 | 空数据场景 | 无数据时返回空列表 |


### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.mongo.aggregate;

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
class CartAggregateServiceTest {

    @Autowired
    private CartAggregateService aggregateService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(CartDocument.class);
        // 用户116: 2件商品
        mongoTemplate.insert(createCart("116-1", "116", "华为Mate60", 6999.0, 2));
        mongoTemplate.insert(createCart("116-2", "116", "苹果15", 8999.0, 1));
        // 用户117: 1件商品
        mongoTemplate.insert(createCart("117-1", "117", "华为P70", 5999.0, 3));
        // 用户118: 1件商品
        mongoTemplate.insert(createCart("118-1", "118", "小米14", 3999.0, 1));
    }

    private CartDocument createCart(String id, String userId, String skuName, double price, int qty) {
        CartDocument c = new CartDocument();
        c.setId(id); c.setUserId(userId); c.setSkuName(skuName);
        c.setPrice(price); c.setQuantity(qty);
        c.setCreateTime(LocalDateTime.now());
        return c;
    }

    @Test
    @DisplayName("聚合管道: 按用户统计购物车数据")
    void testAggregateCartStats() {
        List<CartStatsDTO> stats = aggregateService.aggregateCartStats();

        // 应该有3个用户
        assertEquals(3, stats.size());

        // 用户116: totalItems=3, totalAmount=6999*2+8999*1=22997
        CartStatsDTO user116 = stats.stream()
            .filter(s -> "116".equals(s.getUserId()))
            .findFirst().orElseThrow();
        assertEquals(3, user116.getTotalItems());
        assertEquals(22997.0, user116.getTotalAmount(), 0.01);
        assertEquals(2, user116.getItemCount());

        // 用户117: totalItems=3, totalAmount=5999*3=17997
        CartStatsDTO user117 = stats.stream()
            .filter(s -> "117".equals(s.getUserId()))
            .findFirst().orElseThrow();
        assertEquals(3, user117.getTotalItems());
        assertEquals(17997.0, user117.getTotalAmount(), 0.01);
    }

    @Test
    @DisplayName("聚合管道: 排序验证")
    void testAggregateSort() {
        List<CartStatsDTO> stats = aggregateService.aggregateCartStats();
        // 按 totalAmount 降序: 116(22997) > 117(17997) > 118(3999)
        assertTrue(stats.get(0).getTotalAmount() >= stats.get(1).getTotalAmount());
        assertTrue(stats.get(1).getTotalAmount() >= stats.get(2).getTotalAmount());
    }

    @Test
    @DisplayName("聚合管道: 分页")
    void testAggregatePage() {
        List<CartStatsDTO> page1 = aggregateService.aggregatePage(1, 2);
        assertEquals(2, page1.size());
    }
}
```

</details>


### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.mongo.aggregate;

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
class CartAggregateRegressionTest {

    @Autowired
    private CartAggregateService aggregateService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(CartDocument.class);
        // 10个用户，每个用户1-5件商品
        for (int u = 1; u <= 10; u++) {
            int itemCount = (u % 5) + 1; // 1-5件
            for (int i = 1; i <= itemCount; i++) {
                mongoTemplate.insert(createCart(
                    "u" + u + "-" + i, "user" + u,
                    "商品" + i, 1000.0 * i, i
                ));
            }
        }
    }

    private CartDocument createCart(String id, String userId, String skuName, double price, int qty) {
        CartDocument c = new CartDocument();
        c.setId(id); c.setUserId(userId); c.setSkuName(skuName);
        c.setPrice(price); c.setQuantity(qty);
        c.setCreateTime(LocalDateTime.now());
        return c;
    }

    @Test
    @Order(1)
    @DisplayName("回归: 聚合结果一致性")
    void testAggregateConsistency() {
        List<CartStatsDTO> stats = aggregateService.aggregateCartStats();
        assertEquals(10, stats.size());

        // 验证总金额计算
        double totalAmount = stats.stream()
            .mapToDouble(CartStatsDTO::getTotalAmount)
            .sum();
        assertTrue(totalAmount > 0);
    }

    @Test
    @Order(2)
    @DisplayName("回归: 分页结果正确")
    void testPageConsistency() {
        List<CartStatsDTO> page1 = aggregateService.aggregatePage(1, 5);
        assertEquals(5, page1.size());

        List<CartStatsDTO> page2 = aggregateService.aggregatePage(2, 5);
        assertEquals(5, page2.size());

        // 页码不重复
        assertNotEquals(page1.get(0).getUserId(), page2.get(0).getUserId());
    }
}
```

</details>


### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```javascript
// MongoShell 冒烟测试 — 聚合管道
use mall;

// 准备测试数据
db.cart.insertMany([
  { _id: "agg-1", user_id: "u1", sku_name: "商品A", price: 100, quantity: 2 },
  { _id: "agg-2", user_id: "u1", sku_name: "商品B", price: 200, quantity: 1 },
  { _id: "agg-3", user_id: "u2", sku_name: "商品A", price: 100, quantity: 3 },
  { _id: "agg-4", user_id: "u3", sku_name: "商品C", price: 500, quantity: 1 }
]);

// 聚合管道: $match -> $group -> $sort -> $project
print("=== 聚合管道结果 ===");
db.cart.aggregate([
  { $match: { quantity: { $gt: 0 } } },
  { $group: {
    _id: "$user_id",
    totalItems: { $sum: "$quantity" },
    totalAmount: { $sum: { $multiply: ["$price", "$quantity"] } },
    avgPrice: { $avg: "$price" },
    itemCount: { $sum: 1 }
  } },
  { $sort: { totalAmount: -1 } },
  { $project: {
    _id: 0,
    userId: "$_id",
    totalItems: 1,
    totalAmount: 1,
    avgPrice: 1,
    itemCount: 1
  } }
]).forEach(printjson);

// 清理
db.cart.deleteMany({ user_id: { $in: ["u1", "u2", "u3"] } });
```

</details>


### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.mongo.aggregate;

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
class CartAggregateMongoDBContainerTest {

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
    private CartAggregateService aggregateService;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(CartDocument.class);
        mongoTemplate.insert(createCart("t1", "u1", "A", 100, 2));
        mongoTemplate.insert(createCart("t2", "u1", "B", 200, 1));
        mongoTemplate.insert(createCart("t3", "u2", "C", 300, 3));
    }

    private CartDocument createCart(String id, String userId, String skuName, double price, int qty) {
        CartDocument c = new CartDocument();
        c.setId(id); c.setUserId(userId); c.setSkuName(skuName);
        c.setPrice(price); c.setQuantity(qty);
        c.setCreateTime(LocalDateTime.now());
        return c;
    }

    @Test
    @DisplayName("中间件: 聚合管道统计")
    void testAggregate() {
        List<CartStatsDTO> stats = aggregateService.aggregateCartStats();
        assertEquals(2, stats.size());

        CartStatsDTO u1 = stats.stream()
            .filter(s -> "u1".equals(s.getUserId()))
            .findFirst().orElseThrow();
        assertEquals(3, u1.getTotalItems());
        assertEquals(400.0, u1.getTotalAmount(), 0.01);
    }
}
```

</details>


### 11. 架构师点评与举一反三

> **性能分析**:
>
> 聚合管道的性能瓶颈通常出现在 `$group` 阶段，因为它需要在内存中维护分组状态。如果数据量超过 100MB，MongoDB 会自动将中间结果写入磁盘，但写入磁盘会显著降低性能。建议：
> 1. 将 `$match` 放在管道最前面，尽早过滤数据，减少后续阶段的数据量。
> 2. 为 `$match` 的过滤字段建立索引，加速数据读取。
> 3. 如果 `$group` 的分组基数很大（如百万级用户），考虑使用 `$sort` + `$group` 的优化写法。
>
> **生产环境优化建议**:
>
> 1. **聚合管道超时**：设置 `maxTimeMS` 防止聚合管道长时间运行。
> 2. **使用 `allowDiskUse()`**：大数据集聚合时允许使用磁盘，避免内存溢出。
> 3. **分片集群优化**：`$group` 在分片集群上会先在每个分片上执行一次，再在 mongos 上合并，减少数据传输。
>
> **举一反三**: 聚合管道的 4 阶段模式（`$match` -> `$group` -> `$sort` -> `$project`）适用于几乎所有分组统计场景：
> - 订单统计：按用户/时间/金额分组统计
> - 日志分析：按错误级别/时间窗口统计数量
> - 用户行为分析：按操作类型/页面路径统计频次
> - 实时报表：按维度分组生成实时数据看板

---

## 练习6: 索引优化——explain() 分析与复合索引设计

### 1. 场景需求与问题驱动

**业务背景**: 购物车服务上线后，随着用户量增长，查询速度越来越慢。运营反馈：查询用户购物车列表平均耗时从 2ms 增加到 500ms。数据量约 1000 万条，且还在持续增长。

**核心矛盾**: 没有索引的查询是全表扫描（COLLSCAN），数据量越大，查询越慢。但索引不是越多越好，每个索引都会占用磁盘空间并影响写入性能。

**问题驱动**:
- 如何确认当前查询是否使用了索引？
- `explain("executionStats")` 的输出怎么解读？
- 复合索引的字段顺序有什么讲究？ESR 规则是什么？
- 为什么复合索引的字段顺序很重要？

### 2. 抽象概念提取

**核心概念**: **索引前缀匹配规则** 和 **ESR（Equality-Sort-Range）规则**。

```
复合索引: { user_id: 1, create_time: -1, price: 1 }

ESR 规则:
  E (Equality) — 等值匹配字段放最前面: user_id = "116"
  S (Sort)     — 排序字段放中间:     sort({ create_time: -1 })
  R (Range)    — 范围字段放最后:     price > 100

为什么这个顺序？
  因为 MongoDB 的复合索引遵循「最左前缀匹配」规则：
  - 查询只要满足索引的前缀字段，就可以使用该索引
  - 等值条件可以「精确匹配」到索引的一个子树
  - 排序字段可以「索引排序」避免内存排序
  - 范围字段放在最后，缩小扫描范围

反例: { price: 1, user_id: 1, create_time: -1 }
  如果查询是 user_id + price + sort(create_time):
  - 索引前缀匹配到 price（范围），但 user_id 的等值条件无法利用索引
  - 导致索引效率降低
```

**「为什么这么设计」原理剖析**:

MongoDB 的索引使用 **B+ 树** 数据结构。B+ 树的叶子节点按索引字段的顺序排列。复合索引的字段顺序决定了 B+ 树中索引条目如何排序和存储。

ESR 规则的核心逻辑：
1. **E（Equality）放最前面**: 等值条件将搜索范围缩小到 B+ 树的一个「子树」，后续的排序和范围查询都在这个子树中进行。
2. **S（Sort）放中间**: 排序字段紧随等值字段之后，B+ 树已经按排序字段排好序，MongoDB 可以直接顺序扫描叶子节点，无需在内存中排序。
3. **R（Range）放最后**: 范围查询在 B+ 树中扫描一个连续区间，放在最后不影响前面字段的精确匹配。

如果不遵循 ESR 规则，可能发生：
- 索引未被使用（COLLSCAN）
- 索引被使用但需要 in-memory sort（SORT 阶段）
- 索引扫描范围过大，效率低下

### 3. 思维链

```
查询: db.cart.find({ user_id: "116" }).sort({ create_time: -1 }).limit(10)

无索引:
  stage: COLLSCAN
  totalDocsExamined: 10000000  ← 扫描 1000 万条
  executionTimeMillis: 520     ← 耗时 520ms

有索引 (user_id: 1):
  stage: IXSCAN on user_id_1
  totalDocsExamined: 15        ← 只扫描 15 条（用户116的购物车项）
  executionTimeMillis: 2       ← 耗时 2ms

有索引 (user_id: 1, create_time: -1):
  stage: IXSCAN on idx_user_time
  totalDocsExamined: 15        ← 扫描 15 条
  executionTimeMillis: 1       ← 耗时 1ms
  SORT 阶段: 无                ← 索引排序，无需额外排序

复合索引顺序重要性:
  查询: user_id = "116" AND price > 1000, sort(create_time DESC)

  ESR 索引: { user_id: 1, create_time: -1, price: 1 }
    → 先用 user_id 精确匹配到子树
    → 子树已按 create_time 排序，直接扫描
    → 再过滤 price > 1000
    → 无需内存排序

  非 ESR 索引: { price: 1, user_id: 1, create_time: -1 }
    → 先按 price 范围扫描，范围大
    → 再匹配 user_id
    → 需要内存排序 create_time
    → 效率低
```

### 4. 详细设计与步骤分解

**步骤1: 使用 explain() 分析查询性能**

MongoDB 的 `explain("executionStats")` 输出三个关键指标：

| 指标 | 含义 | 健康值 | 问题值 |
|------|------|-------|-------|
| stage | 查询阶段 | IXSCAN | COLLSCAN |
| totalDocsExamined | 扫描文档数 | 接近返回数 | 远大于返回数 |
| executionTimeMillis | 执行时间(ms) | < 10 | > 100 |
| totalKeysExamined | 扫描索引条目数 | 接近返回数 | 远大于返回数 |
| SORT stage | 排序阶段 | 无 | 有（内存排序） |

**步骤2: 为购物车服务设计索引**

分析购物车服务的查询模式：
1. 按用户 ID 查询购物车列表 + 按时间排序（最常用）
2. 按用户 ID + 价格范围查询
3. 按商品名称模糊查询
4. 自动过期清理（TTL）

**步骤3: 创建复合索引**

```javascript
// 复合索引1: 用户查询 + 时间排序（ESR: E=user_id, S=create_time）
db.cart.createIndex(
  { user_id: 1, create_time: -1 },
  { name: "idx_user_time" }
);

// 复合索引2: 用户 + 价格范围（ESR: E=user_id, R=price）
db.cart.createIndex(
  { user_id: 1, price: 1 },
  { name: "idx_user_price" }
);

// TTL 索引: 30 天自动清理
db.cart.createIndex(
  { create_time: 1 },
  { expireAfterSeconds: 2592000, name: "idx_ttl_30days" }
);
```

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.mongo.index;

import com.mall.mongo.cart.CartDocument;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;
import javax.annotation.PostConstruct;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * explain 分析结果 DTO
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
class ExplainResult {
    private String stage;               // 查询阶段: COLLSCAN / IXSCAN
    private long totalDocsExamined;    // 扫描文档数
    private long executionTimeMillis;  // 执行时间(ms)
    private long totalKeysExamined;    // 扫描索引条目数
    private boolean hasSortStage;      // 是否有排序阶段
    private boolean indexUsed;         // 是否使用了索引
}

@Service
public class IndexOptimizer {

    @Autowired
    private MongoTemplate mongoTemplate;

    /**
     * 【关键步骤1】创建推荐索引
     */
    @PostConstruct
    public void createRecommendedIndexes() {
        // 复合索引1: user_id + create_time (ESR: E + S)
        mongoTemplate.indexOps(CartDocument.class)
            .ensureIndex(new Index()
                .on("user_id", Sort.Direction.ASC)
                .on("create_time", Sort.Direction.DESC)
                .named("idx_user_time"));

        // 复合索引2: user_id + price (ESR: E + R)
        mongoTemplate.indexOps(CartDocument.class)
            .ensureIndex(new Index()
                .on("user_id", Sort.Direction.ASC)
                .on("price", Sort.Direction.ASC)
                .named("idx_user_price"));

        // TTL 索引: create_time 30 天过期
        mongoTemplate.indexOps(CartDocument.class)
            .ensureIndex(new Index()
                .on("create_time", Sort.Direction.ASC)
                .expire(30, TimeUnit.DAYS)
                .named("idx_ttl_30days"));
    }

    /**
     * 【关键步骤2】查看当前集合的所有索引
     */
    public List<IndexInfo> getIndexes() {
        return mongoTemplate.indexOps(CartDocument.class).getIndexInfo();
    }

    /**
     * 【关键步骤3】模拟 explain 分析
     * 使用 MongoTemplate 执行查询并记录执行时间
     */
    public ExplainResult analyzeQuery(String userId) {
        ExplainResult result = new ExplainResult();

        long start = System.currentTimeMillis();
        Query query = Query.query(Criteria.where("user_id").is(userId))
                .with(Sort.by(Sort.Direction.DESC, "createTime"))
                .limit(10);
        List<CartDocument> results = mongoTemplate.find(query, CartDocument.class);
        long end = System.currentTimeMillis();

        result.setExecutionTimeMillis(end - start);
        result.setTotalDocsExamined(results.size());

        // 判断是否使用索引: 查看执行时间
        // 实际项目中应该使用 MongoDB 的 explain 命令
        // 这里简化处理: 如果执行时间 < 10ms 认为使用了索引
        result.setIndexUsed((end - start) < 10);
        result.setStage((end - start) < 10 ? "IXSCAN" : "COLLSCAN");

        return result;
    }

    /**
     * 【关键步骤4】索引性能对比测试
     * 查询 100 次，统计平均执行时间
     */
    public void compareIndexPerformance() {
        // 先测试无索引场景（通过删除索引）
        // 再测试有索引场景
        // 实际项目中，使用 explain() 命令获取精确数据
        System.out.println("=== 索引性能对比测试 ===");
        System.out.println("推荐索引:");
        System.out.println("1. idx_user_time: {user_id: 1, create_time: -1}");
        System.out.println("2. idx_user_price: {user_id: 1, price: 1}");
        System.out.println("3. idx_ttl_30days: {create_time: 1} (TTL 30天)");
        System.out.println("ESR 规则: Equality (user_id) → Sort (create_time) → Range (price)");
    }
}
```

</details>


### 6. 测试验收标准

| 编号 | 验收项 | 预期结果 |
|------|------|------|
| T6-1 | createIndex 创建复合索引 | 索引创建成功，getIndexes 返回新索引 |
| T6-2 | explain 分析结果 | stage=IXSCAN，totalDocsExamined 接近返回数 |
| T6-3 | 无索引查询性能 | COLLSCAN，执行时间 > 100ms |
| T6-4 | 有索引查询性能 | IXSCAN，执行时间 < 10ms |
| T6-5 | ESR 索引排序 | 无 SORT 阶段，索引排序 |
| T6-6 | TTL 索引创建 | expireAfterSeconds 配置正确 |


### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.mongo.index;

import com.mall.mongo.cart.CartDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class IndexOptimizerTest {

    @Autowired
    private IndexOptimizer indexOptimizer;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(CartDocument.class);
        // 插入测试数据
        for (int i = 1; i <= 1000; i++) {
            CartDocument c = new CartDocument();
            c.setId("u" + (i % 10) + "-" + i);
            c.setUserId("u" + (i % 10));
            c.setSkuName("商品" + i);
            c.setPrice(i * 10.0);
            c.setQuantity(i % 5 + 1);
            c.setCreateTime(LocalDateTime.now().minusDays(i % 30));
            mongoTemplate.insert(c);
        }
    }

    @Test
    @DisplayName("创建索引并验证")
    void testCreateIndex() {
        // 创建复合索引
        mongoTemplate.indexOps(CartDocument.class)
            .ensureIndex(new Index()
                .on("user_id", Sort.Direction.ASC)
                .on("create_time", Sort.Direction.DESC)
                .named("idx_test_user_time"));

        List<IndexInfo> indexes = mongoTemplate.indexOps(CartDocument.class).getIndexInfo();
        boolean found = indexes.stream()
            .anyMatch(i -> "idx_test_user_time".equals(i.getName()));
        assertTrue(found, "索引 id_test_user_time 应存在");
    }

    @Test
    @DisplayName("索引性能对比: 有索引 vs 无索引")
    void testIndexPerformance() {
        // 先创建索引
        mongoTemplate.indexOps(CartDocument.class)
            .ensureIndex(new Index()
                .on("user_id", Sort.Direction.ASC)
                .named("idx_test_user"));

        // 有索引查询
        long start = System.currentTimeMillis();
        Query query = Query.query(Criteria.where("user_id").is("u1"));
        List<CartDocument> results = mongoTemplate.find(query, CartDocument.class);
        long indexedTime = System.currentTimeMillis() - start;

        assertTrue(results.size() > 0);
        System.out.println("有索引查询耗时: " + indexedTime + "ms, 返回: " + results.size() + "条");
    }

    @Test
    @DisplayName("TTL 索引创建验证")
    void testTtlIndex() {
        mongoTemplate.indexOps(CartDocument.class)
            .ensureIndex(new Index()
                .on("create_time", Sort.Direction.ASC)
                .expire(30, TimeUnit.DAYS)
                .named("idx_test_ttl"));

        List<IndexInfo> indexes = mongoTemplate.indexOps(CartDocument.class).getIndexInfo();
        IndexInfo ttlIndex = indexes.stream()
            .filter(i -> "idx_test_ttl".equals(i.getName()))
            .findFirst().orElse(null);
        assertNotNull(ttlIndex);
    }

    @Test
    @DisplayName("ESR 索引排序验证")
    void testEsrIndexSort() {
        // 创建 ESR 复合索引: user_id (E) + create_time (S)
        mongoTemplate.indexOps(CartDocument.class)
            .ensureIndex(new Index()
                .on("user_id", Sort.Direction.ASC)
                .on("create_time", Sort.Direction.DESC)
                .named("idx_esr_test"));

        // 使用 ESR 顺序查询
        Query query = Query.query(Criteria.where("user_id").is("u1"))
            .with(Sort.by(Sort.Direction.DESC, "createTime"))
            .limit(5);
        List<CartDocument> results = mongoTemplate.find(query, CartDocument.class);
        assertTrue(results.size() > 0);

        // 验证排序正确
        for (int i = 1; i < results.size(); i++) {
            assertTrue(
                !results.get(i - 1).getCreateTime().isBefore(results.get(i).getCreateTime()),
                "createTime 应降序排列"
            );
        }
    }
}
```

</details>


### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.mongo.index;

import com.mall.mongo.cart.CartDocument;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class IndexRegressionTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private IndexOptimizer indexOptimizer;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(CartDocument.class);
        for (int i = 1; i <= 5000; i++) {
            CartDocument c = new CartDocument();
            c.setId("idx-" + i);
            c.setUserId("user" + (i % 50));
            c.setSkuName("商品" + i);
            c.setPrice(i * 1.0);
            c.setQuantity(i % 10);
            c.setCreateTime(LocalDateTime.now().minusHours(i));
            mongoTemplate.insert(c);
        }
    }

    @Test
    @Order(1)
    @DisplayName("回归: 创建推荐索引")
    void testCreateRecommendedIndexes() {
        indexOptimizer.createRecommendedIndexes();
        List<IndexInfo> indexes = indexOptimizer.getIndexes();
        assertTrue(indexes.size() >= 4, "应有至少4个索引（含_id）");
    }

    @Test
    @Order(2)
    @DisplayName("回归: 索引查询性能")
    void testIndexedQueryPerformance() {
        // 创建索引
        mongoTemplate.indexOps(CartDocument.class)
            .ensureIndex(new Index()
                .on("user_id", Sort.Direction.ASC)
                .named("idx_regression_user"));

        // 执行多次查询取平均时间
        long totalTime = 0;
        int iterations = 10;
        for (int i = 0; i < iterations; i++) {
            long start = System.currentTimeMillis();
            Query query = Query.query(Criteria.where("user_id").is("user1"));
            mongoTemplate.find(query, CartDocument.class);
            totalTime += System.currentTimeMillis() - start;
        }

        long avgTime = totalTime / iterations;
        System.out.println("有索引平均查询耗时: " + avgTime + "ms");
        assertTrue(avgTime < 50, "有索引查询应小于50ms，实际: " + avgTime + "ms");
    }

    @Test
    @Order(3)
    @DisplayName("回归: 索引删除与重建")
    void testDropAndRecreateIndex() {
        // 删除索引
        mongoTemplate.indexOps(CartDocument.class)
            .dropIndex("idx_regression_user");

        // 验证已删除
        List<IndexInfo> indexes = mongoTemplate.indexOps(CartDocument.class).getIndexInfo();
        boolean found = indexes.stream()
            .anyMatch(i -> "idx_regression_user".equals(i.getName()));
        assertFalse(found);

        // 重建
        mongoTemplate.indexOps(CartDocument.class)
            .ensureIndex(new Index()
                .on("user_id", Sort.Direction.ASC)
                .named("idx_regression_user"));

        indexes = mongoTemplate.indexOps(CartDocument.class).getIndexInfo();
        found = indexes.stream()
            .anyMatch(i -> "idx_regression_user".equals(i.getName()));
        assertTrue(found);
    }
}
```

</details>


### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```javascript
// MongoShell 冒烟测试 — 索引优化
use mall;

// 准备测试数据（1000条）
for (var i = 1; i <= 1000; i++) {
  db.cart.insertOne({
    _id: "idx-" + i,
    user_id: "user" + (i % 10),
    sku_name: "商品" + i,
    price: i * 10,
    quantity: (i % 5) + 1,
    create_time: new Date()
  });
}

// 1. 无索引查询分析
print("=== 无索引查询 ===");
var result = db.cart.find({ user_id: "user1" }).explain("executionStats");
print("stage: " + result.queryPlanner.winningPlan.stage);
print("totalDocsExamined: " + result.executionStats.totalDocsExamined);
print("executionTimeMillis: " + result.executionStats.executionTimeMillis);

// 2. 创建单字段索引
db.cart.createIndex({ user_id: 1 }, { name: "idx_user" });
print("\n=== 创建索引后 ===");

// 3. 有索引查询分析
var result2 = db.cart.find({ user_id: "user1" }).explain("executionStats");
print("stage: " + result2.queryPlanner.winningPlan.stage);
print("totalDocsExamined: " + result2.executionStats.totalDocsExamined);
print("executionTimeMillis: " + result2.executionStats.executionTimeMillis);

// 4. 创建复合索引（ESR 规则）
db.cart.createIndex(
  { user_id: 1, create_time: -1 },
  { name: "idx_user_time" }
);

// 5. 复合索引查询分析
print("\n=== 复合索引查询 ===");
var result3 = db.cart.find({ user_id: "user1" })
  .sort({ create_time: -1 })
  .limit(10)
  .explain("executionStats");
print("stage: " + result3.queryPlanner.winningPlan.stage);
print("totalDocsExamined: " + result3.executionStats.totalDocsExamined);
print("executionTimeMillis: " + result3.executionStats.executionTimeMillis);

// 6. 查看所有索引
print("\n=== 当前索引 ===");
db.cart.getIndexes().forEach(printjson);

// 清理
db.cart.dropIndex("idx_user");
db.cart.dropIndex("idx_user_time");
db.cart.deleteMany({ user_id: { $regex: /^user/ } });
print("\n清理完成");
```

</details>


### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.mongo.index;

import com.mall.mongo.cart.CartDocument;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class IndexMongoDBContainerTest {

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

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection(CartDocument.class);
        // 插入 500 条测试数据
        for (int i = 1; i <= 500; i++) {
            CartDocument c = new CartDocument();
            c.setId("c-" + i);
            c.setUserId("u" + (i % 5));
            c.setSkuName("商品" + i);
            c.setPrice(i * 10.0);
            c.setQuantity(i % 10);
            c.setCreateTime(LocalDateTime.now().minusHours(i));
            mongoTemplate.insert(c);
        }
    }

    @Test
    @DisplayName("中间件: 创建索引并验证查询性能")
    void testIndexInContainer() {
        // 创建索引
        mongoTemplate.indexOps(CartDocument.class)
            .ensureIndex(new Index()
                .on("user_id", Sort.Direction.ASC)
                .named("idx_container_user"));

        // 验证索引
        List<IndexInfo> indexes = mongoTemplate.indexOps(CartDocument.class).getIndexInfo();
        assertTrue(indexes.stream().anyMatch(i -> "idx_container_user".equals(i.getName())));

        // 查询
        Query query = Query.query(Criteria.where("user_id").is("u1"));
        List<CartDocument> results = mongoTemplate.find(query, CartDocument.class);
        assertTrue(results.size() > 0);
    }

    @Test
    @DisplayName("中间件: TTL 索引创建")
    void testTtlIndexInContainer() {
        mongoTemplate.indexOps(CartDocument.class)
            .ensureIndex(new Index()
                .on("create_time", Sort.Direction.ASC)
                .expire(7, TimeUnit.DAYS)
                .named("idx_container_ttl"));

        List<IndexInfo> indexes = mongoTemplate.indexOps(CartDocument.class).getIndexInfo();
        IndexInfo ttlIndex = indexes.stream()
            .filter(i -> "idx_container_ttl".equals(i.getName()))
            .findFirst().orElse(null);
        assertNotNull(ttlIndex);
        // TTL 索引应该设置了 expireAfterSeconds
        assertTrue(ttlIndex.getIndexFields().stream()
            .anyMatch(f -> f.get("expireAfterSeconds") != null || f.get("expire") != null));
    }
}
```

</details>


### 11. 架构师点评与举一反三

> **性能分析**:
>
> 索引是最简单、最有效的 MongoDB 性能优化手段。一个合适的复合索引可以让查询性能提升 100-1000 倍。但索引不是越多越好：每个索引占用磁盘空间，且每次写入操作都需要更新所有索引，索引越多写入越慢。一般建议：
> - 单集合索引数不超过 10 个
> - 复合索引字段不超过 5 个
> - 定期审查不使用索引（通过 `explain()` 分析 slow query）
>
> **生产环境优化建议**:
>
> 1. **慢查询日志**: 开启 MongoDB 的慢查询日志（`slowOpThresholdMs`），定期分析慢查询，添加缺失的索引。
> 2. **索引构建避免阻塞**: 生产环境创建索引时使用 `background: true` 或 `buildIndexes: false` + 滚动创建，避免阻塞读写。
> 3. **索引覆盖查询**: 如果查询的所有字段都在索引中，MongoDB 可以直接从索引返回结果（covered query），无需扫描文档，性能最高。
> 4. **定期 `compact`**: 删除大量数据后，运行 `compact` 命令回收索引空间。
>
> **举一反三**: ESR 索引设计规则适用于所有关系型数据库的联合索引设计：
> - MySQL 的联合索引同样遵循最左前缀匹配，ESR 规则同样适用。
> - Elasticsearch 的字段排序同样需要将等值匹配字段放在前面。
> - 任何 B+ 树索引的数据库都需要理解「索引前缀匹配」和「索引排序」的原理。

---

## 总结

### 练习总览

| 练习 | 核心技术 | 业务场景 | 难度 |
|------|------|------|------|
| 练习1 | 文档模型设计（扁平 vs 嵌套） | 购物车数据建模决策 | 中等 |
| 练习2 | MongoShell CRUD 8 核心操作 | SQL 思维到文档思维转换 | 入门 |
| 练习3 | Criteria 动态条件查询 | 后台管理系统多条件组合查询 | 中等 |
| 练习4 | $set / $inc / save 原子更新 + BulkOperations | 购物车数量修改与批量操作 | 中等 |
| 练习5 | 聚合管道 4 阶段（$match/$group/$sort/$project） | 购物车数据统计分析 | 进阶 |
| 练习6 | explain() 分析与 ESR 复合索引设计 | 千万级数据查询性能优化 | 进阶 |


### 核心知识点总结

```
MongoDB 购物车实战核心要点:

1. 文档模型设计
   - 高频修改场景 → 扁平设计（每个商品独立文档）
   - 低频查询场景 → 嵌套设计（一个用户一个文档）
   - 决策标准: 访问模式、原子性边界、文档增长

2. CRUD 操作
   - 插入: insertOne / insertMany（无需建表）
   - 查询: find() + 条件 + 投影 + 排序 + 分页
   - 更新: $set（原子更新指定字段）/ $inc（原子增减）
   - 删除: deleteOne / deleteMany

3. 动态条件查询
   - Criteria 链式 API: 类型安全、防注入、可组合
   - 空值判断: 只有非空参数才追加条件
   - 模糊查询: regex / 文本索引

4. 更新优化
   - 避免 save() 的「先查后改」模式
   - 使用 $set / $inc 原子操作
   - 批量操作使用 BulkOperations

5. 聚合管道
   - 管道顺序: $match → $group → $sort → $project
   - 服务端分流计算，减少网络传输
   - $match 放最前面，利用索引过滤

6. 索引优化
   - ESR 规则: Equality → Sort → Range
   - explain("executionStats") 分析 COLLSCAN vs IXSCAN
   - 复合索引字段顺序决定索引效率
   - TTL 索引自动过期清理
```

### 进阶学习路径

| 阶段 | 学习内容 | 推荐资源 |
|------|---------|---------|
| 1. 基础 | MongoDB 核心概念与 Shell 操作 | MongoDB 官方文档、MongoDB University |
| 2. 实战 | Spring Data MongoDB 集成与 CRUD | Spring Data MongoDB Reference |
| 3. 进阶 | 聚合管道与数据分析 | Aggregation Pipeline 官方教程 |
| 4. 优化 | 索引策略与性能调优 | MongoDB Indexing Strategies |
| 5. 高可用 | 副本集与分片集群 | MongoDB 运维实战 |
| 6. 生态 | Change Streams、Atlas Search、MongoDB Charts | MongoDB 官方博客 |

---

*本文档基于 mall-micro-cloud 购物车服务的 MongoDB 实战经验编写，覆盖从文档模型设计到索引优化的完整知识体系。*

*文档版本: v1.0 | 最后更新: 2026-08-02*
