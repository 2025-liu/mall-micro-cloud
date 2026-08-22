# 模块七：SQL 专项实战题库（25题）

> 基于 mall-micro-cloud 项目**真实数据库表结构**（`docs/db-sql/` 下 shop_user.sql、shop_goods.sql、shop_order.sql、shop_pay.sql、shop_seckill.sql）
> 手写 SQL → EXPLAIN 优化 → 索引设计三阶梯，面试手撕 SQL 高频题

## 📋 项目真实表结构速查

```
shop_user 库：
  user_info(id, username, password, email, nick_name, create_time, status, deleted)
  shipping_address(id, user_id, name, phone_number, default_status, province, city, region, detail_address)
  login_log(id, username, create_time, terminal, ip, remark)

shop_goods 库：
  brand(id, name, logo, initial, sort)
  category(id, name, parent_id)                -- 树形分类
  category_brand(category_id, brand_id)
  spu_info(...)
  sku_info(id, spu_id, sku_name, price, store_count, sale_count, status, category_id, brand_id...)
  sale_attribute / sale_attribute_value

shop_order 库：
  order_info(order_id, create_time, user_id, total_amount, pay_type, status,
            order_type, transaction_id, payment_time, delivery_time, receive_time)
  order_items(id, order_id, price, quantity, sku_id, sku_name, amount)
  -- 索引：order_info 主键 order_id；idx_order_info_user_id(user_id)
  --      order_items 主键 id；idx_order_items_order_id(order_id)

shop_pay 库：
  pay_log(id, order_id, amount, create_time)
  -- 索引：主键 id；UNIQUE ux_pay_log(order_id)

shop_seckill 库：
  seckill_activity(id, activity_name, type, start_time, end_time)
  seckill_goods(id, spu_id, sku_id, sku_name, price, secki11_price, num, store_count, activity_id)
```

---

## 第一部分：手写 SQL（10题）

### Q1. 查询所有在售（status=1）的商品中，价格大于 5000 的商品名称和价格，按价格降序排列？

**📝 参考回答**

```sql
SELECT sku_name, price
FROM sku_info
WHERE status = 1 AND price > 5000
ORDER BY price DESC;
```

**考察点**：基础查询 + 条件过滤 + 排序。注意 ORDER BY 位置在 WHERE 之后。

**追问**：TOP 10 怎么写？
```sql
SELECT sku_name, price
FROM sku_info
WHERE status = 1
ORDER BY price DESC
LIMIT 10;   -- MySQL 用 LIMIT，SQL Server 用 TOP 10，Oracle 用 ROWNUM
```

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_goods.sql`（sku_info 表）
- 代码位置：`mall-product-service/.../service/impl/ProductServiceImpl.java`（page 方法）

---

### Q2. 统计每个分类下的商品数量，并找出商品数量大于 10 的分类？

**📝 参考回答**

```sql
SELECT category_id, COUNT(*) AS cnt
FROM sku_info
WHERE status = 1          -- 只统计在售
GROUP BY category_id
HAVING cnt > 10           -- HAVING 过滤分组结果
ORDER BY cnt DESC;
```

**考察点**：
- `GROUP BY` 分组
- `HAVING` vs `WHERE`：WHERE 在分组前过滤行，HAVING 在分组后过滤组
- `COUNT(*)` vs `COUNT(字段)`：COUNT(*) 含 NULL 行，COUNT(字段) 不含

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_goods.sql`
- 代码位置：`mall-product-service/.../service/impl/ProductServiceImpl.java`（listChildren）

---

### Q3. 查询订单金额超过 10000 的用户，及其总下单次数？请用 JOIN 完成？

**📝 参考回答**

```sql
SELECT o.user_id, u.username,
       COUNT(o.order_id) AS order_cnt,
       SUM(o.total_amount) AS total_amount
FROM order_info o
JOIN user_info u ON CAST(o.user_id AS CHAR) = u.id
WHERE o.status IN (1, 2, 3)      -- 有效订单：待发货/已发货/已完成
GROUP BY o.user_id, u.username
HAVING SUM(o.total_amount) > 10000
ORDER BY total_amount DESC;
```

**考察点**：
- 两表 JOIN（order_info.user_id 是 bigint，user_info.id 是 varchar，需类型转换）
- 聚合函数 + HAVING
- **类型不一致 JOIN 的坑**（真实项目里 user_id 类型不一致很常见）

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_order.sql`（order_info.user_id bigint）+ `shop_user.sql`（user_info.id varchar）
- 文档位置：`mall-Ai/docs/sql-mmp/02-multi-table-queries.md`（多表查询练习）

---

### Q4. 找出从未下过单的用户？请用 NOT EXISTS 和 LEFT JOIN 两种写法？

**📝 参考回答**

```sql
-- 写法1：NOT EXISTS（推荐，性能好）
SELECT u.id, u.username
FROM user_info u
WHERE u.deleted = 0
  AND NOT EXISTS (
    SELECT 1 FROM order_info o WHERE o.user_id = u.id
  );

-- 写法2：LEFT JOIN + IS NULL
SELECT u.id, u.username
FROM user_info u
LEFT JOIN order_info o ON o.user_id = u.id
WHERE u.deleted = 0
  AND o.order_id IS NULL;
```

**两种写法对比**：
| 写法 | 原理 | 性能 |
|------|------|------|
| NOT EXISTS | 找到一条即停止（半连接） | ✅ 优（有索引时） |
| LEFT JOIN + IS NULL | 先关联再过滤空 | 产生中间结果集 |

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_user.sql` + `shop_order.sql`

---

### Q5. 统计每个用户最近一次登录时间和登录次数？

**📝 参考回答**

```sql
SELECT username,
       COUNT(*) AS login_cnt,
       MAX(create_time) AS last_login_time
FROM login_log
GROUP BY username
ORDER BY last_login_time DESC;
```

**考察点**：MAX() 取最近时间 + COUNT() 统计次数。

**进阶**：如果只要"每个用户最近 7 天的登录记录"？
```sql
SELECT username, COUNT(*) AS login_cnt
FROM login_log
WHERE create_time >= DATE_SUB(NOW(), INTERVAL 7 DAY)
GROUP BY username;
```

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_user.sql`（login_log 表）

---

### Q6. 查询秒杀活动中的商品，要求显示活动名称、商品名称、秒杀价格、原价、折扣率，按折扣率升序？

**📝 参考回答**

```sql
SELECT a.activity_name,
       g.sku_name,
       g.price AS original_price,
       g.secki11_price AS seckill_price,
       ROUND(g.secki11_price / g.price, 2) AS discount_rate
FROM seckill_goods g
JOIN seckill_activity a ON g.activity_id = a.id
WHERE a.start_time <= NOW() AND a.end_time >= NOW()   -- 进行中的活动
ORDER BY discount_rate ASC;
```

**考察点**：
- 双表 JOIN（活动 + 商品）
- 时间范围判断（进行中的活动）
- 计算折扣率 ROUND

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_seckill.sql`（seckill_activity + seckill_goods）
- 代码位置：`mall-seckill-service/.../service/impl/SeckillActivityServiceImpl.java`（listAllByToday）

---

### Q7. 查询订单明细（order_items）中销量 TOP5 的 SKU 及销售总金额？

**📝 参考回答**

```sql
SELECT sku_id, sku_name,
       SUM(quantity) AS total_sold,
       SUM(amount) AS total_amount
FROM order_items
GROUP BY sku_id, sku_name
ORDER BY total_sold DESC
LIMIT 5;
```

**考察点**：
- 聚合 TOP N（LIMIT + ORDER BY）
- 分组后排序

**追问**：如果订单金额只有"已支付"的才算有效？
```sql
SELECT i.sku_id, i.sku_name,
       SUM(i.quantity) AS total_sold,
       SUM(i.amount) AS total_amount
FROM order_items i
JOIN order_info o ON i.order_id = o.order_id
WHERE o.status = 1     -- 已支付
GROUP BY i.sku_id, i.sku_name
ORDER BY total_sold DESC
LIMIT 5;
```

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_order.sql`（order_items + order_info）

---

### Q8. 查询每个省份的注册用户数，并按数量降序？

**📝 参考回答**

shipping_address 表中按省份分组（注意一个用户可能有多条地址，需要去重）：

```sql
SELECT province,
       COUNT(DISTINCT user_id) AS user_cnt
FROM shipping_address
GROUP BY province
ORDER BY user_cnt DESC;
```

**考察点**：`COUNT(DISTINCT 字段)` 去重计数 —— 一个用户多个地址只算一次。

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_user.sql`（shipping_address 表）

---

### Q9. 找出"下单但超过30分钟未支付"的订单，准备自动关单？

**📝 参考回答**

```sql
SELECT order_id, user_id, total_amount, create_time
FROM order_info
WHERE status = 0                                          -- 待付款
  AND create_time < DATE_SUB(NOW(), INTERVAL 30 MINUTE)   -- 超过30分钟
ORDER BY create_time ASC;
```

**这就是项目中"延时关单"的数据库兜底查询**：
- RocketMQ 延时消息 30 分钟后触发
- 数据库定时任务兜底（防止 MQ 消息丢失）
- 两个都要有，双保险

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_order.sql`（order_info.status: 0待付款）
- 代码位置：`mall-consumer-service/.../handler/OrderRecoveryHandler.java`（关单处理器）

---

### Q10. 统计 2026 年 7 月每天的订单数和订单金额（按天聚合）？

**📝 参考回答**

```sql
SELECT DATE(create_time) AS day,
       COUNT(*) AS order_cnt,
       SUM(total_amount) AS day_amount
FROM order_info
WHERE create_time >= '2026-07-01 00:00:00'
  AND create_time <  '2026-08-01 00:00:00'
GROUP BY DATE(create_time)
ORDER BY day;
```

**考察点**：
- `DATE(create_time)` 截断到天
- **范围查询不要用 `BETWEEN` 配 `DATE(create_time)`**（函数使索引失效）
- 正确写法：`create_time >= '2026-07-01' AND create_time < '2026-08-01'`

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_order.sql`
- 文档位置：`docs/sql/EXPLAIN执行计划详解.sql`（SQL 优化）

---

## 第二部分：EXPLAIN 与索引优化（8题）

### Q11. 什么是执行计划？EXPLAIN 的每个字段代表什么？

**📝 参考回答**

```sql
EXPLAIN SELECT * FROM order_info WHERE user_id = 123 AND status = 1;
```

**关键字段解读**：

| 字段 | 含义 | 优 | 劣 |
|------|------|----|----|
| `type` | 访问类型 | const/ref/range | ALL（全表扫描） |
| `key` | 实际使用的索引 | idx_xxx | NULL（没走索引） |
| `rows` | 预估扫描行数 | 越小越好 | 大=慢 |
| `Extra` | 附加信息 | Using index | Using filesort / Using temporary |
| `possible_keys` | 可能用的索引 | - | - |

**type 从好到差**：
```
system > const > eq_ref > ref > range > index > ALL
```

**📍 溯源定位**
- 文档位置：`docs/sql/EXPLAIN执行计划详解.sql`（完整注释）

---

### Q12. 订单表 order_info 现在只有 user_id 索引，以下 SQL 为什么慢？怎么优化？

```sql
SELECT * FROM order_info WHERE status = 0 ORDER BY create_time;
```

**📝 参考回答**

**原因**：
1. `status` 没有索引 → 全表扫描（type=ALL）
2. `ORDER BY create_time` 没有索引支持 → filesort（内存排序）

**优化方案**：
```sql
-- 方案1：加联合索引
CREATE INDEX idx_status_time ON order_info(status, create_time);
-- type=ref，用 status 定位，create_time 直接有序（避免 filesort）

-- 方案2：如果 status 区分度低（0/1/2/3/4 就5个值），索引收益有限
-- 考虑：只查未支付订单且按时间排序，数据量小直接用普通索引即可
CREATE INDEX idx_status ON order_info(status);
```

**知识点**：
- **filesort 代价大**：数据量超 sort_buffer_size 会落盘
- **索引天然排序**：B+树叶子节点有序，走索引 ORDER BY 无需额外排序

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_order.sql`（只有 idx_order_info_user_id）
- 文档位置：`docs/sql/索引测试与非法SQL拦截器测试.sql`（索引测试）

---

### Q13. 商品列表页"分类+品牌+价格区间"查询，联合索引怎么建？

```sql
SELECT * FROM sku_info
WHERE category_id = 61 AND brand_id = 3 AND price BETWEEN 1000 AND 5000
ORDER BY price;
```

**📝 参考回答**

```sql
-- 方案（联合索引，最左前缀匹配）
CREATE INDEX idx_cat_brand_price ON sku_info(category_id, brand_id, price);
```

**为什么这样建**：
1. WHERE 中 `category_id`（等值）→ 最左列
2. `brand_id`（等值）→ 第二列
3. `price`（范围）+ ORDER BY price → 第三列（索引天然有序，避免 filesort）

**追问：如果把 price 范围条件放中间会怎样？**
```sql
CREATE INDEX idx_cat_price_brand ON sku_info(category_id, price, brand_id);
-- brand_id 无法利用索引（范围条件后面的列索引失效）
```

**核心规则**：**等值条件在前，范围条件在后；范围条件后面的列索引失效**

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_goods.sql`
- 代码位置：`mall-product-service/.../service/impl/ProductServiceImpl.java`（page 方法动态查询）

---

### Q14. 什么情况下索引会失效？列举至少 5 种？

**📝 参考回答**

| # | 场景 | 示例 | 原因 |
|---|------|------|------|
| 1 | 对索引列使用函数 | `WHERE DATE(create_time)='2026-07-01'` | 索引存的是原值，函数运算后无法匹配 |
| 2 | 隐式类型转换 | `WHERE user_id='123'`（varchar 列） | 字符串转数值，索引失效 |
| 3 | LIKE 前置通配符 | `WHERE name LIKE '%华为%'` | 无法确定前缀 |
| 4 | OR 连接非索引列 | `WHERE id=1 OR name='xx'` | OR 两侧必须都有索引 |
| 5 | 联合索引不满足最左前缀 | `(a,b,c)` 查 `b,c` | 缺少最左列 |
| 6 | 优化器放弃索引 | 数据量小/区分度低 | 回表成本 > 全表扫描 |
| 7 | != / NOT IN | `WHERE status != 0` | 无法利用索引有序性 |
| 8 | 范围条件后的列 | `WHERE a>1 AND b=2` | 联合索引范围后失效 |

**📍 溯源定位**
- 文档位置：`docs/sql/索引测试与非法SQL拦截器测试.sql`
- 文档位置：`mall-Ai/docs/sql-mmp/01-single-table-operations.md`

---

### Q15. 什么是回表？什么是覆盖索引？怎么避免回表？

**📝 参考回答**

**回表**：通过二级索引找到主键，再根据主键回聚集索引取整行数据
```
二级索引(idx_user_id): user_id → 主键(order_id)
                                    │
                                    ▼ 回表
聚集索引(主键 order_id): order_id → 整行数据
```

**覆盖索引**：查询的列全部在索引中，无需回表
```sql
-- 有索引 idx_user_id(user_id)
SELECT order_id, user_id FROM order_info WHERE user_id = 123;
-- 查询列(order_id, user_id) 都在索引树中 → Using index，无需回表
```

**验证**：EXPLAIN 的 Extra 显示 `Using index` = 覆盖索引

**📍 溯源定位**
- 文档位置：`docs/sql/EXPLAIN执行计划详解.sql`

---

### Q16. 数据量 1000 万行的 order_info，分页查询 `LIMIT 9000000, 20` 为什么慢？怎么优化？

**📝 参考回答**

**慢的原因**：`LIMIT 9000000, 20` 需要扫描前 900 万行，只取最后 20 行，大量无效扫描。

**优化方案**：

```sql
-- 方案1：延迟关联（先查主键，再回表取数据）
SELECT o.*
FROM order_info o
JOIN (SELECT order_id FROM order_info ORDER BY create_time LIMIT 9000000, 20) t
  ON o.order_id = t.order_id;

-- 方案2：游标分页（基于上次位置，适合 app 无限滚动）
SELECT * FROM order_info
WHERE create_time < '2026-07-20 10:00:00'   -- 上次最后一条的位置
ORDER BY create_time DESC
LIMIT 20;

-- 方案3：用 ES（项目商品搜索就这么做的）
-- 深分页用 search_after 游标
```

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_order.sql`
- 代码位置：`mall-es-service/.../service/impl/SkuInfoServiceImpl.java`（ES search_after）

---

### Q17. 为什么要给 order_items 的 order_id 建索引？JOIN 性能怎么保证？

**📝 参考回答**

**原因**：`order_info` JOIN `order_items` 时，如果 order_items 没有 order_id 索引，就会全表扫描每个订单的商品——N 次全表扫描（Nested Loop），性能灾难。

```sql
EXPLAIN SELECT * FROM order_info o
JOIN order_items i ON o.order_id = i.order_id
WHERE o.user_id = 123;
```

**执行过程**：
1. user_id 走索引取出外层记录（驱动表）
2. 每条记录用 order_id 去 order_items 查（被驱动表走 idx_order_items_order_id）
3. type=ref，rows 很小

**实际表结构的索引**：
- `idx_order_items_order_id(order_id)` — 已建 ✅
- `idx_order_info_user_id(user_id)` — 已建 ✅

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_order.sql`（两个索引已经建好）

---

### Q18. pay_log 表的 order_id 为什么建唯一索引？

**📝 参考回答**

```sql
CREATE TABLE pay_log (
  id varchar(32) PRIMARY KEY,
  order_id varchar(64) NOT NULL,
  ...
  UNIQUE INDEX ux_pay_log(order_id)   -- 唯一索引！
);
```

**作用**：
1. **幂等关键**：一个订单只能有一条支付记录，数据库层面保证唯一（防重复支付/重复回调）
2. **加速查询**：根据订单号查支付记录走唯一索引，type=const，性能最高

**这就是支付幂等的数据库兜底**——Redis SETNX 是第一道，唯一索引是最后防线。

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_pay.sql`（UNIQUE INDEX ux_pay_log）
- 代码位置：`mall-pay-service/.../controller/AlipayController.java`（回调幂等）

---

## 第三部分：数据库设计与隔离（7题）

### Q19. 项目订单表为什么主键用 varchar(order_id) 而不是自增 id？

**📝 参考回答**

**真实表结构**：`order_id varchar(64) PRIMARY KEY`，值是雪花算法生成的（MyBatis-Plus `IdType.ASSIGN_ID` 或自定义）。

**原因**：
| 维度 | varchar 业务主键 | 自增 id |
|------|----------------|---------|
| 生成位置 | 应用层生成（雪花算法） | 数据库生成 |
| 分布式支持 | ✅ 多服务各自生成不冲突 | ❌ 需号段/雪花 |
| 安全性 | ✅ 订单号不暴露真实数量（竞品无法从 id 推断销量） | ❌ 自增易被爬取 |
| 分库分表 | ✅ 天然支持 | ❌ 需要全局 id 方案 |
| 索引性能 | 略差（字符串比较 > 数字） | 好 |

**项目选择**：电商场景订单号需要跨服务唯一 + 对外不暴露业务量 → 雪花算法 varchar 主键。

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_order.sql`（order_id varchar(64) NOT NULL PK）
- 代码位置：`mall-order-service/.../domain/entity/OrderInfo.java`

---

### Q20. 什么是事务隔离级别？项目按需应该选哪个？

**📝 参考回答**

**四个隔离级别**：

| 级别 | 脏读 | 不可重复读 | 幻读 |
|------|:----:|:--------:|:----:|
| 读未提交（READ UNCOMMITTED） | ✅ 有 | 有 | 有 |
| 读已提交（READ COMMITTED） | ❌ 无 | 有 | 有 |
| 可重复读（REPEATABLE READ） | ❌ 无 | ❌ 无 | ✅ 有（InnoDB 通过 MVCC+间隙锁解决） |
| 串行化（SERIALIZABLE） | ❌ 无 | ❌ 无 | ❌ 无 |

**项目选择**：MySQL InnoDB 默认 **REPEATABLE READ**（可重复读），InnoDB 通过 MVCC + 间隙锁（Next-Key Lock）**已经解决了幻读**，所以比常规理解的更安全。

**📍 溯源定位**
- 配置文件：各服务 `application.yml`（MyBatis-Plus 事务配置）
- 文档位置：`mall-Ai/docs/sql-mmp/00-introduction.md`

---

### Q21. 秒杀场景，`UPDATE seckill_goods SET store_count=store_count-1 WHERE id=? AND store_count>0` 为什么能防超卖？底层怎么保证的？

**📝 参考回答**

```sql
-- 原子 SQL：条件更新防超卖
UPDATE seckill_goods
SET store_count = store_count - 1
WHERE id = 5 AND store_count > 0;
-- 影响行数 = 1 → 扣减成功
-- 影响行数 = 0 → 库存不足
```

**底层原理**：
1. `WHERE store_count > 0` 让 UPDATE 先走行锁（锁定该行）
2. InnoDB 行锁串行化同一行的更新操作
3. 两个并发事务同时执行：**第二个必须等第一个提交**，此时 store_count 已被减为 0，条件不满足 → 返回 0 行

**这就是"乐观锁 + 行锁"的组合**，比 `SELECT ... FOR UPDATE` 性能好（只锁需要更新的行，且条件即校验）。

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_seckill.sql`（seckill_goods.store_count）
- 代码位置：`mall-seckill-service/.../service/impl/SeckillStockFlowServiceImpl.java`（乐观比较更新：`.eq(SeckillGoods::getStoreCount, dto.getBeforeStock())`）

---

### Q22. `SELECT ... FOR UPDATE` 行锁在什么时候用？项目里支付流程哪里用到了？

**📝 参考回答**

```sql
-- 事务内锁定订单行，防止同时被多个流程修改
START TRANSACTION;
SELECT * FROM order_info WHERE order_id = 'xxx' FOR UPDATE;
-- 业务校验（状态是否待付款）
UPDATE order_info SET status = 1 WHERE order_id = 'xxx';
COMMIT;
```

**适用场景**：
- 防并发修改同一行（支付回调 + 超时关单同时处理同一订单）
- 需要先读后写且保证原子性

**项目支付回调流程**：回调 → 查订单（FOR UPDATE 锁行）→ 校验状态 → 更新状态 → 提交

**⚠️ 注意**：
- 必须配合事务使用，用完即 COMMIT/ROLLBACK（否则锁不释放）
- **优先用条件 UPDATE（WHERE status=0）**，能避免的先避免显式锁

**📍 溯源定位**
- 代码位置：`mall-pay-service/.../service/IAlipayService.java`（支付回调事务）
- 代码位置：`mall-order-service/.../mapper/OrderInfoMapper.java`

---

### Q23. 项目里的逻辑删除是怎么实现的？为什么不物理删除？

**📝 参考回答**

**项目实现**（MyBatis-Plus 逻辑删除）：
- user_info 表有 `deleted` 字段（0-正常、1-已删除）
- 实体类 `@TableLogic` 注解
- 删除：`UPDATE user_info SET deleted=1 WHERE id=?`（改标记不删数据）
- 查询：MP 自动追加 `WHERE deleted=0`

```sql
-- 物理删除
DELETE FROM user_info WHERE id = 1;

-- 逻辑删除（项目实际执行）
UPDATE user_info SET deleted = 1 WHERE id = 1;
```

**为什么不物理删除**：
1. **数据可恢复**：误删可恢复（电商场景订单/用户数据审计）
2. **保留关联**：订单等表外键引用用户，物理删除会破坏引用完整性
3. **统计分析**：历史数据用于对账、风控

**代价**：每个查询都要过滤 deleted=0，且需要唯一索引时注意 deleted 参与（唯一约束要带 deleted 或采用特殊值）

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_user.sql`（user_info.deleted 字段）
- 代码位置：`mall-common/.../config/MyBatisPlusConfig.java`（自动填充 deleted=0）

---

### Q24. 数据量大之后，商品库怎么分库分表？路由键选什么？

**📝 参考回答**

**演进路线**：
```
单库单表 → 读写分离 → 垂直分库（按业务分 shop_goods/shop_order/shop_user）
         → 水平分表（单表>千万级）→ 分库分表（Sharding-JDBC）
```

**项目现状**：已经是垂直分库（5 个库：shop_user、shop_goods、shop_order、shop_pay、shop_seckill）✅

**将来水平分表设计**：
```sql
-- 订单表按 user_id 分片（用户维度的查询最多）
-- hash(user_id) % 4 → order_info_0 / order_info_1 / order_info_2 / order_info_3

-- 配置（Sharding-JDBC）
spring:
  shardingsphere:
    sharding:
      tables:
        order_info:
          actual-data-nodes: ds$->{0..1}.order_info_$->{0..3}
          table-strategy:
            inline:
              sharding-column: user_id
              algorithm-expression: order_info_$->{user_id % 4}
```

**路由键选择原则**：按**最高频查询条件**选——用户下单查"我的订单"频率最高 → 按 user_id 分片。但要接受跨分片查询（如管理员按时间查所有订单）需要聚合。

**📍 溯源定位**
- 表结构：`docs/db-sql/`（5 个库分库设计已落地）

---

### Q25. 订单库和支付库为什么要分库？分布式事物怎么处理？

**📝 参考回答**

**分库原因**：
| 维度 | 说明 |
|------|------|
| 业务独立 | 订单服务和支付服务独立团队/独立部署 |
| 数据库性能 | 支付流水高频写入（每秒上万），不能和订单读混在一起 |
| 数据安全 | 支付数据敏感，权限隔离（支付库只支付服务可访问） |
| 故障隔离 | 支付库挂了不影响订单查询 |

**跨库事务**（订单 + 支付）解决方式：
1. **Seata AT**：`@GlobalTransactional` 跨库强一致
2. **MQ 最终一致**：订单服务发"支付成功"消息，支付服务消费写流水（本项目 `pay_log` + 回调）
3. **对账兜底**：定时任务核对订单 payment_time 和 pay_log

**项目实际**：订单状态更新在订单服务（Seata 事务），支付流水写入在支付服务（MQ + 幂等 + 对账）。

**📍 溯源定位**
- 表结构：`docs/db-sql/shop_order.sql` + `shop_pay.sql`
- 代码位置：`mall-consumer-service/.../handler/OrderPaymentCallbackVerifyHandler.java`（支付回调校验）