const fs = require('fs');
const p = 'D:/code/codeClaudeCode/demo-practicalTrainingProject/mall-ai/mall-micro-cloud/docs/Middleware/Mongo/MongoDB基础与CRUD实战练习.md';

const s = (t) => fs.appendFileSync(p, t + '\n', 'utf8');
const sn = () => fs.appendFileSync(p, '\n', 'utf8');
const q = String.fromCharCode(96);
const q3 = q + q + q;

function codeBlock(lang, content) {
  if (lang) s(q3 + lang);
  else s(q3);
  const lines = content.split('\n');
  lines.forEach(l => s(l));
  s(q3);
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

// ===== EXERCISE 2 =====
s('## 练习2: MongoShell CRUD——从 SQL 思维到文档思维的 8 个核心操作');
sn();
s('### 1. 场景需求与问题驱动');
sn();
s('**业务背景**: 后端开发人员习惯了 SQL 的声明式操作（`SELECT ... FROM ... WHERE ...`），切换到 MongoDB 后，最大的挑战不是学会新语法，而是**改变思维方式**。');
sn();
s('**核心矛盾**:');
s('- SQL 操作面向「行和列」，MongoDB 操作面向「文档和字段」');
s('- SQL 的 `INSERT INTO` 需要先定义表结构，MongoDB 直接插入 JSON 文档');
s('- SQL 的 `UPDATE` 通常是全字段更新，MongoDB 可以只更新指定字段');
s('- SQL 的 `JOIN` 需要跨表关联，MongoDB 建议通过内嵌文档或聚合管道实现');
sn();
s('**问题驱动**: 如果只会用 SQL 思维写 MongoDB，会出现哪些问题？');
s('- 习惯用 `save()` 全量替换，却不知道 `$set` 更高效');
s('- 习惯用 `for` 循环逐条更新，却不知道 `updateMany` 批量操作');
s('- 习惯在应用层做分页计数，却不知道 MongoDB 原生支持 `skip + limit`');
sn();
s('### 2. 抽象概念提取');
sn();
s('**核心概念**: **声明式 vs 命令式**的思维转换。');
sn();
codeBlock('', 'SQL 思维: 「我要什么数据」 → 声明表名、列名、条件\n  SELECT sku_name, quantity FROM cart WHERE user_id = "116"\n\nMongoDB 思维: 「我要怎么匹配数据」 → 描述文档结构、字段路径、操作符\n  db.cart.find({ user_id: "116" }, { sku_name: 1, quantity: 1 })');
sn();
s('**「为什么这么设计」原理剖析**:');
sn();
s('SQL 的声明式语法建立在**固定表结构**之上，数据库知道每列的类型、长度、约束，因此可以优化执行计划。');
sn();
s('MongoDB 的查询语法建立在**文档的自描述结构**之上，每个文档都是独立的 JSON 对象，字段名和类型都可能不同。因此 MongoDB 的查询条件必须「精确描述」文档的结构：');
sn();
s('- `{ field: value }` 表示等值匹配，类似 SQL 的 `WHERE field = value`');
s('- `{ field: { $gt: value } }` 表示范围匹配，操作符嵌入在字段值中');
s('- `{ $or: [...] }` 表示逻辑或，与 SQL 的 `OR` 对应');
sn();
s('这种设计称为**嵌入式查询语法**，条件本身就是 JSON 文档，与数据格式一致，学习成本低但灵活性高。');
sn();
s('### 3. 思维链');
sn();
codeBlock('', 'SQL 思维 → MongoDB 思维 转换链路\n\nSQL: INSERT INTO cart (id, user_id, sku_id, quantity) VALUES ("116-1", "116", "1", 2)\n  ↓\nMongoDB: db.cart.insertOne({ _id: "116-1", user_id: "116", sku_id: "1", quantity: 2 })\n  ↓\n思维转换: "插入一行" → "插入一个文档"\n\nSQL: SELECT * FROM cart WHERE user_id = "116" ORDER BY create_time DESC LIMIT 10\n  ↓\nMongoDB: db.cart.find({ user_id: "116" }).sort({ create_time: -1 }).limit(10)\n  ↓\n思维转换: "条件写在 WHERE 子句" → "条件写在 find() 参数中，排序/分页链式调用"\n\nSQL: UPDATE cart SET quantity = 3 WHERE id = "116-1"\n  ↓\nMongoDB: db.cart.updateOne({ _id: "116-1" }, { $set: { quantity: 3 } })\n  ↓\n思维转换: "SET 子句指定列" → "第二个参数用 $set 操作符指定字段"\n\nSQL: DELETE FROM cart WHERE user_id = "116"\n  ↓\nMongoDB: db.cart.deleteMany({ user_id: "116" })\n  ↓\n思维转换: "DELETE FROM" → "deleteMany + 条件参数"');
sn();
s('### 4. 详细设计与步骤分解');
sn();
s('**步骤1: 8 个核心操作映射表**');
sn();
table(
  ['编号', '操作类型', 'SQL 示例', 'MongoDB Shell 示例', '思维转换要点'],
  [
    ['1', '插入单条', 'INSERT INTO cart VALUES(...)', 'db.cart.insertOne({...})', '不需要建表，直接插入'],
    ['2', '插入多条', 'INSERT INTO cart VALUES(...),(...)', 'db.cart.insertMany([...])', '批量插入只需传入数组'],
    ['3', '查询全部', 'SELECT * FROM cart', 'db.cart.find()', 'find() 不加条件 = 全表'],
    ['4', '条件查询', 'SELECT * FROM cart WHERE user_id=?', 'db.cart.find({user_id: "116"})', '条件写在第一个参数'],
    ['5', '排序+分页', 'ORDER BY ... LIMIT ... OFFSET ...', '.sort({...}).skip(0).limit(10)', '链式调用，方法名更语义化'],
    ['6', '更新单条', 'UPDATE cart SET ... WHERE id=?', 'db.cart.updateOne({_id: "..."}, {$set: {...}})', '$set 只更新指定字段'],
    ['7', '更新多条', 'UPDATE cart SET ... WHERE ...', 'db.cart.updateMany({...}, {$set: {...}})', '批量更新，注意条件范围'],
    ['8', '删除', 'DELETE FROM cart WHERE ...', 'db.cart.deleteOne/deleteMany({...})', '明确区分单条/多条删除']
  ]
);
sn();
s('**步骤2: 每个操作配 SQL 对比 + 思维转换要点**');
sn();
s('**操作1: insertOne — 插入单条**');
sn();
codeBlock('sql', '-- SQL 思维: 必须先建表，再插入\nCREATE TABLE cart (\n  id VARCHAR(50) PRIMARY KEY,\n  user_id VARCHAR(50),\n  sku_id VARCHAR(50),\n  quantity INT\n);\nINSERT INTO cart (id, user_id, sku_id, quantity)\nVALUES ("116-1", "116", "1", 2);');
sn();
codeBlock('javascript', '// MongoDB 思维: 不需要建表，直接插入\ndb.cart.insertOne({\n  _id: "116-1",\n  user_id: "116",\n  sku_id: "1",\n  quantity: 2\n});\n// 返回: { acknowledged: true, insertedId: "116-1" }');
sn();
s('**思维转换要点**:');
s('- 不需要 `CREATE TABLE`，MongoDB 在第一次插入时自动创建集合');
s('- 字段不需要预定义类型，每个文档的字段可以不同');
s('- `_id` 不指定时自动生成 ObjectId');
sn();
s('**操作2: insertMany — 插入多条**');
sn();
codeBlock('javascript', 'db.cart.insertMany([\n  { _id: "116-1", user_id: "116", sku_id: "1", quantity: 2 },\n  { _id: "116-2", user_id: "116", sku_id: "2", quantity: 1 },\n  { _id: "117-1", user_id: "117", sku_id: "1", quantity: 1 }\n]);\n// 注意: 默认有序插入，中间某条失败则后续不插入\n// 设置 { ordered: false } 则无序插入，失败的不影响其他');
sn();
s('**操作3: find — 查询全部**');
sn();
codeBlock('javascript', '// SQL: SELECT * FROM cart\ndb.cart.find();\n// 等价于: db.cart.find({})\n\n// 格式化输出\ndb.cart.find().pretty();\n\n// 投影: 只查指定字段\n// SQL: SELECT sku_name, price, quantity FROM cart\ndb.cart.find({}, { sku_name: 1, price: 1, quantity: 1, _id: 0 });\n// 1 = 显示该字段, 0 = 隐藏该字段');
sn();
s('**操作4: find + 条件查询**');
sn();
codeBlock('javascript', '// SQL: SELECT * FROM cart WHERE user_id = "116"\ndb.cart.find({ user_id: "116" });\n\n// SQL: WHERE user_id = "116" AND price > 5000\ndb.cart.find({ user_id: "116", price: { $gt: 5000 } });\n\n// SQL: WHERE price >= 1000 AND price <= 5000\ndb.cart.find({ price: { $gte: 1000, $lte: 5000 } });\n\n// SQL: WHERE sku_name LIKE "%华为%"\ndb.cart.find({ sku_name: /华为/ });\n// 或: db.cart.find({ sku_name: { $regex: "华为" } });\n\n// SQL: WHERE price > 5000 OR quantity > 1\ndb.cart.find({\n  $or: [\n    { price: { $gt: 5000 } },\n    { quantity: { $gt: 1 } }\n  ]\n});');
sn();
s('**操作5: sort + skip + limit — 排序分页**');
sn();
codeBlock('javascript', '// SQL: SELECT * FROM cart WHERE user_id = "116"\n//      ORDER BY create_time DESC LIMIT 10 OFFSET 0\ndb.cart.find({ user_id: "116" })\n  .sort({ create_time: -1 })  // -1 降序, 1 升序\n  .skip(0)                    // 跳过前 N 条\n  .limit(10);                 // 取 N 条\n\n// 计数\n// SQL: SELECT COUNT(*) FROM cart WHERE user_id = "116"\ndb.cart.countDocuments({ user_id: "116" });\n\n// 去重\n// SQL: SELECT DISTINCT user_id FROM cart\ndb.cart.distinct("user_id");');
sn();
s('**操作6: updateOne — 更新单条**');
sn();
codeBlock('javascript', '// SQL: UPDATE cart SET quantity = 5 WHERE id = "116-1"\ndb.cart.updateOne(\n  { _id: "116-1" },          // 条件\n  { $set: { quantity: 5 } }   // 只更新 quantity 字段\n);\n\n// 原子增减\n// SQL: UPDATE cart SET quantity = quantity + 1 WHERE id = "116-1"\ndb.cart.updateOne(\n  { _id: "116-1" },\n  { $inc: { quantity: 1 } }   // 原子 +1\n);\n\n// 带条件的原子扣减（乐观锁）\ndb.cart.updateOne(\n  { _id: "116-1", quantity: { $gte: 1 } },  // 条件: 库存 >= 1\n  { $inc: { quantity: -1 } }                  // 扣减 1\n);\n// 如果 matchedCount = 0，说明库存不足');
sn();
s('**操作7: updateMany — 更新多条**');
sn();
codeBlock('javascript', '// SQL: UPDATE cart SET quantity = 0 WHERE user_id = "116"\ndb.cart.updateMany(\n  { user_id: "116" },\n  { $set: { quantity: 0 } }\n);\n\n// 所有商品价格上浮 10%\ndb.cart.updateMany(\n  {},\n  { $mul: { price: 1.1 } }\n);');
sn();
s('**操作8: deleteOne / deleteMany — 删除**');
sn();
codeBlock('javascript', '// SQL: DELETE FROM cart WHERE id = "116-1"\ndb.cart.deleteOne({ _id: "116-1" });\n\n// SQL: DELETE FROM cart WHERE user_id = "116"\ndb.cart.deleteMany({ user_id: "116" });\n\n// SQL: DELETE FROM cart WHERE id IN ("116-1", "116-2")\ndb.cart.deleteMany({ _id: { $in: ["116-1", "116-2"] } });\n\n// 清空集合\ndb.cart.deleteMany({});');
sn();
s('### 5. 具体实现');
sn();
detail('点击展开/收起代码');

codeBlock('java', `package com.mall.mongo.template;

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
}`);

detailEnd();
sn();
s('### 6. 测试验收标准');
sn();
table(
  ['编号', '验收项', '预期结果'],
  [
    ['T2-1', 'insertOne 插入单条', '成功插入文档，返回 insertedId'],
    ['T2-2', 'insertMany 插入多条', '所有文档插入成功'],
    ['T2-3', 'findAll 查询全部', '返回集合中所有文档'],
    ['T2-4', '条件查询', '按 userId/price 范围正确过滤'],
    ['T2-5', '排序分页', '按 create_time 降序，返回指定页数据'],
    ['T2-6', 'updateOne 更新单条', '只更新匹配的文档，返回 modifiedCount=1'],
    ['T2-7', 'updateMany 更新多条', '更新所有匹配文档'],
    ['T2-8', 'deleteOne/deleteMany', '正确删除指定文档']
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
}`);

detailEnd();
sn();
s('### 9. 冒烟测试');
sn();
detail('点击展开/收起冒烟测试脚本');

codeBlock('javascript', `// MongoShell 冒烟测试 — 8个核心操作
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
print("清理完成, 剩余: " + db.cart.countDocuments({ user_id: "smoke" }));`);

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
}`);

detailEnd();
sn();
s('### 11. 架构师点评与举一反三');
sn();
s('> **性能分析**:');
s('>');
s('> 8 个核心操作中，最容易出现性能问题的是 `insertMany` 和 `updateMany`。`insertMany` 默认有序插入，中间某条失败会导致后续全部失败。建议在批量导入数据时设置 `{ ordered: false }` 让 MongoDB 跳过失败项继续插入。`updateMany` 需要注意条件范围，如果条件没有索引配合，会触发全表扫描（COLLSCAN），在千万级数据上可能造成长时间的写锁。');
s('>');
s('> **生产环境优化建议**:');
s('>');
s('> 1. **批量操作优先**: 能用 `updateMany` 不用 `for` 循环，减少网络往返次数。');
s('> 2. **投影优化**: 查询时尽量指定需要返回的字段，减少网络传输量。');
s('> 3. **分页用游标**: 深分页（`skip` 大偏移量）性能差，用 `_id` 游标替代。');
s('> 4. **原子增减用 `$inc`**: 修改计数器值时，用 `$inc` 替代「先查后改」，避免并发问题。');
s('>');
s('> **举一反三**: 这套操作映射可以推广到任何 MongoDB 项目。理解 SQL 到 MongoDB 的思维转换后，再看其他 NoSQL 数据库（如 Redis、Cassandra）也会有类似的「从声明式到命令式」的认知升级。');
sn();
s('---');
sn();

console.log('Exercise 2 done, size:', fs.statSync(p).size);