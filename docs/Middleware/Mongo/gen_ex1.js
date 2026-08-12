const fs = require('fs');
const path = require('path');
const p = 'D:/code/codeClaudeCode/demo-practicalTrainingProject/mall-ai/mall-micro-cloud/docs/Middleware/Mongo/MongoDB基础与CRUD实战练习.md';

const s = (t) => fs.appendFileSync(p, t + '\n', 'utf8');
const sn = () => fs.appendFileSync(p, '\n', 'utf8');
const q = String.fromCharCode(96);
const q3 = q + q + q;

function codeBlock(lang, content) {
  if (lang) {
    s(q3 + lang);
  } else {
    s(q3);
  }
  const lines = content.split('\n');
  lines.forEach(l => s(l));
  s(q3);
}

function section(title) {
  s('### ' + title);
  sn();
}

function td(title) {
  s('### ' + title);
  sn();
}

function detail(summary) {
  s('<details>');
  s('<summary>' + summary + '</summary>');
  sn();
}

function detailEnd() {
  sn();
  s('</details>');
  sn();
}

function table(headers, rows) {
  s('| ' + headers.join(' | ') + ' |');
  s('|' + headers.map(() => '------').join('|') + '|');
  rows.forEach(row => {
    s('| ' + row.join(' | ') + ' |');
  });
  sn();
}

// ===== HEADER already written =====

// ===== EXERCISE 1 =====
s('## 练习1: 文档模型设计——购物车「扁平」vs「嵌套」设计对比与决策分析');
sn();
s('### 1. 场景需求与问题驱动');
sn();
s('**业务背景**: 在电商购物车系统中，用户频繁执行以下操作：');
sn();
s('- 将商品加入购物车（每次浏览商品时可点击「加入购物车」）');
s('- 修改购物车中某商品的数量（+1 / -1 / 直接输入数量）');
s('- 从购物车中删除某商品');
s('- 勾选/取消勾选某商品（准备结算）');
s('- 查询购物车列表（进入购物车页面时触发）');
sn();
s('**核心矛盾**: 这些操作中，**高频修改**（加/删/改数量）是主体，而查询购物车列表仅在用户查看购物车时触发。如何设计 MongoDB 文档模型，使得高频修改操作足够高效，同时保证查询体验？');
sn();
s('**问题驱动**:');
s('- 如果每个用户一个文档（嵌套设计），如何修改数组中的某个商品数量？');
s('- 如果每个商品一个文档（扁平设计），如何保证同一用户的操作不会产生锁冲突？');
s('- 两种设计在并发场景下，谁更优？为什么？');
sn();
s('### 2. 抽象概念提取');
sn();
s('**核心概念**: 文档模型设计中的**聚合度（Aggregation Granularity）**决策。');
sn();
s('**两种设计模式**:');
sn();
codeBlock('', '嵌套设计（Embedded Pattern）:\n  一个用户 = 一个文档 = 完整的购物车聚合\n  粒度: 粗粒度（用户级）\n\n扁平设计（Flat Pattern / Referenced Pattern）:\n  一个商品 = 一个文档 = 独立的购物车项\n  粒度: 细粒度（商品项级）');
sn();
s('**「为什么这么设计」原理剖析**:');
sn();
s('MongoDB 的文档模型设计核心在于回答一个问题：**「什么应该放在同一个文档中？」**');
sn();
s('判断标准有三条：');
s('1. **访问模式（Access Pattern）**: 如果数据总是被一起查询，就放在一起；如果数据经常被独立操作，就分开存放。');
s('2. **原子性边界（Atomicity Boundary）**: 单文档操作是原子的，多文档操作需要事务。如果业务要求一组操作要么全部成功要么全部失败，就放在一个文档中。');
s('3. **文档大小增长（Document Growth）**: 数组是单向增长的，如果数组元素会无限增长，就不适合内嵌（文档最大 16MB）。');
sn();
s('**购物车的特殊性**:');
s('- 购物车商品项是**独立操作**的（修改 A 商品不影响 B 商品）');
s('- 每个商品项都有独立的业务逻辑（数量、价格、促销标签）');
s('- 并发场景下，多个商品项可能被同时操作');
s('- 购物车商品数量会随用户浏览而增长，无上限');
sn();
s('这三点都指向**扁平设计**更优。');
sn();
s('### 3. 思维链');
sn();
codeBlock('', '需求: 用户「116」将商品「1」的数量从2改为3\n\n嵌套设计（一个用户一个文档）:\n┌───────────────────────────────────────────────────────────────┐\n│ cart_116 文档                                                  │\n│ {                                                              │\n│   _id: "cart_116",                                             │\n│   userId: "116",                                               │\n│   items: [                                                     │\n│     { skuId: 1, quantity: 2 },   ← 需要定位到数组元素          │\n│     { skuId: 2, quantity: 1 }                                  │\n│   ]                                                            │\n│ }                                                              │\n│                                                               │\n│ 操作: db.cart.updateOne(                                      │\n│   { _id: "cart_116", "items.skuId": 1 },                     │\n│   { $set: { "items.$.quantity": 3 } }   ← 位置运算符 $      │\n│ )                                                              │\n│                                                               │\n│ ⚠ 问题:                                                       │\n│ 1. 位置运算符 $ 只能匹配第一个符合条件的元素                  │\n│ 2. 整个文档写锁，两件商品同时操作会排队                        │\n│ 3. 数组元素定位需要两层条件，复杂度高                          │\n└───────────────────────────────────────────────────────────────┘\n\n扁平设计（每个商品一个文档）:\n┌───────────────────────────────────────────────────────────────┐\n│ cart_116-1 文档                                               │\n│ { _id: "116-1", userId: "116", skuId: "1", quantity: 2 }    │\n│                                                               │\n│ cart_116-2 文档                                               │\n│ { _id: "116-2", userId: "116", skuId: "2", quantity: 1 }    │\n│                                                               │\n│ 操作: db.cart.updateOne(                                      │\n│   { _id: "116-1" },                                          │\n│   { $set: { quantity: 3 } }     ← 直接按ID更新，简单         │\n│ )                                                              │\n│                                                               │\n│ ✅ 优势:                                                      │\n│ 1. 直接按 _id 操作，无需数组定位                              │\n│ 2. 不同文档独立写锁，无冲突                                    │\n│ 3. 操作简单，易于理解和维护                                    │\n└───────────────────────────────────────────────────────────────┘\n\n对比结论: 扁平设计在「高频修改」场景下，操作复杂度 O(1)，嵌套设计 O(n)。');
sn();
s('### 4. 详细设计与步骤分解');
sn();
s('**步骤1: 定义两种模型实体类**');
sn();
s('嵌套设计 CartNestedDocument（一个用户一个文档）:');
s('- `@Id` 主键: userId');
s('- `items` 字段: List<CartItem> 内嵌数组');
s('- 优点: 一次查询获取全部购物车数据');
s('- 缺点: 修改某个商品需要定位到数组元素，使用 $ 位置运算符');
sn();
s('扁平设计 CartDocument（每个商品一个文档）:');
s('- `@Id` 主键: userId + "-" + skuId（组合主键）');
s('- 每个字段独立存储');
s('- 优点: 操作简单，修改/删除方便');
s('- 缺点: 查询购物车列表需要查多条记录');
sn();
s('**步骤2: 分析核心操作差异**');
sn();
table(
  ['操作', '嵌套设计（MongoShell）', '扁平设计（MongoShell）'],
  [
    ['新增商品', '`$push` 到数组', '`insertOne` 新文档'],
    ['修改数量', '`$set` + 位置运算符 `$`', '`updateOne` + `_id`'],
    ['删除商品', '`$pull` 从数组移除', '`deleteOne` + `_id`'],
    ['查询列表', '`findOne` 查一个文档', '`find` 查多个文档']
  ]
);
sn();
s('**步骤3: 决策分析矩阵**');
sn();
table(
  ['对比维度', '权重', '嵌套设计评分', '扁平设计评分'],
  [
    ['修改单个商品', '高', '3（需 $ 运算符）', '5（直接按ID）'],
    ['删除单个商品', '高', '3（需 $pull）', '5（直接按ID）'],
    ['并发安全性', '中', '2（整文档锁）', '5（独立文档锁）'],
    ['查询效率', '中', '5（一次查询）', '4（需查多条）'],
    ['文档增长', '高', '2（有16MB上限）', '5（无限制）'],
    ['代码可读性', '中', '3（数组操作复杂）', '5（简单直观）'],
    ['**总分**', '', '**18**', '**29**']
  ]
);
sn();
s('**结论**: 扁平设计总分 29 > 18，且在高权重维度上优势明显，因此当前项目选择扁平设计。');
sn();
s('### 5. 具体实现');
sn();
detail('点击展开/收起代码');

codeBlock('java', `package com.mall.mongo.cart;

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
}`);

codeBlock('java', `package com.mall.mongo.cart;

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
}`);

codeBlock('java', `package com.mall.mongo.cart;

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
}`);

codeBlock('java', `package com.mall.mongo.cart;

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
}`);

detailEnd();
sn();
s('### 6. 测试验收标准');
sn();
table(
  ['编号', '验收项', '预期结果'],
  [
    ['T1-1', '扁平设计新增商品', '插入新文档，_id 为 userId-skuId'],
    ['T1-2', '扁平设计修改数量', '只更新 quantity 字段，其他字段不变'],
    ['T1-3', '扁平设计删除商品', '删除指定 _id 的文档'],
    ['T1-4', '扁平设计查询列表', '返回该用户的所有购物车商品'],
    ['T1-5', '嵌套设计新增商品', '向 items 数组 push 新元素'],
    ['T1-6', '嵌套设计修改数量', '通过 items.$.quantity 定位更新'],
    ['T1-7', '嵌套设计删除商品', '通过 $pull 从数组移除元素'],
    ['T1-8', '嵌套设计查询列表', '一次查询返回完整文档'],
    ['T1-9', '并发场景对比', '扁平设计无锁冲突，嵌套设计有整文档锁']
  ]
);
sn();
s('### 7. 单元测试');
sn();
detail('点击展开/收起测试代码');

codeBlock('java', `package com.mall.mongo.cart;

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
}`);

detailEnd();
sn();
s('### 8. 回归测试');
sn();
detail('点击展开/收起回归测试代码');

codeBlock('java', `package com.mall.mongo.cart;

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
}`);

detailEnd();
sn();
s('### 9. 冒烟测试');
sn();
detail('点击展开/收起冒烟测试脚本');

codeBlock('javascript', `// MongoShell 冒烟测试脚本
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
print("嵌套修改成功");`);

detailEnd();
sn();
s('### 10. 中间件使用测试');
sn();
detail('点击展开/收起中间件测试代码');

codeBlock('java', `package com.mall.mongo.cart;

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
}`);

detailEnd();
sn();
s('### 11. 架构师点评与举一反三');
sn();
s('> **性能分析**:');
s('>');
s('> 扁平设计的核心优势在于**写操作的无竞争性**。在 MongoDB 中，写操作是单文档级别的原子操作。扁平设计下，每个商品是一个独立文档，10 个并发修改对应 10 个独立文档，MongoDB 可以并行处理。嵌套设计下，10 个修改都集中在一个文档上，MongoDB 的写锁（WiredTiger 存储引擎的文档级锁）会排队执行，随着并发量上升，延迟会明显增加。');
s('>');
s('> **生产环境优化建议**:');
s('>');
s('> 1. 如果用户购物车商品数量极少（< 20 件），嵌套设计的查询优势（一次查询）可能超过扁平设计。可以设置阈值，超过 20 件自动转为扁平设计。');
s('> 2. 组合主键 `userId-skuId` 确保同一用户同一商品只有一个文档，天然去重。');
s('> 3. 对于超大规模用户（千万级），扁平设计更容易做分片，以 `userId` 作为分片键即可。');
s('>');
s('> **举一反三**: 同样的设计思路适用于以下场景:');
s('> - 订单明细（每个订单项一个文档 vs 一个订单一个文档嵌套所有明细）');
s('> - 收藏夹（每个收藏商品一个文档 vs 一个用户一个文档嵌套所有收藏）');
s('> - 购物清单（每个清单项独立操作）');
s('>');
s('> 判断标准始终是这三点：**访问模式、原子性边界、文档增长**。');
sn();
s('---');
sn();

console.log('Exercise 1 done, size:', fs.statSync(p).size);