# MongoDB 实战全指南 — 从 SQL 思维到文档思维

> **文档定位**: 从项目实战出发，打通 MongoDB 的认知思维链  
> **项目背景**: mall-micro-cloud 购物车服务使用 MongoDB 存储购物车数据  
> **核心目标**: 知其然更知其所以然 — 融会贯通，举一反三  
> **文档版本**: v1.0 | **最后更新**: 2026-07-25

---

## 目录

- [引子：为什么购物车项目选了 MongoDB？](#引子为什么购物车项目选了-mongodb)
- [第一部分：MongoDB 核心认知 — 破除 SQL 思维定势](#第一部分mongodb-核心认知--破除-sql-思维定势)
- [第二部分：SQL 到 MongoDB 的思维映射](#第二部分sql-到-mongodb-的思维映射)
- [第三部分：MongoShell 实战 — 从 SQL 思维到文档思维](#第三部分mongoshell-实战--从-sql-思维到文档思维)
- [第四部分：Spring Data MongoDB — MongoTemplate 全面 API 实战](#第四部分spring-data-mongodb--mongotemplate-全面-api-实战)
- [第五部分：购物车服务代码深度解构 — 从模式到最佳实践](#第五部分购物车服务代码深度解构--从模式到最佳实践)
- [第六部分：MongoDB 聚合管道 — 数据分析利器](#第六部分mongodb-聚合管道--数据分析利器)
- [第七部分：索引与性能优化 — 从"能跑"到"能抗"](#第七部分索引与性能优化--从能跑到能抗)
- [第八部分：面试题与认知检验](#第八部分面试题与认知检验)
- [第九部分：举一反三 — 从购物车到更多场景](#第九部分举一反三--从购物车到更多场景)
- [附录：完整参考与踩坑记录](#附录完整参考与踩坑记录)

---

## 引子：为什么购物车项目选了 MongoDB？

### 一个"灵魂拷问"

```
面试官问：你们的购物车服务为什么用 MongoDB 而不是 MySQL？

"标准答案"：
  - MongoDB 是文档型数据库，适合存储非结构化数据
  - MongoDB 高并发性能好
  - MongoDB 容易水平扩展

但面试官真正想听的是：
  - 你做过技术选型对比吗？
  - 你了解 MongoDB 的适用场景和限制吗？
  - 你的选择是基于业务场景还是技术跟风？
```

### 真正的答案：从业务场景出发

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                    购物车数据特性 → 技术选型推演                              │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  购物车数据长什么样？                                                        │
│  ┌───────────────────────────────────────────────────────────────────────┐  │
│  │ {                                                                     │  │
│  │   userId: "116",          // 用户ID                                    │  │
│  │   skuId: "1",             // 商品ID                                    │  │
│  │   skuName: "华为Mate60",  // 商品名称                                   │  │
│  │   price: 6999,            // 价格                                      │  │
│  │   quantity: 2,            // 数量                                      │  │
│  │   image: "https://..."    // 图片                                      │  │
│  │ }                                                                       │  │
│  └───────────────────────────────────────────────────────────────────────┘  │
│                                                                             │
│  购物车的业务特性：                                                          │
│  │                                                                         │
│  ├─ 数据结构: 业务字段可能变化（比如未来要加"促销活动标签"）                    │
│  │   → MongoDB 无 Schema 约束，随意加字段，无需 ALTER TABLE                │
│  │                                                                         │
│  ├─ 读写频率: 用户每次浏览商品都可能操作购物车，读写比高                       │
│  │   → MongoDB 内存映射引擎，读操作极快                                    │
│  │                                                                         │
│  ├─ 关联查询: 购物车只需要查自己的数据，不需要 JOIN 其他表                     │
│  │   → MongoDB 不支持 JOIN，但这里也不需要 JOIN                            │
│  │                                                                         │
│  ├─ 事务要求: 购物车加商品失败了，大不了重新点一次                           │
│  │   → MongoDB 4.0+ 支持事务，但购物车场景不需要事务                        │
│  │                                                                         │
│  └─ 数据量: 用户购物车数据随用户增长而增长                                   │
│      → MongoDB 原生支持分片，水平扩展容易                                   │
│                                                                             │
│  MySQL 的劣势:                                                              │
│  ├─ 加字段需要 ALTER TABLE，锁表风险                                        │
│  ├─ 高并发写入有行锁竞争                                                    │
│  └─ 分库分表需要中间件（如 ShardingSphere）                                  │
│                                                                             │
│  结论: 购物车数据特性完美匹配 MongoDB 的优势场景                                │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

### 认知起点：这不是"MongoDB 好"，而是"MongoDB 适合"

> **技术选型的最高境界**: 不是找一个"最好的技术"，而是找一个"最适合当前业务场景的技术"。
>
> 下次面试官问"为什么选 MongoDB"，不要背八股文，而是从**业务场景分析**开始推导。

---

## 第一部分：MongoDB 核心认知 — 破除 SQL 思维定势

### 1.1 SQL vs NoSQL 思维模式

**SQL 思维**: 先定义表结构（Schema），再往里填数据
```
┌───────────────────────┐
│  CREATE TABLE user(   │  ← 先建表
│    id INT PRIMARY KEY,│
│    name VARCHAR(50),  │
│    age INT            │
│  )                    │
│                       │
│  INSERT INTO user      │  ← 再插入
│  VALUES(1, '张三', 20)│
└───────────────────────┘
```

**MongoDB 思维**: 直接往里扔数据，结构随时可变
```
┌───────────────────────┐
│  db.user.insert({     │  ← 直接插入，不需要建表
│    _id: 1,            │
│    name: "张三",      │
│    age: 20            │
│  })                   │
│                       │
│  db.user.insert({     │  ← 下次可以插不同字段
│    _id: 2,            │
│    name: "李四",      │
│    age: 25,           │
│    phone: "138xxx"    │  ← 新字段，不需要 ALTER TABLE
│  })                   │
└───────────────────────┘
```

### 1.2 核心概念映射

| SQL 概念 | MongoDB 概念 | 本质区别 |
|----------|-------------|---------|
| 数据库 (Database) | 数据库 (Database) | 概念相同 |
| 表 (Table) | 集合 (Collection) | **表有固定结构，集合无固定结构** |
| 行 (Row) | 文档 (Document) | **行是扁平结构，文档是 JSON 树形结构** |
| 列 (Column) | 字段 (Field) | **列需要预定义，字段随时可加** |
| 主键 (Primary Key) | _id | **MySQL 可自增，MongoDB 默认 ObjectId** |
| 索引 (Index) | 索引 (Index) | 概念相同，但 MongoDB 支持更多类型 |
| 表关联 (JOIN) | 聚合管道 ($lookup) | **JOIN 实时关联，$lookup 是管道中的一步** |
| 事务 (Transaction) | 事务 (Transaction) | **MongoDB 4.0+ 支持多文档事务** |

### 1.3 文档模型 — MongoDB 最核心的设计哲学

**文档（Document）** 是 MongoDB 的核心，它是一个 JSON 风格的键值对结构。

```
一个文档 ≠ 一行数据
一个文档 = 一个完整的业务对象

SQL 思维（三张表）:
  order(id, user_id, total)            ← 主表
  order_item(id, order_id, sku_name)   ← 明细表
  shipping(id, order_id, address)      ← 物流表

MongoDB 思维（一个文档）:
  {
    _id: "1001",
    user: { id: 116, name: "张三" },    ← 内嵌对象
    total: 500,
    items: [                             ← 内嵌数组
      { skuName: "商品A", price: 100, quantity: 2 },
      { skuName: "商品B", price: 300, quantity: 1 }
    ],
    shipping: {                          ← 内嵌对象
      address: "北京朝阳区",
      status: "已发货"
    }
  }
```

**关键认知**: 在 MongoDB 中，一个文档就代表一个完整的业务聚合，不需要拆分到多张表。

### 1.4 为什么购物车项目用了"扁平文档"而不是"嵌套文档"？

```java
// 购物车实体 — 扁平结构
@Document(collection = "cart")
public class Cart {
    @Id
    private String id;           // 组合主键: userId-skuId
    @Field("user_id")
    private String userId;
    @Field("sku_name")
    private String skuName;
    private Double price;
    private String image;
    @Field("sku_id")
    private String skuId;
    private Integer quantity;
    @Field("create_time")
    private LocalDateTime createTime;
}
```

**思考**: 为什么不把购物车设计成"一个用户对应一个文档，里面嵌套所有商品"？

```
用户A的购物车 — 嵌套设计:
{
  _id: "cart_116",
  userId: "116",
  items: [
    { skuId: 1, skuName: "商品A", price: 100, quantity: 2 },
    { skuId: 2, skuName: "商品B", price: 200, quantity: 1 }
  ]
}

用户A的购物车 — 扁平设计（当前项目）:
// 集合中存多个文档
{ _id: "116-1", userId: "116", skuId: "1", quantity: 2 }
{ _id: "116-2", userId: "116", skuId: "2", quantity: 1 }
```

**为什么选扁平？**

| 对比维度 | 嵌套设计 (1个文档) | 扁平设计 (N个文档) |
|---------|------------------|------------------|
| **修改单个商品数量** | 需要 `$set: {"items.$.quantity": 3}`，定位到数组元素 | 直接 `findById + save`，简单直接 |
| **删除单个商品** | 需要 `$pull: {items: {skuId: 1}}`，从数组中移除 | 直接 `remove({_id: "116-1"})` |
| **并发操作** | 整个文档加锁，两个商品同时修改会冲突 | 不同文档独立操作，没有锁冲突 |
| **查询单个商品** | 查整个文档再在内存中过滤 | 直接查 `{_id: "116-1"}` |
| **数据增长** | 文档大小持续增长，可能超过 16MB 限制 | 每个文档独立，无大小限制问题 |

**结论**: 扁平设计在"频繁修改子项"的场景下更优。购物车是典型的"高频修改"场景（加、删、改数量），所以扁平设计更合适。

---

## 第二部分：SQL 到 MongoDB 的思维映射

### 2.1 CRUD 操作映射表

| 操作类型 | SQL | MongoDB Shell | Spring MongoTemplate |
|---------|-----|---------------|---------------------|
| **插入单条** | `INSERT INTO cart VALUES(...)` | `db.cart.insertOne({...})` | `mongoTemplate.insert(obj)` |
| **插入多条** | `INSERT INTO cart VALUES(...),(...)` | `db.cart.insertMany([...])` | `mongoTemplate.insertAll(list)` |
| **查询全部** | `SELECT * FROM cart` | `db.cart.find()` | `mongoTemplate.findAll(Cart.class)` |
| **按ID查询** | `SELECT * FROM cart WHERE id = ?` | `db.cart.find({_id: "116-1"})` | `mongoTemplate.findById(id, Cart.class)` |
| **条件查询** | `SELECT * FROM cart WHERE user_id = ?` | `db.cart.find({user_id: "116"})` | `Query.query(Criteria.where("user_id").is("116"))` |
| **模糊查询** | `WHERE sku_name LIKE '%手机%'` | `{sku_name: /手机/}` | `Criteria.where("sku_name").regex("手机")` |
| **范围查询** | `WHERE price > 100 AND price < 500` | `{price: {$gt: 100, $lt: 500}}` | `Criteria.where("price").gt(100).lt(500)` |
| **排序** | `ORDER BY create_time DESC` | `.sort({create_time: -1})` | `Sort.by(Sort.Direction.DESC, "createTime")` |
| **分页** | `LIMIT 10 OFFSET 0` | `.skip(0).limit(10)` | `query.skip(0).limit(10)` |
| **更新单条** | `UPDATE cart SET ... WHERE id = ?` | `db.cart.updateOne({_id: "..."}, {$set: {...}})` | `mongoTemplate.save(obj)` — 有则更新，无则插入 |
| **删除单条** | `DELETE FROM cart WHERE id = ?` | `db.cart.deleteOne({_id: "..."})` | `mongoTemplate.remove(query, Cart.class)` |
| **删除多条** | `DELETE FROM cart WHERE id IN (...)` | `db.cart.deleteMany({_id: {$in: [...]}})` | `mongoTemplate.remove(query, Cart.class)` |
| **计数** | `SELECT COUNT(*) FROM cart` | `db.cart.countDocuments({...})` | `mongoTemplate.count(query, Cart.class)` |
| **聚合** | `SELECT user_id, SUM(quantity) FROM cart GROUP BY user_id` | `db.cart.aggregate([...])` | `mongoTemplate.aggregate(aggregation, Cart.class, DTO.class)` |

### 2.2 条件查询对比

```
SQL 条件                     MongoDB 查询条件
─────────────────────────    ─────────────────────────
WHERE id = "116-1"           {_id: "116-1"}
WHERE user_id = "116"        {user_id: "116"}
WHERE user_id != "116"       {user_id: {$ne: "116"}}
WHERE price > 100            {price: {$gt: 100}}
WHERE price >= 100           {price: {$gte: 100}}
WHERE price < 500            {price: {$lt: 500}}
WHERE price <= 500           {price: {$lte: 500}}
WHERE price > 100 AND < 500  {price: {$gt: 100, $lt: 500}}
WHERE price = 100 OR price = 200  {$or: [{price: 100}, {price: 200}]}
WHERE sku_name LIKE '%手机%'    {sku_name: /手机/}
WHERE id IN ('116-1','116-2')   {_id: {$in: ['116-1','116-2']}}
WHERE id NOT IN ('116-1')      {_id: {$nin: ['116-1']}}
WHERE quantity IS NULL         {quantity: null}
WHERE quantity IS NOT NULL     {quantity: {$ne: null}}
```

### 2.3 更新操作深度对比

**SQL 更新思维**:
```sql
UPDATE cart SET quantity = 3 WHERE id = '116-1'
```

**MongoDB 更新思维**:
```javascript
// 三种不同的更新方式，适用于不同场景

// 方式1: 全量替换 (save) — 当前项目使用
// 将整个文档替换为新文档
db.cart.save({_id: "116-1", userId: "116", quantity: 3, ...})
// 优点: 简单直接，适合更新整个对象
// 缺点: 需要先查询再更新，两次操作

// 方式2: 原子更新 ($set)
db.cart.updateOne(
  {_id: "116-1"},
  {$set: {quantity: 3}}  // 只更新指定字段，不涉及其他字段
)
// 优点: 一次操作，原子性，不需要先查询
// 缺点: 需要知道字段名

// 方式3: 原子增减 ($inc)
db.cart.updateOne(
  {_id: "116-1"},
  {$inc: {quantity: 1}}  // 数量直接 +1，原子操作
)
// 优点: 适合计数器场景，无需先查询再计算
// 缺点: 只能做数值增减
```

**实战分析**: 当前购物车项目使用 `save()` 方式，意味着每次更新都需要**先查询再保存**。如果要优化，`$set` 和 `$inc` 方式更高效。

---

## 第三部分：MongoShell 实战 — 从 SQL 思维到文档思维

### 3.1 准备工作：连接到 MongoDB

```bash
# 连接到 MongoDB 服务
mongosh --host localhost --port 27017

# 查看所有数据库
show dbs

# 切换/创建数据库（mall 数据库）
use mall

# 查看所有集合
show collections
```

### 3.2 插入操作练习

**练习 1: 插入购物车数据**

```javascript
// SQL: INSERT INTO cart (id, user_id, sku_id, sku_name, price, quantity) 
// VALUES ('116-1', '116', '1', '华为Mate60', 6999, 2)

// MongoDB: 插入单条文档
db.cart.insertOne({
  _id: "116-1",
  user_id: "116",
  sku_id: "1",
  sku_name: "华为Mate60",
  price: 6999,
  image: "https://example.com/huawei.jpg",
  quantity: 2,
  create_time: new Date()
})

// 验证: 查询看看
db.cart.findOne({_id: "116-1"})
```

**认知要点**:
- `insertOne()` 返回 `{ acknowledged: true, insertedId: "116-1" }`
- 如果不指定 `_id`，MongoDB 自动生成 `ObjectId`（12字节，包含时间戳+机器ID+进程ID+自增）
- `insertOne()` 如果遇到重复的 `_id`，会抛出 `DuplicateKeyError`

**练习 2: 批量插入购物车数据**

```sql
-- SQL:
-- INSERT INTO cart VALUES 
-- ('116-1', '116', '1', '华为Mate60', 6999, 2),
-- ('116-2', '116', '2', '苹果15', 8999, 1),
-- ('117-1', '117', '1', '华为Mate60', 6999, 1)
```

```javascript
// MongoDB:
db.cart.insertMany([
  { _id: "116-1", user_id: "116", sku_id: "1", sku_name: "华为Mate60", price: 6999, quantity: 2, create_time: new Date() },
  { _id: "116-2", user_id: "116", sku_id: "2", sku_name: "苹果15", price: 8999, quantity: 1, create_time: new Date() },
  { _id: "117-1", user_id: "117", sku_id: "1", sku_name: "华为Mate60", price: 6999, quantity: 1, create_time: new Date() }
])
```

**认知要点**:
- `insertMany()` 默认是**有序插入**，中间某条失败则后续不插入
- 设置 `{ordered: false}` 则无序插入，失败的不影响其他

### 3.3 查询操作练习

**练习 3: 基本查询**

```javascript
// SQL: SELECT * FROM cart
db.cart.find()

// JSON 格式输出（更易读）
db.cart.find().pretty()

// SQL: SELECT * FROM cart WHERE user_id = '116'
db.cart.find({user_id: "116"})

// SQL: SELECT sku_name, price, quantity FROM cart
db.cart.find({}, {sku_name: 1, price: 1, quantity: 1, _id: 0})
// 解释: 第二个参数是投影（projection）
// 1 = 显示该字段, 0 = 不显示该字段
// 默认 _id 总是显示，需要显式设为 0 才隐藏
```

**练习 4: 条件查询组合**

```javascript
// SQL: SELECT * FROM cart WHERE user_id = '116' AND price > 5000
db.cart.find({
  user_id: "116",
  price: {$gt: 5000}
})

// SQL: SELECT * FROM cart WHERE price >= 1000 AND price <= 5000
db.cart.find({
  price: {$gte: 1000, $lte: 5000}
})

// SQL: SELECT * FROM cart WHERE sku_name LIKE '%华为%'
db.cart.find({
  sku_name: /华为/   // 正则匹配，相当于 SQL 的 LIKE
  // 也可用: {$regex: "华为"}
})

// SQL: SELECT * FROM cart WHERE price > 5000 OR quantity > 1
db.cart.find({
  $or: [
    {price: {$gt: 5000}},
    {quantity: {$gt: 1}}
  ]
})
```

**认知要点**:
- MongoDB 的查询条件使用**内嵌对象**表示，`$gt`、`$lt` 等操作符放在字段值的位置
- `$or` 是一个数组，数组中的每个元素是一个完整条件
- 多个条件之间是 AND 关系（同时满足）

**练习 5: 排序、分页、计数**

```javascript
// SQL: SELECT * FROM cart WHERE user_id = '116' ORDER BY create_time DESC
db.cart.find({user_id: "116"}).sort({create_time: -1})
// 1 = 升序, -1 = 降序

// SQL: SELECT * FROM cart ORDER BY create_time DESC LIMIT 10 OFFSET 0
db.cart.find()
  .sort({create_time: -1})
  .skip(0)     // 跳过前 N 条
  .limit(10)   // 取 N 条

// SQL: SELECT COUNT(*) FROM cart WHERE user_id = '116'
db.cart.countDocuments({user_id: "116"})

// SQL: SELECT COUNT(DISTINCT user_id) FROM cart
db.cart.distinct("user_id")
```

**认知要点**:
- MongoDB 的排序、分页是在 `find()` 结果上链式调用
- `skip()` + `limit()` 组合实现分页
- `countDocuments()` 支持条件计数
- `distinct()` 用于去重统计

### 3.4 更新操作练习

**练习 6: 各种更新操作**

```javascript
// 方式1: save() — 全量替换（有则更新，无则插入）
db.cart.save({
  _id: "116-1",
  user_id: "116",
  quantity: 5,    // 把数量从 2 改成 5
  // 注意：save 会用新文档完全替换旧文档
  // 如果只传 _id + quantity，其他字段会丢失！
})

// 方式2: updateOne() + $set — 更新指定字段
db.cart.updateOne(
  {_id: "116-1"},          // 条件
  {$set: {quantity: 5}}    // 只更新 quantity 字段，其他字段不变
)

// 方式3: updateOne() + $inc — 原子增减
db.cart.updateOne(
  {_id: "116-1"},
  {$inc: {quantity: 1}}    // quantity 在原来基础上 +1
)

// 方式4: updateOne() + $inc — 扣减（原子操作，避免超卖！）
db.cart.updateOne(
  {_id: "116-1", quantity: {$gte: 1}},  // 条件：确保库存 >= 1
  {$inc: {quantity: -1}}                // 扣减 1
)
// 如果影响行数 = 0，说明库存不足或文档不存在
```

**认知要点**:
- `save()` 是全量替换，**必须携带完整字段**，否则字段丢失！
- `$set` 只更新指定字段，**推荐方式**
- `$inc` 原子增减，适合**计数器、库存扣减**等场景
- `updateOne()` 的第二个参数可以带条件，实现**乐观锁**

**练习 7: 批量更新**

```javascript
// SQL: UPDATE cart SET quantity = 0 WHERE user_id = '116'
db.cart.updateMany(
  {user_id: "116"},
  {$set: {quantity: 0}}
)

// 更新所有购物车商品价格上浮 10%
db.cart.updateMany(
  {},
  {$mul: {price: 1.1}}    // $mul = 乘法操作
)
```

### 3.5 删除操作练习

**练习 8: 删除操作**

```javascript
// SQL: DELETE FROM cart WHERE _id = '116-1'
db.cart.deleteOne({_id: "116-1"})

// SQL: DELETE FROM cart WHERE user_id = '116'
db.cart.deleteMany({user_id: "116"})

// SQL: DELETE FROM cart WHERE _id IN ('116-1', '116-2')
db.cart.deleteMany({_id: {$in: ["116-1", "116-2"]}})

// 清空购物车集合
db.cart.deleteMany({})
```

---

## 第四部分：Spring Data MongoDB — MongoTemplate 全面 API 实战

### 4.1 MongoTemplate 的核心 API 概览

```
MongoTemplate 核心 API 家族
  │
  ├── 存储操作
  │   ├── save(obj)              → 保存/更新（有则更新，无则插入）
  │   ├── insert(obj)            → 插入（已存在则抛异常）
  │   ├── insertAll(list)        → 批量插入
  │   └── save(obj, collection)  → 指定集合名保存
  │
  ├── 查询操作
  │   ├── findById(id, T.class)            → 按 ID 查询
  │   ├── findOne(query, T.class)          → 查单条
  │   ├── find(query, T.class)             → 查多条
  │   ├── findAll(T.class)                 → 查全部
  │   ├── find(query, T.class, collection) → 指定集合
  │   └── findDistinct(...)                → 去重查询
  │
  ├── 聚合操作
  │   ├── count(query, T.class)       → 计数
  │   ├── aggregate(pipeline, ...)    → 聚合管道
  │   └── mapReduce(...)              → MapReduce（已弃用，推荐聚合管道）
  │
  └── 删除操作
      ├── remove(query, T.class)     → 删除匹配的文档
      └── findAndRemove(query, ...)  → 先查后删，并返回删除的文档
```

### 4.2 查询条件构建 — Criteria 全面解析

**Criteria 核心方法**:

```java
// ============ 等值匹配 ============
Criteria.where("user_id").is("116")              // 等于
Criteria.where("user_id").ne("116")              // 不等于

// ============ 范围匹配 ============
Criteria.where("price").gt(100)                  // 大于 (>)
Criteria.where("price").gte(100)                 // 大于等于 (>=)
Criteria.where("price").lt(500)                  // 小于 (<)
Criteria.where("price").lte(500)                 // 小于等于 (<=)
Criteria.where("price").gt(100).lt(500)          // 区间 (100 < price < 500)

// ============ 集合匹配 ============
Criteria.where("_id").in("116-1", "116-2")       // IN
Criteria.where("_id").nin("116-1")               // NOT IN

// ============ 模糊匹配 ============
Criteria.where("sku_name").regex("华为")          // LIKE '%华为%'
Criteria.where("sku_name").regex("^华为")         // LIKE '华为%'
Criteria.where("sku_name").regex("华为", "i")    // 忽略大小写

// ============ 空值判断 ============
Criteria.where("quantity").is(null)              // IS NULL
Criteria.where("quantity").ne(null)              // IS NOT NULL
Criteria.where("quantity").exists(true)          // 字段存在
Criteria.where("quantity").exists(false)         // 字段不存在

// ============ 逻辑组合 ============
new Criteria().andOperator(                      // AND
    Criteria.where("price").gt(100),
    Criteria.where("price").lt(500)
)
new Criteria().orOperator(                       // OR
    Criteria.where("price").gt(5000),
    Criteria.where("quantity").gt(1)
)
```

### 4.3 Query 构建 — 从简单到复杂

**查询构建模式**:

```java
// ============ 模式1: 简单查询 ============
Query query = Query.query(
    Criteria.where("user_id").is("116")
);
List<Cart> list = mongoTemplate.find(query, Cart.class);

// ============ 模式2: 组合条件 + 排序 ============
Query query = Query.query(
    Criteria.where("user_id").is("116")
        .and("price").gt(1000)
).with(Sort.by(Sort.Direction.DESC, "createTime"));

// ============ 模式3: 分页查询 ============
Query query = Query.query(Criteria.where("user_id").is("116"))
    .skip(0)           // 跳过前 N 条
    .limit(10)         // 取 N 条
    .with(Sort.by(Sort.Direction.DESC, "createTime"));

// ============ 模式4: 字段投影（只查需要的字段） ============
Query query = Query.query(Criteria.where("user_id").is("116"));
query.fields()
    .include("sku_name")    // 只返回这些字段
    .include("price")
    .include("quantity")
    .exclude("_id");        // 排除 _id

// ============ 模式5: OR 条件 ============
Query query = Query.query(
    new Criteria().orOperator(
        Criteria.where("price").gt(5000),
        Criteria.where("quantity").gt(1)
    )
);
```

### 4.4 更新操作 — Update 全面解析

**Update 核心方法**:

```java
// ============ 更新指定字段 ($set) — 最常用 ============
Query query = Query.query(Criteria.where("_id").is("116-1"));
Update update = Update.update("quantity", 5);  // 只更新 quantity
// 或
Update update = new Update();
update.set("quantity", 5);      // 设置字段
update.set("price", 6999);      // 可以链式调用

mongoTemplate.updateFirst(query, update, Cart.class);
// updateFirst: 更新匹配的第一条
// updateMulti: 更新匹配的所有条

// ============ 原子增减 ($inc) ============
Query query = Query.query(Criteria.where("_id").is("116-1"));
Update update = new Update().inc("quantity", 1);  // quantity + 1
// inc("quantity", -1) 就是扣减

mongoTemplate.updateFirst(query, update, Cart.class);

// ============ 数组操作 ($push / $pull) ============
// 适用于嵌套数组场景（当前项目没用到，但很常用）
Update update = new Update()
    .push("items", newItem)       // 数组末尾添加元素
    .pull("items", removeItem)    // 从数组中移除元素
    .addToSet("tags", "促销");     // 集合添加（不重复）

// ============ upsert: 不存在则插入 ============
mongoTemplate.upsert(query, update, Cart.class);
// 如果查询条件匹配到文档 → 更新
// 如果查询条件没有匹配到文档 → 插入新文档
```

### 4.5 完整 CRUD 代码模板

```java
@Service
public class CartServiceCompleteDemo {

    @Autowired
    private MongoTemplate mongoTemplate;

    // ==================== Create ====================

    /** 插入单条 */
    public void insert(Cart cart) {
        mongoTemplate.insert(cart);
        // 注意: insert 要求 _id 不能重复，否则抛 DuplicateKeyException
    }

    /** 批量插入 */
    public void insertAll(List<Cart> carts) {
        mongoTemplate.insertAll(carts);
        // 注意: insertAll 内部是逐条 insert，某条失败会抛异常
    }

    /** 保存（有则更新，无则插入） */
    public void save(Cart cart) {
        mongoTemplate.save(cart);
        // save 是 upsert 语义: 根据 _id 判断是否已存在
    }

    // ==================== Read ====================

    /** 按 ID 查询 */
    public Cart findById(String id) {
        return mongoTemplate.findById(id, Cart.class);
    }

    /** 按条件查询单条 */
    public Cart findOne(String userId) {
        Query query = Query.query(Criteria.where("user_id").is(userId));
        return mongoTemplate.findOne(query, Cart.class);
    }

    /** 按条件查询多条 */
    public List<Cart> findByUserId(String userId) {
        Query query = Query.query(Criteria.where("user_id").is(userId));
        return mongoTemplate.find(query, Cart.class);
    }

    /** 查询全部 */
    public List<Cart> findAll() {
        return mongoTemplate.findAll(Cart.class);
    }

    /** 分页 + 条件 + 排序 */
    public Page<Cart> page(int pageNum, int pageSize, String userId) {
        // 1. 构建条件
        Criteria criteria = new Criteria();
        if (userId != null) {
            criteria.and("user_id").is(userId);
        }

        // 2. 先 count（分页必须先 count）
        long total = mongoTemplate.count(Query.query(criteria), Cart.class);

        // 3. 执行分页查询
        Query query = Query.query(criteria)
                .skip((long) (pageNum - 1) * pageSize)
                .limit(pageSize)
                .with(Sort.by(Sort.Direction.DESC, "createTime"));

        List<Cart> list = mongoTemplate.find(query, Cart.class);

        // 4. 封装分页结果
        Page<Cart> page = new Page<>(pageNum, pageSize, total);
        page.setRecords(list);
        return page;
    }

    // ==================== Update ====================

    /** 更新指定字段（推荐） */
    public long updateQuantity(String id, int quantity) {
        Query query = Query.query(Criteria.where("_id").is(id));
        Update update = Update.update("quantity", quantity);
        // updateFirst: 更新第一条匹配的
        // 返回值: 被修改的文档数
        return mongoTemplate.updateFirst(query, update, Cart.class).getModifiedCount();
    }

    /** 原子增减 */
    public long incQuantity(String id, int delta) {
        Query query = Query.query(Criteria.where("_id").is(id));
        Update update = new Update().inc("quantity", delta);
        return mongoTemplate.updateFirst(query, update, Cart.class).getModifiedCount();
    }

    /** 批量更新 */
    public long updateAllByUserId(String userId, int newQuantity) {
        Query query = Query.query(Criteria.where("user_id").is(userId));
        Update update = Update.update("quantity", newQuantity);
        // updateMulti: 更新所有匹配的
        return mongoTemplate.updateMulti(query, update, Cart.class).getModifiedCount();
    }

    /** 不存在则插入（upsert） */
    public void upsert(String id, Cart cart) {
        Query query = Query.query(Criteria.where("_id").is(id));
        Update update = new Update()
                .set("user_id", cart.getUserId())
                .set("quantity", cart.getQuantity());
        // upsert: 匹配到就更新，匹配不到就插入
        mongoTemplate.upsert(query, update, Cart.class);
    }

    // ==================== Delete ====================

    /** 删除单条 */
    public long removeById(String id) {
        Query query = Query.query(Criteria.where("_id").is(id));
        return mongoTemplate.remove(query, Cart.class).getDeletedCount();
    }

    /** 批量删除 */
    public long removeByIds(List<String> ids) {
        Query query = Query.query(Criteria.where("_id").in(ids));
        return mongoTemplate.remove(query, Cart.class).getDeletedCount();
    }

    /** 先查后删（返回删除的文档） */
    public Cart findAndRemove(String id) {
        Query query = Query.query(Criteria.where("_id").is(id));
        return mongoTemplate.findAndRemove(query, Cart.class);
        // 这个操作是原子的: 先查，查到就删，返回删除的文档
    }
}
```

### 4.6 MongoTemplate vs MongoRepository 选型

| 对比维度 | MongoTemplate | MongoRepository |
|---------|--------------|----------------|
| **编程风格** | 手写查询条件 | 接口方法名解析 |
| **灵活性** | 极高，任意复杂查询 | 受限于方法名约定 |
| **代码量** | 需要写实现 | 接口定义即可 |
| **动态查询** | 原生支持 Criteria 动态拼接 | 需要用 `@Query` 注解或 `Specification` |
| **聚合管道** | 原生支持 | 不直接支持 |
| **批量操作** | 支持 | 有限支持 |
| **学习曲线** | 需要理解 MongoDB 查询语法 | 类似 JPA，上手快 |

**选型建议**:
- **简单 CRUD** → MongoRepository（省代码）
- **复杂查询/聚合/动态条件** → MongoTemplate（灵活）
- **混合使用** → 两者可以共存，Repository 查简单场景，Template 查复杂场景

**当前项目选择 MongoTemplate 的原因**:
- 购物车查询需要动态条件拼接（用户ID、商品名、价格区间）
- 需要分页 + 排序组合
- 需要批量删除操作
- 后续可能需要聚合统计

---

## 第五部分：购物车服务代码深度解构 — 从模式到最佳实践

### 5.1 实体映射 — @Document 注解详解

```java
@Document(collection = "cart")  // ← 映射到 MongoDB 的 cart 集合
public class Cart {
    
    @Id                           // ← 映射 MongoDB 的 _id 字段
    private String id;             // 类型: String → 存为字符串
    
    @Field("user_id")             // ← 自定义字段名（下划线风格）
    private String userId;         // 类型: String → 存为字符串
    
    @Field("sku_name")
    private String skuName;
    
    private Double price;           // 类型: Double → 存为 double
    
    @Field("sku_id")
    private String skuId;
    
    private Integer quantity;       // 类型: Integer → 存为 int
    
    @Field("create_time")
    private LocalDateTime createTime;  // 类型: LocalDateTime → 存为 Date
}
```

**字段映射规则**:

| Java 类型 | MongoDB 类型 | 说明 |
|-----------|-------------|------|
| `String` | `String` | 字符串直接映射 |
| `int/Integer` | `int` / `NumberInt` | 32位整数 |
| `long/Long` | `long` / `NumberLong` | 64位整数 |
| `double/Double` | `double` | 双精度浮点 |
| `BigDecimal` | `String` | 默认存为字符串，避免精度丢失 |
| `Date/LocalDateTime` | `Date`（ISODate） | 日期类型 |
| `boolean/Boolean` | `boolean` | 布尔类型 |
| `List<T>` | `Array` | 数组 |
| `Map<K,V>` | `Object` | 内嵌文档 |
| 自定义对象 | `Object` | 内嵌文档 |

**@Field 注解的两种用法**:

```java
// 用法1: 指定字段名（下划线风格）
@Field("user_id")
private String userId;

// 用法2: 设置排序权重（用于文本搜索）
@Field(value = "description", order = 2)
private String description;
```

### 5.2 添加购物车 — 代码深度解读

```java
@Override
public void addToCart(CartCreateDTO cartCreateDTO) {
    // ====== Step 1: DTO → Entity 转换 ======
    Cart cart = new Cart();
    // 主键策略: 用 userId + "-" + skuId 作为组合主键
    cart.setId(cartCreateDTO.getUserId() + "-" + cartCreateDTO.getSkuId());
    cart.setUserId(cartCreateDTO.getUserId());
    cart.setSkuId(cartCreateDTO.getSkuId());
    cart.setSkuName(cartCreateDTO.getSkuName());
    cart.setPrice(cartCreateDTO.getPrice());
    cart.setImage(cartCreateDTO.getImage());
    cart.setCreateTime(LocalDateTime.now());
    
    // 空值保护: 数量默认 1
    cart.setQuantity(cartCreateDTO.getQuantity() == null ? 1 : cartCreateDTO.getQuantity());

    // ====== Step 2: 查重 + 数量累加 ======
    Cart old = mongoTemplate.findById(cart.getId(), Cart.class);
    if (old != null) {
        // 历史数据兼容: 旧数据 quantity 可能为 null
        int oldQty = old.getQuantity() == null ? 0 : old.getQuantity();
        cart.setQuantity(oldQty + cart.getQuantity());
    }

    // ====== Step 3: 保存 ======
    mongoTemplate.save(cart);
    // save 的 upsert 语义: _id 已存在 → 更新，不存在 → 插入
}
```

**思维链分析**:

```
问题: 用户点击"加入购物车"，如果购物车已有该商品，应该怎么做？
  │
  ├─ 方案A: 覆盖 — 直接用新数量替代旧数量
  │   缺点: 用户可能想"再加一个"，而不是"改成N个"
  │
  ├─ 方案B: 累加 — 新数量 + 旧数量 = 最终数量（当前项目的方式）
  │   优点: 符合用户直觉，"再加一件"就是数量+1
  │   注意: 需要处理旧数据为空的情况（NPE）
  │
  └─ 方案C: 提示用户 — 前端弹窗问用户"已有该商品，是否累加？"
      优点: 最灵活，不给用户惊喜
      缺点: 用户体验不好，打断操作

当前项目选择方案B，符合大多数电商的"默认累加"策略。
```

### 5.3 批量添加购物车 — 代码缺陷分析

```java
@Override
public void addToCart(List<CartCreateDTO> cartCreateDTOs) {
    // 1. 转换为实体列表
    List<Cart> cartList = cartCreateDTOs.stream().map(dto -> {
        Cart cart = new Cart();
        // ... 属性映射 ...
        return cart;
    }).collect(Collectors.toList());

    // 2. 先删除原有购物车商品
    mongoTemplate.remove(Query.query(Criteria.where("id").in(
        cartList.stream().map(Cart::getId).toArray()
    )), Cart.class);

    // 3. 再全部插入
    mongoTemplate.insertAll(cartList);
}
```

**关键缺陷分析**:

```
缺陷: 先删除再插入，不是原子操作！
  │
  ├─ 正常流程: 删除 → 插入 → 成功
  │
  ├─ 异常流程A: 删除成功 → 插入失败 → 数据丢失！
  │   → 如果步骤3抛异常，购物车中这些商品就没了
  │
  ├─ 异常流程B: 删除成功 → 另一个线程也插入了同ID的数据
  │   → 步骤3的 insertAll 会抛 DuplicateKeyException
  │
  └─ 修复方案: 用 save() 逐个 upsert
      for (Cart cart : cartList) {
          mongoTemplate.save(cart);  // 逐个 upsert，原子操作
      }
```

### 5.4 分页查询 — MongoDB 分页的实现

```java
@Override
public Page<CartDTO> page(CartQueryDTO cartQueryDTO) {
    // 1. 构建动态条件
    Criteria criteria = new Criteria();
    // 条件拼接 — 只有参数非空时才添加条件
    if (cartQueryDTO.getUserId() != null) {
        criteria.and("user_id").is(cartQueryDTO.getUserId());
    }
    if (cartQueryDTO.getSkuName() != null) {
        criteria.and("sku_name").regex(cartQueryDTO.getSkuName());
    }
    if (cartQueryDTO.getMinPrice() != null) {
        criteria.and("price").gt(cartQueryDTO.getMinPrice());
    }
    if (cartQueryDTO.getMaxPrice() != null) {
        criteria.and("price").lt(cartQueryDTO.getMaxPrice());
    }

    // 2. 先 count — 分页必须知道总记录数
    long total = mongoTemplate.count(Query.query(criteria), Cart.class);

    // 3. 执行分页查询
    Query query = Query.query(criteria)
            .skip((long) (cartQueryDTO.getPageNum() - 1) * cartQueryDTO.getPageSize())
            .limit(cartQueryDTO.getPageSize())
            .with(Sort.by(Sort.Direction.DESC, "createTime"));

    List<Cart> carts = mongoTemplate.find(query, Cart.class);

    // 4. 封装 MyBatis-Plus 的 Page 对象
    Page<CartDTO> pageResult = new Page<>(
        cartQueryDTO.getPageNum(), 
        cartQueryDTO.getPageSize(), 
        total
    );
    pageResult.setRecords(JsonUtils.toList(JsonUtils.toJson(carts), CartDTO.class));

    return pageResult;
}
```

**MongoDB 分页核心要点**:

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                    MongoDB 分页 vs MySQL 分页对比                            │
├─────────────────────────────────────────────────────────────────────────────┤
│                                                                             │
│  MySQL 分页:                                                               │
│  SELECT * FROM cart WHERE user_id = '116'                                   │
│  ORDER BY create_time DESC                                                  │
│  LIMIT 10 OFFSET 0                                                          │
│  → MySQL 自动处理 count，MyBatis-Plus 的 Page 会自动执行 count 查询         │
│                                                                             │
│  MongoDB 分页:                                                              │
│  db.cart.find({user_id: "116"})                                             │
│    .sort({create_time: -1})                                                 │
│    .skip(0)                                                                 │
│    .limit(10)                                                               │
│  → MongoDB 的 count 需要手动调用 countDocuments()                            │
│  → 当前项目使用 mongoTemplate.count() 手动 count                           │
│                                                                             │
│  大分页问题:                                                                │
│  MySQL: LIMIT 10000, 10 → 需要扫描 10010 行再丢弃前 10000 行，效率低        │
│  MongoDB: skip(10000).limit(10) → 需要扫描 10010 个文档，效率同样低         │
│                                                                             │
│  大分页优化方案:                                                            │
│  1. 不跳页，只用"下一页" → 用 _id 或排序字段做游标                           │
│     db.cart.find({_id: {$gt: lastSeenId}}).limit(10)                       │
│  2. 加索引覆盖 → 查询只扫描索引，不扫描文档                                 │
│  3. 限制最大页数 → 用户不能翻到 100 页以后                                  │
│                                                                             │
└─────────────────────────────────────────────────────────────────────────────┘
```

---

## 第六部分：MongoDB 聚合管道 — 数据分析利器

### 6.1 聚合管道认知

**聚合管道（Aggregation Pipeline）** 是 MongoDB 最强大的数据分析工具。

**核心思想**: 数据经过一系列"管道阶段"（Stage）的加工，最终输出结果。

```
输入数据 → Stage 1 ($match) → Stage 2 ($group) → Stage 3 ($sort) → 输出结果
             过滤条件          分组统计          排序
```

**每个阶段做什么**:
- `$match`: 过滤数据（类似 WHERE）
- `$group`: 分组统计（类似 GROUP BY）
- `$sort`: 排序（类似 ORDER BY）
- `$project`: 投影/重塑字段（类似 SELECT 指定列）
- `$limit`: 限制结果数（类似 LIMIT）
- `$skip`: 跳过（类似 OFFSET）
- `$unwind`: 展开数组（将数组中的每个元素变成一条独立文档）
- `$lookup`: 表关联（类似 LEFT JOIN）

### 6.2 聚合管道实战

**练习 1: 统计每个用户的购物车商品数量和总金额**

```javascript
// MongoDB Shell
db.cart.aggregate([
  {$match: {}},                              // Stage 1: 过滤全部数据
  {$group: {                                 // Stage 2: 按用户分组
    _id: "$user_id",                         // 分组字段: user_id
    totalItems: {$sum: "$quantity"},          // 总商品数量
    totalAmount: {$sum: {$multiply: ["$price", "$quantity"]}},  // 总金额
    avgPrice: {$avg: "$price"},               // 平均价格
    maxPrice: {$max: "$price"},               // 最高价格
    minPrice: {$min: "$price"}                // 最低价格
  }},
  {$sort: {totalAmount: -1}}                 // Stage 3: 按总金额降序
])
```

```java
// MongoTemplate 实现
public void aggregateCartStats() {
    // 1. 构建聚合管道
    Aggregation aggregation = Aggregation.newAggregation(
        // Stage 1: 过滤（可选，这里不过滤）
        Aggregation.match(Criteria.where("quantity").gt(0)),
        
        // Stage 2: 分组统计
        Aggregation.group("user_id")  // 按 user_id 分组
            .sum("quantity").as("totalItems")  // 统计总数量
            .sum(
                AggregationSpELExpression.expressionOf("price * quantity")
            ).as("totalAmount")  // 统计总金额
            .avg("price").as("avgPrice")
            .count().as("orderCount"),
        
        // Stage 3: 排序
        Aggregation.sort(Sort.by(Sort.Direction.DESC, "totalAmount")),
        
        // Stage 4: 限制结果
        Aggregation.limit(10)
    );

    // 2. 执行聚合
    AggregationResults<CartStatsDTO> results = mongoTemplate.aggregate(
        aggregation, 
        "cart",              // 输入集合名
        CartStatsDTO.class   // 输出类型
    );

    // 3. 获取结果
    List<CartStatsDTO> stats = results.getMappedResults();
}
```

**练习 2: 按价格区间统计商品热度**

```javascript
// MongoDB Shell — 统计不同价格区间的商品数量
db.cart.aggregate([
  {$group: {
    _id: {
      $switch: {  // 类似 CASE WHEN
        branches: [
          {case: {$lt: ["$price", 100]}, then: "0-100"},
          {case: {$lt: ["$price", 500]}, then: "100-500"},
          {case: {$lt: ["$price", 1000]}, then: "500-1000"},
          {case: {$lt: ["$price", 5000]}, then: "1000-5000"}
        ],
        default: "5000+"
      }
    },
    count: {$sum: 1},
    items: {$addToSet: "$sku_name"}  // 去重商品名列表
  }},
  {$sort: {_id: 1}}
])
```

**练习 3: 购物车用户行为分析**

```javascript
// 每个用户加了哪些商品，以及这些商品的总价
db.cart.aggregate([
  {$group: {
    _id: "$user_id",
    cartItems: {$push: {  // 将商品信息收集到数组
      skuName: "$sku_name",
      price: "$price",
      qty: "$quantity"
    }},
    totalCartValue: {$sum: {$multiply: ["$price", "$quantity"]}},
    itemCount: {$sum: "$quantity"}
  }},
  {$match: {totalCartValue: {$gt: 10000}}},  // 购物车总价 > 10000 的用户
  {$sort: {totalCartValue: -1}}
])
```

### 6.3 聚合管道 + 分页

```java
public Page<CartStatsDTO> aggregatePage(int pageNum, int pageSize) {
    // 先 count 总记录数
    Aggregation countAgg = Aggregation.newAggregation(
        Aggregation.group("user_id").count().as("count")
    );
    AggregationResults<IdCount> countResults = mongoTemplate.aggregate(
        countAgg, "cart", IdCount.class
    );
    long total = countResults.getMappedResults().size();

    // 再分页查询
    Aggregation aggregation = Aggregation.newAggregation(
        Aggregation.group("user_id")
            .sum("quantity").as("totalItems")
            .sum(AggregationSpELExpression.expressionOf("price * quantity")).as("totalAmount"),
        Aggregation.sort(Sort.by(Sort.Direction.DESC, "totalAmount")),
        Aggregation.skip((long) (pageNum - 1) * pageSize),
        Aggregation.limit(pageSize)
    );

    AggregationResults<CartStatsDTO> results = mongoTemplate.aggregate(
        aggregation, "cart", CartStatsDTO.class
    );

    Page<CartStatsDTO> page = new Page<>(pageNum, pageSize, total);
    page.setRecords(results.getMappedResults());
    return page;
}
```

---

## 第七部分：索引与性能优化 — 从"能跑"到"能抗"

### 7.1 为什么需要索引？

```
没有索引的查询:
  db.cart.find({user_id: "116"})
  → 全表扫描: 遍历集合中的每一个文档，检查是否匹配
  → 耗时: 10万条数据 ≈ 100ms，100万条 ≈ 1s

有索引的查询:
  db.cart.find({user_id: "116"})
  → 索引扫描: 通过 B+ 树快速定位到匹配的文档
  → 耗时: 10万条数据 ≈ 1ms，100万条 ≈ 2ms

性能差距: 100 倍！
```

### 7.2 MongoDB 索引类型

```javascript
// 1. 单字段索引 — 最常见的索引
db.cart.createIndex({user_id: 1})
// 1 = 升序, -1 = 降序
// 适用: 按 user_id 查询的场景

// 2. 复合索引 — 多个字段的联合索引
db.cart.createIndex({user_id: 1, create_time: -1})
// 适用: 按 user_id 查询并按 create_time 排序的场景
// 注意: 字段顺序很重要！先 user_id 再 create_time

// 3. 唯一索引 — 保证字段值唯一
db.cart.createIndex({_id: 1}, {unique: true})
// 注意: _id 默认就是唯一索引，不需要手动创建
// 适用: 需要保证某个字段不重复的场景

// 4. 文本索引 — 支持全文搜索
db.cart.createIndex({sku_name: "text", sku_description: "text"})
// 适用: 搜索商品名称和描述

// 5. TTL 索引 — 自动过期删除
db.cart.createIndex(
  {create_time: 1}, 
  {expireAfterSeconds: 2592000}  // 30天后自动删除
)
// 适用: 购物车30天未操作自动清空
```

### 7.3 如何为购物车服务设计索引？

```javascript
// 当前购物车查询场景分析:
// 1. 按用户 ID 查询购物车列表 → 需要一个 user_id 索引
// 2. 按 ID 查询单个购物车项 → _id 自带索引
// 3. 按用户 ID 查询 + 按时间排序 → 需要一个复合索引
// 4. 按商品名模糊搜索 → 可以考虑文本索引

// 推荐索引设计:
// 1. 按用户查询 + 时间排序（最常用的查询）
db.cart.createIndex({user_id: 1, create_time: -1})

// 2. 按商品名模糊搜索
db.cart.createIndex({sku_name: "text"})

// 3. 按价格区间查询（如果有这个需求）
db.cart.createIndex({price: 1, user_id: 1})
```

### 7.4 如何分析查询性能？

```javascript
// 使用 explain() 分析查询是否使用了索引

// 没有索引的查询
db.cart.find({user_id: "116"}).explain("executionStats")
// 输出中的关键信息:
// "stage": "COLLSCAN"  ← 全表扫描，需要优化！
// "totalDocsExamined": 100000  ← 扫描了 10 万条
// "executionTimeMillis": 150  ← 耗时 150ms

// 创建索引后
db.cart.createIndex({user_id: 1})

// 再次分析
db.cart.find({user_id: "116"}).explain("executionStats")
// 输出中的关键信息:
// "stage": "IXSCAN"  ← 索引扫描，优化成功！
// "totalDocsExamined": 5  ← 只扫描了 5 条
// "executionTimeMillis": 2  ← 耗时 2ms
```

### 7.5 性能优化实战

**优化 1: 投影优化 — 只查需要的字段**

```java
// ❌ 不推荐: 查出所有字段
Query query = Query.query(Criteria.where("user_id").is("116"));
List<Cart> carts = mongoTemplate.find(query, Cart.class);

// ✅ 推荐: 只查需要的字段
Query query = Query.query(Criteria.where("user_id").is("116"));
query.fields()
    .include("sku_name")
    .include("price")
    .include("quantity")
    .exclude("image");  // 图片字段可能很大，先不查
List<Cart> carts = mongoTemplate.find(query, Cart.class);
```

**优化 2: 批量操作优化**

```java
// ❌ 不推荐: 逐条插入（循环调用 save）
for (Cart cart : cartList) {
    mongoTemplate.save(cart);  // 每次都是一次网络往返
}

// ✅ 推荐: 批量插入
mongoTemplate.insertAll(cartList);  // 一次网络往返，批量插入
```

**优化 3: 大分页优化**

```java
// ❌ 不推荐: 深分页（skip 大偏移量）
// skip(10000).limit(10) → 需要跳过 10000 条，效率低

// ✅ 推荐: 游标分页（基于 _id 或排序字段）
public List<Cart> cursorPage(String lastSeenId, int pageSize) {
    Query query = Query.query(
        Criteria.where("_id").gt(lastSeenId)  // 基于 _id 游标
    ).limit(pageSize)
     .with(Sort.by(Sort.Direction.ASC, "_id"));
    
    return mongoTemplate.find(query, Cart.class);
}
```

---

## 第八部分：面试题与认知检验

### 8.1 MongoDB 基础面试题

**Q1: MongoDB 和 MySQL 的本质区别是什么？**

> 本质区别不在"存储结构"，而在**数据建模哲学**：
>
> - MySQL：**范式化设计** — 数据拆到多张表，用 JOIN 关联，数据冗余少，一致性高
> - MongoDB：**聚合设计** — 一个文档代表一个业务聚合，数据冗余可接受，查询效率高
>
> 选择 MongoDB 不是因为它"比 MySQL 好"，而是因为你的数据模型**适合聚合设计**。

**Q2: MongoDB 的 _id 是怎么生成的？**

> `_id` 默认是 `ObjectId`，12 字节：
> ```
> 4字节时间戳 | 5字节随机值 | 3字节自增计数器
> ```
> 特点: 客户端生成，不依赖数据库，时间戳部分保证大致有序。
>
> 当前项目使用自定义的 `String` 类型 `_id`（`userId + "-" + skuId`），是为了业务语义和去重方便。

**Q3: MongoDB 支持事务吗？**

> MongoDB 4.0+ 支持**多文档事务**，4.2+ 支持**分布式事务**（分片集群）。
>
> 但**不是所有场景都需要事务**。购物车场景就不需要事务，因为：
> 1. 购物车操作失败，用户可以重新操作
> 2. 短暂的数据不一致（如数量没更新）不影响业务
> 3. 事务会带来性能损失（约 2-3 倍）

**Q4: MongoDB 的 save() 和 insert() 有什么区别？**

> - `save()`: upsert 语义，`_id` 已存在则更新，不存在则插入。**推荐用于"有则更新，无则新增"的场景**
> - `insert()`: 只插入，`_id` 已存在则抛 `DuplicateKeyException`。**推荐用于"确保数据不重复"的场景**

**Q5: 什么是 MongoDB 的聚合管道？**

> 聚合管道是 MongoDB 的数据处理框架，数据经过一系列"阶段"（Stage）逐层加工：
> ```
> $match → $group → $sort → $project → $limit
> ```
> 每个阶段接收上一阶段的输出，处理后传给下一阶段。
>
> 类比: 就像工厂流水线，原材料经过多道工序变成成品。

### 8.2 场景面试题

**Q6: 购物车数据量很大（1亿条），怎么做分页查询？**

> 分页方案选择：
> 1. **传统分页**: `skip + limit` — 简单，但深分页性能差（skip 1000万 → 扫描1000万条）
> 2. **游标分页**: 基于 `_id` 或排序字段的条件查询 — 性能稳定，但只能"下一页"
> 3. **时间范围分页**: 按时间范围切分 — 适合"按时间排序"的场景
>
> 推荐方案: 游标分页 + 复合索引（`user_id + create_time`）

**Q7: 多个用户同时操作购物车，怎么保证数据一致性？**

> MongoDB 的写操作是**单文档级别原子**的。更新一个文档的操作是原子的，不会被其他操作打断。
>
> 但如果有"先查后改"的操作（如当前项目的 `findById → 计算 → save`），需要：
> 1. 使用 `$inc` 原子操作替代"先查后改"（推荐）
> 2. 使用乐观锁（版本号字段）
> 3. 使用 MongoDB 事务（多文档场景）

**Q8: 购物车中的商品价格变了，购物车怎么处理？**

> 方案对比：
> 1. **下单时校验**（当前项目方式）: 购物车中存"加入时的价格"，下单时重新从商品服务获取最新价格
> 2. **实时更新**（体验更好）: 每次查询购物车时，远程调用商品服务获取最新价格
> 3. **缓存价格**（平衡方案）: Redis 缓存商品价格，1 分钟过期，购物车展示时读取缓存

**Q9: 如何设计一个"XXX 天未操作自动清空"的购物车？**

> 方案一（推荐）: TTL 索引
> ```javascript
> // 创建 TTL 索引，30 天自动删除
> db.cart.createIndex({create_time: 1}, {expireAfterSeconds: 2592000})
> // 注意: TTL 只会在文档的 create_time 字段超过指定时间后删除
> // 问题: 用户每次操作后，需要更新 create_time 来"续期"
> ```
>
> 方案二: 定时任务扫描
> ```java
> @Scheduled(cron = "0 0 3 * * ?") // 每天凌晨3点
> public void cleanExpiredCart() {
>     LocalDateTime deadline = LocalDateTime.now().minusDays(30);
>     Query query = Query.query(Criteria.where("create_time").lt(deadline));
>     mongoTemplate.remove(query, Cart.class);
> }
> ```

**Q10: MongoDB 的 `in` 查询有性能问题吗？**

> `$in` 查询的性能取决于：
> 1. `$in` 数组的大小：建议不超过 1000 个值
> 2. 是否有索引：有索引则走 `IXSCAN`，无索引则 `COLLSCAN`
> 3. 数据分布：均匀分布的数据查询效率更高
>
> 当前项目购物车批量删除使用 `$in`，因为有 `_id` 索引，性能没问题。

### 8.3 深度思维链面试题

**Q11: 如果让你设计一个"多店铺购物车"，你会怎么设计 MongoDB 的文档模型？**

```
思考过程:
  │
  ├─ 需求分析:
  │   ├─ 一个用户有多个店铺的购物车
  │   ├─ 每个店铺下有多个商品
  │   ├─ 需要按店铺分组展示
  │   └─ 需要按店铺结算
  │
  ├─ 方案A: 内嵌设计（一个用户一个文档）
  │   {
  │     _id: "cart_116",
  │     userId: "116",
  │     shops: [
  │       {
  │         shopId: "shop_1",
  │         shopName: "华为旗舰店",
  │         items: [
  │           { skuId: 1, skuName: "Mate60", quantity: 2 }
  │         ]
  │       },
  │       {
  │         shopId: "shop_2",
  │         shopName: "苹果旗舰店",
  │         items: [
  │           { skuId: 2, skuName: "iPhone15", quantity: 1 }
  │         ]
  │       }
  │     ]
  │   }
  │   优点: 一次查询拿到全部数据，天然按店铺分组
  │   缺点: 修改某个商品需要定位到数组嵌套，操作复杂
  │
  ├─ 方案B: 扁平设计（每个商品一个文档）
  │   { _id: "116-1", userId: "116", shopId: "shop_1", skuId: 1, ... }
  │   { _id: "116-2", userId: "116", shopId: "shop_2", skuId: 2, ... }
  │   优点: 操作简单，修改/删除方便
  │   缺点: 按店铺分组需要在应用层或聚合管道中处理
  │
  └─ 我的选择: 方案B（扁平设计）
     理由: 购物车高频修改，扁平设计更灵活
     按店铺分组: 用聚合管道 $group 实现
```

---

## 第九部分：举一反三 — 从购物车到更多场景

### 9.1 场景一：商品评论系统

**MongoDB 文档模型设计**:

```javascript
// 评论文档 — 一条评论就是一篇文档
{
  _id: ObjectId("..."),
  productId: "1001",
  userId: "116",
  userName: "张三",
  rating: 5,           // 评分 1-5
  content: "非常好用！",
  images: ["url1", "url2"],  // 图片数组
  createdAt: ISODate("..."),
  likes: 128,          // 点赞数
  replies: [           // 回复列表（内嵌数组）
    {
      userId: "117",
      content: "同意！",
      createdAt: ISODate("...")
    }
  ]
}
```

**为什么适合 MongoDB?**
- 评论字段灵活（有的有图片，有的没有）
- 单条评论的查询并发高（热门商品）
- 评论和回复通常一起展示，内嵌设计减少查询次数

### 9.2 场景二：商品分类树

**MongoDB 文档模型设计**:

```javascript
// 方式1: 嵌套文档（适合层级固定的树）
{
  _id: "电子产品",
  children: [
    {
      name: "手机",
      children: [
        { name: "智能手机", productCount: 100 },
        { name: "功能机", productCount: 20 }
      ]
    },
    {
      name: "电脑",
      children: [
        { name: "笔记本", productCount: 50 },
        { name: "台式机", productCount: 30 }
      ]
    }
  ]
}

// 方式2: 扁平 + 父节点引用（适合层级多变的树）
{ _id: "1", name: "电子产品", parentId: null, level: 0 }
{ _id: "2", name: "手机", parentId: "1", level: 1 }
{ _id: "3", name: "智能手机", parentId: "2", level: 2 }
```

### 9.3 场景三：操作日志系统

```javascript
// MongoDB 做日志存储 — 天然适合！
{
  _id: ObjectId("..."),
  operator: "admin",
  action: "UPDATE_ORDER",
  targetId: "1001",
  detail: { from: "待付款", to: "已支付" },
  ip: "192.168.1.1",
  timestamp: ISODate("...")
}
```

**推荐索引**:
```javascript
db.operation_log.createIndex({operator: 1, timestamp: -1})
db.operation_log.createIndex({targetId: 1})
db.operation_log.createIndex({timestamp: -1}, {expireAfterSeconds: 7776000})  // 90天自动清理
```

### 9.4 场景四：实时数据看板

```javascript
// 聚合管道 — 实时统计
db.operation_log.aggregate([
  {$match: {timestamp: {$gte: ISODate("2026-07-25")}}},
  {$group: {
    _id: { $dateToString: { format: "%H:00", date: "$timestamp" } },
    count: {$sum: 1},
    actions: {$addToSet: "$action"}
  }},
  {$sort: {_id: 1}}
])
// 输出: 每小时的操作次数统计，实时刷新
```

---

## 附录：完整参考与踩坑记录

### A. 常用 MongoDB Shell 命令速查

```javascript
// 数据库操作
use mall          // 切换/创建数据库
show dbs          // 查看所有数据库
show collections  // 查看当前数据库的所有集合
db.dropDatabase() // 删除当前数据库

// 集合操作
db.cart.renameCollection("cart_new")  // 重命名集合
db.cart.drop()                        // 删除集合

// 数据操作
db.cart.find().pretty()              // 格式化输出
db.cart.find().limit(5)              // 限制结果数
db.cart.find().sort({price: -1})     // 排序
db.cart.findOne()                    // 查一条
db.cart.distinct("user_id")         // 去重

// 索引操作
db.cart.getIndexes()                 // 查看所有索引
db.cart.createIndex({user_id: 1})    // 创建索引
db.cart.dropIndex("user_id_1")       // 删除索引
db.cart.createIndex({user_id: 1, create_time: -1}, {name: "idx_user_time"})  // 命名索引

// 性能分析
db.cart.find({user_id: "116"}).explain("executionStats")
db.cart.stats()                      // 集合统计信息

// 管理操作
db.cart.totalSize()                  // 集合总大小（含索引）
db.cart.storageSize()                // 数据占用空间
db.cart.estimatedDocumentCount()     // 文档总数（近似）
db.cart.countDocuments({})           // 文档总数（精确）
```

### B. Spring Data MongoDB 常用注解

```java
@Document(collection = "cart")           // 映射到 MongoDB 集合
@Id                                       // 标记 _id 字段
@Field("user_id")                         // 自定义字段名
@Field("create_time", order = 2)          // 指定排序权重
@Transient                                // 不持久化到 MongoDB
@Indexed                                   // 标记需要创建索引的字段
@Indexed(unique = true)                   // 唯一索引
@TextIndexed                               // 文本索引
@CompoundIndex(def = "{'user_id':1, 'create_time':-1}")  // 复合索引
```

### C. 常见踩坑记录

**坑 1: save() 的"全量替换"陷阱**

```java
// ❌ 错误用法
Cart cart = new Cart();
cart.setId("116-1");
cart.setQuantity(5);  // 只设置 quantity 和 id
mongoTemplate.save(cart);
// 结果: 其他字段（userId, skuName, price...）全部丢失！
// 因为 save 是用新文档完全替换旧文档

// ✅ 正确用法
// 方案A: 先查后改
Cart cart = mongoTemplate.findById("116-1", Cart.class);
cart.setQuantity(5);
mongoTemplate.save(cart);

// 方案B: 使用 $set 原子更新
Query query = Query.query(Criteria.where("_id").is("116-1"));
Update update = Update.update("quantity", 5);
mongoTemplate.updateFirst(query, update, Cart.class);
```

**坑 2: insertAll 报错时部分数据已写入**

```java
// ❌ 问题: insertAll 是逐条插入，中间某条失败会抛异常
// 但前面的插入了，后面的没插入，数据不完整
try {
    mongoTemplate.insertAll(cartList);
} catch (Exception e) {
    // 这里不知道哪些插入了，哪些没插入
}

// ✅ 解决方案: 使用有序插入，或逐个 save
// 方案A: 有序插入（从异常信息获取失败位置）
// 方案B: 逐个 save，失败的重试
for (Cart cart : cartList) {
    mongoTemplate.save(cart);  // 逐个 upsert，互不影响
}
```

**坑 3: 分页查询的 count 和 find 条件不一致**

```java
// ❌ 错误: 不小心改了 criteria 对象，导致 count 和 find 条件不同
Criteria criteria = new Criteria();
criteria.and("user_id").is("116");
// 不小心改了 criteria...
criteria.and("price").gt(100);  // 这里加了条件，影响 count 结果

// ✅ 正确: 先 count，再创建查询（或者 clone criteria）
long total = mongoTemplate.count(Query.query(criteria), Cart.class);

Query query = Query.query(criteria)  // 如果 criteria 不变，可以复用
    .skip(...)
    .limit(...);
```

### D. 推荐索引配置

```javascript
// 购物车集合的推荐索引
db.cart.createIndex({user_id: 1, create_time: -1}, {name: "idx_user_time"})
db.cart.createIndex({sku_name: "text"}, {name: "idx_sku_name_text"})
db.cart.createIndex({create_time: 1}, {expireAfterSeconds: 7776000, name: "idx_ttl_90days"})
```

### E. 延伸阅读

| 主题 | 推荐资源 | 为什么读 |
|------|---------|---------|
| MongoDB 官方文档 | [MongoDB Manual](https://www.mongodb.com/docs/manual/) | 最权威的参考 |
| 数据建模 | [MongoDB Data Modeling](https://www.mongodb.com/docs/manual/core/data-modeling-introduction/) | 理解文档模型设计 |
| 聚合管道 | [Aggregation Pipeline](https://www.mongodb.com/docs/manual/aggregation/) | 掌握数据分析利器 |
| 索引策略 | [Indexing Strategies](https://www.mongodb.com/docs/manual/indexes/) | 性能优化必读 |
| Spring Data MongoDB | [Spring Data MongoDB Reference](https://docs.spring.io/spring-data/mongodb/docs/current/reference/html/) | 与 Spring 集成的官方指南 |

---

*本文档从 mall-micro-cloud 购物车服务的 MongoDB 实战出发，覆盖 Shell 命令、MongoTemplate API、聚合管道、性能优化等全方面内容。*

*文档版本: v1.0 | 最后更新: 2026-07-25*