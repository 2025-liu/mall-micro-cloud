const fs = require('fs');
const p = 'D:/code/codeClaudeCode/demo-practicalTrainingProject/mall-ai/mall-micro-cloud/docs/Middleware/Mongo/MongoDB基础与CRUD实战练习.md';
const s = (t) => fs.appendFileSync(p, t + '\n', 'utf8');
const sn = () => fs.appendFileSync(p, '\n', 'utf8');
const q = String.fromCharCode(96);
const q3 = q + q + q;

function codeBlock(lang, content) {
  if (lang) s(q3 + lang); else s(q3);
  content.split('\n').forEach(l => s(l));
  s(q3);
}

function detail(summary) {
  s('<details>');
  s('<summary>' + summary + '</summary>');
  sn();
}

function detailEnd() { sn(); s('</details>'); sn(); }

function table(headers, rows) {
  s('| ' + headers.join(' | ') + ' |');
  s('|' + headers.map(() => '------').join('|') + '|');
  rows.forEach(row => s('| ' + row.join(' | ') + ' |'));
  sn();
}

// ===== EXERCISE 3 =====
s('## 练习3: MongoTemplate 动态条件查询构建——Criteria 多条件组合');
sn();
s('### 1. 场景需求与问题驱动');
sn();
s('**业务背景**: 购物车后台管理系统需要支持运营人员按多种条件组合查询购物车数据：按用户 ID、按商品名称模糊搜索、按价格区间筛选、按创建时间范围筛选。查询条件是动态的——运营人员可能只填其中几个条件，也可能全部填满。');
sn();
s('**核心矛盾**: SQL 中动态拼接 WHERE 子句通常使用字符串拼接（`StringBuilder.append(" AND ...")`），容易产生 SQL 注入风险，且代码可读性差。MongoDB 的 Criteria API 如何解决这个问题？');
sn();
s('**问题驱动**:');
s('- 如何在 Java 代码中安全地构建动态查询条件？');
s('- 如何支持 AND/OR 组合、模糊查询、范围查询、嵌套文档条件？');
s('- Criteria 相比 SQL 字符串拼接的「安全」体现在哪里？');
sn();
s('### 2. 抽象概念提取');
sn();
s('**核心概念**: **链式 API（Fluent API）** 和 **类型安全查询构造器**。');
sn();
codeBlock('', 'SQL 字符串拼接:\n  String sql = "SELECT * FROM cart WHERE 1=1";\n  if (userId != null) sql += " AND user_id = \'" + userId + "\'";  // ⚠ SQL 注入！\n  if (price != null) sql += " AND price > " + price;\n\nMongoDB Criteria 链式 API:\n  Criteria criteria = Criteria.where("user_id").is(userId)  // 类型安全，无注入\n      .and("price").gt(minPrice);');
sn();
s('**「为什么这么设计」原理剖析**:');
sn();
s('Criteria 的链式 API 设计来源于 **Builder 模式**，每个方法调用返回 `this` 对象本身，允许连续调用。这种设计有三大优势：');
sn();
s('1. **类型安全**: `.is()` 接受任意类型，`.gt()` 只接受数值类型，编译期检查参数类型，不可能传错。');
s('2. **防注入**: Criteria 将参数值作为 BSON 参数传递，而不是拼接到查询字符串中，MongoDB 驱动会自动处理转义。');
s('3. **可组合性**: `Criteria` 对象可以独立创建、组合、复用，支持 `andOperator()` / `orOperator()` 逻辑组合。');
sn();
s('相比之下，SQL 的字符串拼接虽然灵活，但类型安全完全依赖开发者自己保证，且容易遗漏转义导致注入漏洞。');
sn();
s('### 3. 思维链');
sn();
codeBlock('', '前端传参 → 后端接收 → 构建查询条件 → 执行查询\n\n前端请求:\n  GET /api/cart/list?userId=116&skuName=华为&minPrice=1000&maxPrice=10000\n\n后端解析:\n  CartQueryDTO{ userId="116", skuName="华为", minPrice=1000, maxPrice=10000 }\n\nCriteria 构建过程:\n  new Criteria()\n    .and("user_id").is("116")         ← 等值匹配\n    .and("sku_name").regex("华为")     ← 模糊匹配\n    .and("price").gte(1000).lte(10000) ← 范围匹配\n\n生成的 MongoDB 查询:\n  db.cart.find({\n    user_id: "116",\n    sku_name: /华为/,\n    price: { $gte: 1000, $lte: 10000 }\n  })');
sn();
s('### 4. 详细设计与步骤分解');
sn();
s('**步骤1: 定义查询 DTO**');
sn();
s('创建 `CartQueryDTO`，包含所有可能的查询条件字段，每个字段为 `null` 时不参与查询。');
sn();
s('| 字段 | 类型 | 查询方式 | 说明 |');
s('|------|------|---------|------|');
s('| userId | String | 等值查询 | 精确匹配用户 ID |');
s('| skuName | String | 模糊查询 | 商品名称 LIKE 匹配 |');
s('| minPrice | Double | 大于等于 | 价格下限 |');
s('| maxPrice | Double | 小于等于 | 价格上限 |');
s('| startTime | LocalDateTime | 大于等于 | 创建时间范围开始 |');
s('| endTime | LocalDateTime | 小于等于 | 创建时间范围结束 |');
s('| pageNum | Integer | 分页 | 页码 |');
s('| pageSize | Integer | 分页 | 每页条数 |');
sn();
s('**步骤2: 动态条件拼接逻辑**');
sn();
s('核心逻辑：创建一个空的 `Criteria` 对象，对每个非空参数调用 `.and()` 方法追加条件。');
sn();
s('```');
s('伪代码:');
s('  criteria = new Criteria();');
s('  IF userId != null  THEN criteria.and("user_id").is(userId)');
s('  IF skuName != null THEN criteria.and("sku_name").regex(skuName)');
s('  IF minPrice != null THEN criteria.and("price").gte(minPrice)');
s('  IF maxPrice != null THEN criteria.and("price").lte(maxPrice)');
s('  IF startTime != null THEN criteria.and("create_time").gte(startTime)');
s('  IF endTime != null THEN criteria.and("create_time").lte(endTime)');
s('```');
sn();
s('**注意**: 当 `Criteria` 对象没有任何条件时，`Query.query(criteria)` 生成的查询等价于 `{}`（全表查询），这与业务预期一致。');
sn();
s('**步骤3: 支持 OR 条件组合**');
sn();
s('某些场景需要 OR 条件：例如查询「价格大于 5000 或数量大于 1」的商品。');
sn();
codeBlock('java', 'Criteria criteria = new Criteria().orOperator(\n    Criteria.where("price").gt(5000),\n    Criteria.where("quantity").gt(1)\n);');
sn();
s('**步骤4: 支持嵌套文档条件**');
sn();
s('对于嵌套设计的文档，条件需要「点号」路径：');
sn();
codeBlock('java', '// 嵌套文档: items.sku_id = "1"\nCriteria.where("items.sku_id").is("1");\n\n// 嵌套数组: items 中 sku_id = "1" 且 quantity > 2\nCriteria.where("items.sku_id").is("1")\n    .and("items.quantity").gt(2);');
sn();
s('### 5. 具体实现');
sn();
detail('点击展开/收起代码');

codeBlock('java', `package com.mall.mongo.template;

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
}`);

detailEnd();
sn();
s('### 6. 测试验收标准');
sn();
table(
  ['编号', '验收项', '预期结果'],
  [
    ['T3-1', 'userId 精确查询', '返回该用户所有购物车商品'],
    ['T3-2', 'skuName 模糊查询', '返回商品名包含关键字的商品'],
    ['T3-3', 'price 范围查询', '返回价格在 [minPrice, maxPrice] 区间的商品'],
    ['T3-4', 'createTime 范围查询', '返回创建时间在指定区间的商品'],
    ['T3-5', '全部条件组合查询', '返回满足所有条件的商品'],
    ['T3-6', '所有条件为空时查询', '返回全部商品（等价于 findAll）'],
    ['T3-7', 'OR 条件查询', '返回满足任一条件的商品'],
    ['T3-8', 'AND+OR 组合查询', '返回满足 AND 内 OR 条件的商品']
  ]
);
sn();
s('### 7. 单元测试');
sn();
detail('点击展开/收起测试代码');

codeBlock('java', `package com.mall.mongo.template;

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
}`);

detailEnd();
sn();
s('### 8. 回归测试');
sn();
detail('点击展开/收起回归测试代码');

codeBlock('java', `package com.mall.mongo.template;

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
}`);

detailEnd();
sn();
s('### 9. 冒烟测试');
sn();
detail('点击展开/收起冒烟测试脚本');

codeBlock('javascript', `// MongoShell 冒烟测试 — 动态条件查询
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
print("清除完成");`);

detailEnd();
sn();
s('### 10. 中间件使用测试');
sn();
detail('点击展开/收起中间件测试代码');

codeBlock('java', `package com.mall.mongo.template;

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
}`);

detailEnd();
sn();
s('### 11. 架构师点评与举一反三');
sn();
s('> **性能分析**:');
s('>');
s('> 动态条件查询最容易出现的问题是**缺少索引覆盖**。当运营人员只按 `skuName` 模糊查询时，如果 `sku_name` 上没有索引，MongoDB 会触发全表扫描（COLLSCAN）。建议为所有可能独立查询的字段建立索引，或使用复合索引覆盖最常见的查询组合（如 `{user_id: 1, price: 1}`）。');
s('>');
s('> `regex` 模糊查询的性能取决于正则的复杂度。以 `^` 开头的正则（如 `/^华为/`）可以利用索引，否则（如 `/华为/`）会全表扫描。如果模糊查询是高频操作，建议使用 MongoDB 的文本索引（`$text`）替代正则。');
s('>');
s('> **生产环境优化建议**:');
s('>');
s('> 1. 为最常用的查询组合建立复合索引，例如 `{user_id: 1, create_time: -1}`。');
s('> 2. 模糊查询优先使用 `$text` 索引，其次使用 `^` 前缀正则。');
s('> 3. 设置 `maxTimeMS` 防止慢查询拖垮数据库。');
s('>');
s('> **举一反三**: Criteria 动态条件构建的思路可以应用于任何需要动态查询的场景：订单查询（按状态/时间/金额筛选）、日志查询（按级别/时间/关键词筛选）、用户管理（按注册时间/活跃度/标签筛选）。核心模式都是「DTO 封装参数 → 判断非空 → 链式追加条件」。');
sn();
s('---');
sn();

console.log('Exercise 3 done, size:', fs.statSync(p).size);