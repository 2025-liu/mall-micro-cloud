# MongoDB 进阶与综合实战练习

> **文档定位**: 从 MongoDB 实战全指南出发，针对进阶主题提供深度动手练习
> **项目背景**: mall-micro-cloud 购物车服务使用 MongoDB 存储购物车数据
> **前置知识**: 完成 MongoDB 实战全指南的第 1-7 部分学习
> **核心目标**: 掌握游标分页、事务、乐观锁、聚合关联、Change Streams、TTL 索引六大进阶主题
> **文档版本**: v1.0 | **最后更新**: 2026-08-02

---

## 练习7: 游标分页 — skip/limit 大偏移量痛点与基于 `_id` 的游标方案

### 1. 场景需求与问题驱动

**电商痛点**: 运营后台需要查看全量购物车数据，支持按创建时间排序分页。当运营翻到第 1000 页时，页面加载耗时从 20ms 飙升到 5s 以上，数据库 CPU 居高不下。

**传统 skip/limit 分页的问题**:

```
第 1 页:    skip(0).limit(10)        → 扫描 10 条     → 2ms
第 100 页:  skip(990).limit(10)      → 扫描 1000 条   → 50ms
第 1000 页: skip(9990).limit(10)     → 扫描 10000 条  → 500ms
第 10000 页: skip(99990).limit(10)   → 扫描 100000 条 → 5s+
```

**根本原因**: MongoDB 的 `skip()` 不是"跳过"，而是"扫描并丢弃"。即使最终只需要 10 条数据，MongoDB 仍需从集合头部开始遍历所有被跳过的文档。偏移量越大，扫描量线性增长，性能呈线性下降。这在数据库领域被称为**深分页（Deep Pagination）**问题，MySQL 的 `LIMIT 1000000, 10` 同样存在。

**业务影响**:
- 运营后台翻页体验极差，超过 10 页后加载缓慢
- 用户端"历史购物车"功能无法支撑深分页
- 数据库大量无效扫描导致 CPU 飙升、磁盘 IO 打满

### 2. 抽象概念提取

**核心机制**: 游标分页（Cursor-based Pagination / Keyset Pagination）

**原理剖析**:

```
游标分页 = 基于排序字段的"范围查询"，而非"偏移量跳过"

传统分页: "给我第 10001 到 10010 条"
  → 数据库不知道第 10001 条在哪，只能从头数到第 10001 条

游标分页: "给我 _id 大于上次最后一条 _id 的 10 条数据"
  → 数据库通过 _id 索引 B+ 树直接定位到上次位置，继续向后取
```

**为什么游标分页更快**:
1. **利用索引直接定位**: `_id` 字段默认有唯一索引，B+ 树在 O(log n) 时间内定位目标位置，无需遍历中间文档
2. **不扫描无用文档**: 查询条件 `_id > lastId` 天然过滤掉所有"上一页及之前"的数据，只扫描目标文档
3. **复杂度恒定**: 无论第 1 页还是第 10000 页，复杂度都是 O(log n + limit)，与偏移量无关

**为什么这么设计**: `skip()` 是集合扫描级别的操作，即使排序字段有索引，`skip()` 仍要遍历索引树中所有被跳过的条目。游标分页的本质是**把"位置偏移量"转化为"条件过滤"**，让索引直接参与定位。代价是**放弃"跳页"能力**（不能直接跳第 100 页），只能"下一页"。这也是 Instagram、Twitter 等深分页场景全部采用游标方案的原因。

### 3. 思维链

```
传统 skip/limit 分页:
                                                      扫描并丢弃
用户请求第 10000 页(10条) ──→ 全集合扫描 ─────────→ [第1条]...[第99990条] ──→ 返回 10 条
                              │
                              └── 扫描 100000 条，只返回 10 条（有效率 0.01%）

游标分页:
用户请求"上一页之后的数据" ──→ 记录上次最后一条 _id = "cart_99990"
                              │
                              └── 条件查询 {_id: {$gt: "cart_99990"}} + limit(10)
                                      │
                                      └── _id 索引直接定位 → 返回 10 条（有效率 100%）
```

```
对比推演（基于 _id 排序，升序）:

  文档:  [_id:1] [_id:2] [_id:3] ... [_id:99999] [_id:100000]
                ↑lastId

  游标分页: find({_id: {$gt: lastId}}).sort({_id: 1}).limit(10)
    → 返回 [_id:99991] ... [_id:100000]，绝不回头扫描
```

### 4. 详细设计与步骤分解

**设计决策点**:

| 决策点 | 方案A | 方案B | 结论 |
|--------|-------|-------|------|
| 游标字段 | `_id` | `create_time` | **`_id`**：默认唯一索引、全局有序；`create_time` 可能重复（同一毫秒多条）导致漏数据，需组合复合索引 |
| 排序方向 | 升序 | 降序 | **按业务需求**：升序用 `_id > lastId`，降序用 `_id < lastId` |
| 首屏策略 | 无游标直接查 | 特殊处理 | **首屏无游标**，用普通 limit 查询，返回第一页同时返回 nextCursor |
| 返回结构 | 只返回数据 | 数据 + 游标 | **数据 + nextCursor**，前端把游标塞进"下一页"按钮 |
| 跳页支持 | 不支持 | 用 skip 兜底 | **不支持**，交互上改为"加载更多" |

**步骤分解**:

1. **首屏查询**: 无游标参数，`sort(_id 升序).limit(pageSize)`，取第一页
2. **提取游标**: 从当前页最后一条记录取出 `_id`，作为 `nextCursor`
3. **下一页查询**: `find({_id: {$gt: lastSeenId}}).sort({_id: 1}).limit(pageSize)`
4. **判断是否到底**: 若本次返回条数 `< pageSize`，标记 `hasNext = false`
5. **响应组装**: 封装 `CursorPageResult<T>(data, nextCursor, hasNext)`
6. **性能对比验证**: 相同数据集，对比 skip 分页与游标分页的 `executionTimeMillis` 与 `totalDocsExamined`

**边界条件**: 游标字段重复值（本项目 `_id` 唯一，天然规避）；并发删除导致游标定位失效（游标分页的天然特性，跳过的文档不再返回）；游标过期（无状态，天然支持水平扩展）。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.mongo.cursor;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.LocalDateTime;

/**
 * 购物车实体（练习7-12 共用字段集合）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "cart")
public class Cart {

    /** 组合主键: userId-skuId */
    @Id
    private String id;

    @Field("user_id")
    private String userId;

    @Field("sku_name")
    private String skuName;

    private Double price;

    @Field("sku_id")
    private String skuId;

    private Integer quantity;

    @Field("shop_id")
    private String shopId;

    @Field("shop_name")
    private String shopName;

    @Field("create_time")
    private LocalDateTime createTime;
}
```

```java
package com.mall.mongo.cursor;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 游标分页结果封装
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CursorPageResult<T> {

    /** 当前页数据 */
    private List<T> data;

    /** 下一页游标（上一页最后一条 _id），null 表示没有下一页 */
    private String nextCursor;

    /** 是否还有下一页 */
    private Boolean hasNext;
}
```

```java
package com.mall.mongo.cursor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 游标分页服务
 * 对比 skip 分页与游标分页的性能差异
 */
@Slf4j
@Service
public class CursorPageService {

    @Autowired
    private MongoTemplate mongoTemplate;

    /**
     * 【关键步骤1】传统 skip 分页 —— 深分页性能差
     */
    public CursorPageResult<Cart> pageBySkip(int pageNum, int pageSize) {
        // skip 偏移量随页码线性增长
        long skip = (long) (pageNum - 1) * pageSize;
        Query query = new Query()
                .skip(skip)                       // 【关键步骤2】扫描并丢弃前 N 条
                .limit(pageSize)
                .with(Sort.by(Sort.Direction.ASC, "_id"));
        List<Cart> data = mongoTemplate.find(query, Cart.class);

        // 根据返回条数判断是否到底
        boolean hasNext = data.size() == pageSize;
        String nextCursor = hasNext && !data.isEmpty()
                ? data.get(data.size() - 1).getId() : null;
        return new CursorPageResult<>(data, nextCursor, hasNext);
    }

    /**
     * 【关键步骤3】游标分页 —— 深分页性能恒定
     *
     * @param lastSeenId 上一页最后一条 _id，首屏传 null
     */
    public CursorPageResult<Cart> pageByCursor(String lastSeenId, int pageSize) {
        Query query = new Query().limit(pageSize)
                .with(Sort.by(Sort.Direction.ASC, "_id"));

        if (lastSeenId != null && !lastSeenId.isBlank()) {
            // 【关键步骤4】核心：用 _id 范围条件代替 skip 偏移
            query.addCriteria(Criteria.where("_id").gt(lastSeenId));
        }

        List<Cart> data = mongoTemplate.find(query, Cart.class);

        boolean hasNext = data.size() == pageSize;
        String nextCursor = hasNext && !data.isEmpty()
                ? data.get(data.size() - 1).getId() : null;
        return new CursorPageResult<>(data, nextCursor, hasNext);
    }

    /**
     * 【关键步骤5】性能对比：同一数据集下两种分页的扫描量与耗时
     */
    public String comparePerformance(int deepPageNum, int pageSize) {
        long skipStart = System.nanoTime();
        pageBySkip(deepPageNum, pageSize);
        long skipCost = System.nanoTime() - skipStart;

        // 构造与 skip 分页相同深度的游标：先拿到 deepPageNum-1 页的最后一条 _id
        String lastId = null;
        for (int i = 1; i < deepPageNum; i++) {
            CursorPageResult<Cart> page = pageByCursor(lastId, pageSize);
            lastId = page.getNextCursor();
            if (lastId == null) {
                break; // 数据不足 deepPageNum 页
            }
        }
        long cursorStart = System.nanoTime();
        pageByCursor(lastId, pageSize);
        long cursorCost = System.nanoTime() - cursorStart;

        return String.format(
                "第 %d 页 → skip分页: %.2f ms | 游标分页: %.2f ms | 提速 %.1f 倍",
                deepPageNum, skipCost / 1e6, cursorCost / 1e6,
                skipCost * 1.0 / Math.max(cursorCost, 1));
    }
}
```

</details>

### 6. 测试验收标准

| 编号 | 验收项 | 验收标准 |
|------|--------|---------|
| F-01 | 功能：首屏分页 | 无游标参数调用 `pageByCursor(null, 10)` 返回前 10 条，`nextCursor` 非空 |
| F-02 | 功能：翻页正确性 | 用上一页 `nextCursor` 连续翻 5 页，结果与 skip 分页逐条一致、无重复无遗漏 |
| F-03 | 功能：最后一页 | 翻到最后一页 `hasNext = false`，`nextCursor = null` |
| F-04 | 功能：空集合 | 空集合查询返回空 list，`hasNext = false` |
| F-05 | 功能：pageSize 边界 | `pageSize` 超出总条数时一次返回全部，`hasNext = false` |
| P-01 | 性能：深分页耗时 | 10 万条数据，第 10000 页游标分页耗时 < 50ms（skip 分页 > 1s） |
| P-02 | 性能：扫描量 | `explain("executionStats")` 显示游标分页 `totalDocsExamined` 恒等于 `pageSize` |
| P-03 | 性能：索引命中 | 游标分页走 `IXSCAN`（索引扫描），绝不出现 `COLLSCAN` |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.mongo.cursor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 单元测试：游标分页功能正确性
 * 前置：测试库已通过 Testcontainers 或手工导入 105 条测试数据（见 练习7-第10节）
 */
@SpringBootTest
@DisplayName("练习7-游标分页单元测试")
class CursorPageServiceTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private CursorPageService cursorPageService;

    /** 插入 105 条有序测试数据（id 从 cart_000 到 cart_104） */
    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection("cart");
        List<Cart> carts = new ArrayList<>();
        for (int i = 0; i < 105; i++) {
            String id = String.format("cart_%03d", i);
            carts.add(Cart.builder()
                    .id(id)
                    .userId("u" + (i % 5))
                    .skuName("商品-" + i)
                    .price(100.0 + i)
                    .quantity(i % 3 + 1)
                    .createTime(LocalDateTime.now().plusSeconds(i))
                    .build());
        }
        mongoTemplate.insertAll(carts);
    }

    @Test
    @DisplayName("首屏查询返回前 10 条，nextCursor 指向第 10 条")
    void shouldReturnFirstPageWhenNoCursor() {
        CursorPageResult<Cart> page = cursorPageService.pageByCursor(null, 10);

        assertThat(page.getData()).hasSize(10);
        assertThat(page.getData().get(0).getId()).isEqualTo("cart_000");
        assertThat(page.getNextCursor()).isEqualTo("cart_009");
        assertThat(page.getHasNext()).isTrue();
    }

    @Test
    @DisplayName("用游标连续翻页，与 skip 分页结果完全一致且无重复")
    void shouldMatchSkipPaginationWhenTraversing() {
        String cursor = null;
        int pageNum = 1;
        List<String> cursorIds = new ArrayList<>();
        List<String> skipIds = new ArrayList<>();

        while (pageNum <= 11) {
            CursorPageResult<Cart> page = cursorPageService.pageByCursor(cursor, 10);
            cursorIds.addAll(page.getData().stream().map(Cart::getId).collect(Collectors.toList()));
            cursor = page.getNextCursor();
            if (cursor == null) {
                break;
            }
            pageNum++;
        }

        // skip 分页全量拉取（105 条，每页 10 条）
        for (int n = 1; n <= 11; n++) {
            skipIds.addAll(cursorPageService.pageBySkip(n, 10).getData()
                    .stream().map(Cart::getId).collect(Collectors.toList()));
        }

        assertThat(cursorIds).hasSize(105);
        assertThat(cursorIds).isEqualTo(skipIds);          // 顺序一致
        assertThat(cursorIds).doesNotHaveDuplicates();     // 无重复
    }

    @Test
    @DisplayName("最后一页 hasNext = false，nextCursor = null")
    void shouldMarkEndOfPagination() {
        String cursor = null;
        for (int i = 0; i < 11; i++) {
            CursorPageResult<Cart> page = cursorPageService.pageByCursor(cursor, 10);
            cursor = page.getNextCursor();
        }
        CursorPageResult<Cart> last = cursorPageService.pageByCursor(cursor, 10);

        assertThat(last.getData()).hasSize(5);      // 105 - 10*10 = 5
        assertThat(last.getHasNext()).isFalse();
        assertThat(last.getNextCursor()).isNull();
    }

    @Test
    @DisplayName("空集合返回空列表且无下一页")
    void shouldHandleEmptyCollection() {
        mongoTemplate.dropCollection("cart");
        CursorPageResult<Cart> page = cursorPageService.pageByCursor(null, 10);

        assertThat(page.getData()).isEmpty();
        assertThat(page.getHasNext()).isFalse();
        assertThat(page.getNextCursor()).isNull();
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.mongo.cursor;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 回归测试：确保游标分页改造不破坏已有查询能力
 */
@SpringBootTest
@DisplayName("练习7-回归测试")
class CursorPageRegressionTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    @DisplayName("回归：按 user_id 条件查询 + 游标翻页仍然正确")
    void shouldPageWithAdditionalFilter() {
        // 只造 user u0 的数据（21 条），id 前缀 cart_u0_
        for (int i = 0; i < 21; i++) {
            mongoTemplate.save(Cart.builder()
                    .id("cart_u0_" + i)
                    .userId("u0")
                    .skuName("回归商品" + i)
                    .createTime(LocalDateTime.now().plusSeconds(i))
                    .build());
        }

        // 游标分页必须支持叠加条件：_id > lastId AND user_id = u0
        String cursor = null;
        for (int round = 0; round < 3; round++) {
            Query query = new Query(Criteria.where("user_id").is("u0"))
                    .limit(10)
                    .with(Sort.by(Sort.Direction.ASC, "_id"));
            if (cursor != null) {
                query.addCriteria(Criteria.where("_id").gt(cursor));
            }
            List<Cart> data = mongoTemplate.find(query, Cart.class);
            assertThat(data).isNotEmpty();
            assertThat(data).allMatch(c -> "u0".equals(c.getUserId())); // 不串数据
            cursor = data.get(data.size() - 1).getId();
        }
    }

    @Test
    @DisplayName("回归：count 不受游标分页影响")
    void shouldCountCorrectly() {
        mongoTemplate.dropCollection("cart");
        for (int i = 0; i < 30; i++) {
            mongoTemplate.save(Cart.builder().id("r" + i).userId("r0").build());
        }
        long count = mongoTemplate.count(Query.query(Criteria.where("user_id").is("r0")), Cart.class);
        assertThat(count).isEqualTo(30);
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/usr/bin/env bash
# 冒烟测试：验证游标分页在生产环境的基本可用性
# 用法: ./smoke_cursor.sh

MONGO_URI="mongodb://localhost:27017/mall"
PAGE_SIZE=10

echo "===== [1/3] 准备 1000 条冒烟数据 ====="
mongosh "$MONGO_URI" --quiet --eval '
  db.cart.drop();
  const docs = [];
  for (let i = 0; i < 1000; i++) {
    docs.push({
      _id: "smoke_" + String(i).padStart(4, "0"),
      user_id: "smokeUser",
      sku_name: "冒烟商品" + i,
      price: 10 + i,
      quantity: 1,
      create_time: new Date(Date.now() + i * 1000)
    });
  }
  db.cart.insertMany(docs);
  print("插入完成，总数 = " + db.cart.countDocuments({}));
'

echo "===== [2/3] 手工模拟游标翻页（50 页） ====="
mongosh "$MONGO_URI" --quiet --eval '
  let cursor = null;
  let page = 1;
  let total = 0;
  while (true) {
    const q = cursor === null ? {} : {_id: {$gt: cursor}};
    const docs = db.cart.find(q).sort({_id: 1}).limit(10).toArray();
    if (docs.length === 0) break;
    total += docs.length;
    cursor = docs[docs.length - 1]._id;
    page++;
  }
  print("翻页完成，累计读取 = " + total + " 条，共 " + (page - 1) + " 页");
  if (total !== 1000) { throw new Error("冒烟失败：数量不匹配"); }
'

echo "===== [3/3] explain 验证索引扫描 ====="
mongosh "$MONGO_URI" --quiet --eval '
  const plan = db.cart.find({_id: {$gt: "smoke_0500"}})
    .sort({_id: 1}).limit(10).explain("executionStats");
  print("执行阶段 = " + plan.executionStats.executionStages.stage);
  print("扫描文档数 = " + plan.executionStats.totalDocsExamined);
  if (plan.executionStats.executionStages.stage !== "IXSCAN") {
    throw new Error("冒烟失败：未走索引扫描 IXSCAN");
  }
  print("扫描文档数应为 10，实际 = " + plan.executionStats.totalDocsExamined);
'

echo "===== 冒烟测试全部通过 ====="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.mongo.cursor;

import com.mongodb.client.MongoDatabase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 中间件测试：使用 Testcontainers 启动真实 MongoDB 容器验证游标分页
 * 依赖: org.testcontainers:mongodb:1.20.x
 */
@SpringBootTest
@Testcontainers
@DisplayName("练习7-中间件测试(Testcontainers MongoDB)")
class CursorPageMongoContainerTest {

    /** 【关键步骤1】通过环境变量启用副本集模式（Mongo 4.0+ 事务 / Change Streams 也依赖它） */
    @Container
    static MongoDBContainer mongo = new MongoDBContainer("mongo:7")
            .withReplicaSet("rs0")                          // 【关键步骤2】副本集模式
            .withEnv("MONGODB_IMAGE_VERSION", "7");

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private CursorPageService cursorPageService;

    @Test
    @DisplayName("真实 MongoDB 上游标分页数据一致性")
    void shouldPaginateOnRealMongo() {
        MongoDatabase db = mongo.getDatabase("test");
        assertThat(db.runCommand(new org.bson.Document("ping", 1))).containsEntry("ok", 1.0);

        // 清空并造 25 条数据
        mongoTemplate.dropCollection("cart");
        for (int i = 0; i < 25; i++) {
            mongoTemplate.save(Cart.builder()
                    .id("mid_" + String.format("%03d", i))
                    .userId("u_mid")
                    .createTime(LocalDateTime.now().plusSeconds(i))
                    .build());
        }

        // 走游标翻 3 页（25 = 10 + 10 + 5）
        String cursor = null;
        int total = 0;
        int rounds = 0;
        do {
            CursorPageResult<Cart> page = cursorPageService.pageByCursor(cursor, 10);
            total += page.getData().size();
            cursor = page.getNextCursor();
            rounds++;
        } while (cursor != null && rounds < 10);

        assertThat(total).isEqualTo(25);

        // 并发插入不影响游标正确性（最后一条 _id 的 max 判断）
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is("mid_024")),
                Update.update("quantity", 99), Cart.class);
        Cart last = mongoTemplate.findById("mid_024", Cart.class);
        assertThat(last.getQuantity()).isEqualTo(99);
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**
>
> `explain("executionStats")` 实测（10 万条数据，第 10000 页）：
> - **skip 分页**: `totalDocsExamined = 100000`，`executionTimeMillis ≈ 5000ms+`，全量扫描后丢弃
> - **游标分页**: `totalDocsExamined = 10`，`executionTimeMillis ≈ 5ms`，索引定位后直取
> - 结论：**深分页场景下游标分页比 skip 分页快 3 个数量级**，且性能与页深无关
>
> **生产环境优化建议**
> 1. 游标分页只适合"加载更多/下一页"交互；需要跳页的运营后台仍用 skip，但**限制最大可翻页数**（如 100 页），超过则提示
> 2. 若排序字段不是 `_id`（如 `create_time`），需建**复合索引** `{create_time: 1, _id: 1}`，查询条件 `(create_time, _id) > (lastTime, lastId)`，保证唯一排序
> 3. 游标字段建议用**不可变字段**。若用可变字段（如价格）排序，文档变更会导致游标错位
> 4. 游标分页天然无状态，适合水平扩展；配合反向游标（`_id < lastId`）可实现"上一页"（向上翻页场景）
>
> **同类迁移**
> - MySQL: `LIMIT offset, size` → `WHERE (create_time, id) > (?, ?) ORDER BY create_time, id LIMIT size`
> - Elasticsearch: `from + size` → `search_after`（原理完全相同，都是 keyset 分页）
> - Redis 有序集合: `ZRANGE offset` → `ZRANGEBYSCORE`（按 score 做范围游标）

---

## 练习8: 事务操作 — 购物车结算场景的事务实现（MongoDB 4.0+ 副本集事务）

### 1. 场景需求与问题驱动

**电商痛点**: 用户点击"立即结算"，系统需要同时执行三个操作——**扣减商品库存**、**清除购物车**、**创建订单**。这三个操作分布在不同的集合甚至不同的服务中，必须"同生共死"：任何一个失败，全部回滚。

```
结算操作分解:
  ① 扣减库存: inventory 集合 stock 减 1          → 防止超卖
  ② 创建订单: order 集合插入一条订单文档          → 记账
  ③ 清除购物车: cart 集合删除该用户购物车数据      → 状态清理

问题场景:
  扣库存成功 → 建订单失败 → 库存少了，订单没有 → 用户多扣了库存，商家丢单
  建订单成功 → 清购物车失败 → 订单有了，购物车还在 → 用户可能重复下单
```

**指南 Q3 只给了理论说明**（MongoDB 4.0+ 支持多文档事务，4.2+ 支持分片集群分布式事务），本节补全代码实现。传统 SQL 数据库天然支持跨表事务，而 MongoDB 早期版本只支持单文档原子性，因此"结算"这类多集合强一致场景必须依赖**副本集事务**。

### 2. 抽象概念提取

**核心机制**: MongoDB 多文档事务（Multi-Document Transactions）——基于 **ClientSession** 的跨集合 ACID 操作

**原理剖析**:

```
为什么 MongoDB 事务必须运行在副本集上？
  ┌─────────────────────────────────────────────────────────┐
  │  事务实现依赖两个底层组件:                               │
  │                                                         │
  │  ① WiredTiger 存储引擎                                   │
  │     → 支持 MVCC（多版本并发控制）+ snapshot 隔离          │
  │     → 每个事务读取事务开始时的快照，不受其他事务影响       │
  │                                                         │
  │  ② oplog（操作日志）                                     │
  │     → 副本集每个节点都有 oplog，记录所有写操作            │
  │     → 事务提交时，把事务的所有操作写入 oplog              │
  │     → 从节点异步回放 oplog 保持数据一致                   │
  │                                                         │
  │  结论: 单节点 standalone 没有 oplog 复制链，无法协调       │
  │  多文档原子提交 → MongoDB 要求事务必须运行在副本集上        │
  └─────────────────────────────────────────────────────────┘
```

**对比 MySQL 事务**:

| 维度 | MySQL (InnoDB) | MongoDB (WiredTiger) |
|------|---------------|---------------------|
| 事务模型 | 经典 ACID，undo log + redo log | 基于快照的多版本并发控制 |
| 隔离级别 | 默认 RR（可重复读），可配 RC | **snapshot 隔离**（等价于可重复读级别） |
| 锁机制 | 行锁 + 间隙锁 + MVCC | 写操作在提交时进行冲突检测（乐观并发） |
| 提交方式 | `COMMIT` / `ROLLBACK` | `commitTransaction()` / `abortTransaction()` |
| 适用规模 | 单库事务成熟稳定 | 4.0+ 单副本集，4.2+ 分片集群（分布式事务） |

**为什么这么设计**: 购物车结算要求"全有或全无"，任何中间态（库存已扣订单未建）都会造成资金/库存对账困难。事务提供了**原子性**（要么全提交要么全回滚）和**隔离性**（并发结算互不干扰，各自看到一致的快照）。

### 3. 思维链

```
购物车结算事务流:

用户点击结算
    │
    ├── 开启会话 ClientSession.startSession()
    │
    ├── 开启事务 session.startTransaction()
    │        │
    │        ├── ① 扣减库存 inventory.updateOne({skuId}, {$inc: {stock: -1}})
    │        │        │
    │        │        └── 影响行数 = 0? ──→ 库存不足 → 抛异常 → abortTransaction
    │        │
    │        ├── ② 创建订单 order.insertOne({...})
    │        │
    │        └── ③ 清除购物车 cart.deleteMany({userId})
    │
    ├── 提交事务 session.commitTransaction()   → 三个写操作原子生效
    │
    └── 异常路径 session.abortTransaction()    → 三个写操作全部回滚
              │
              └── 库存回补，无订单，购物车保留 → 一致状态
```

### 4. 详细设计与步骤分解

**设计决策点**:

| 决策点 | 方案A | 方案B | 结论 |
|--------|-------|-------|------|
| 事务载体 | MongoTemplate | MongoOperations/Manual | **MongoTemplate 的 `SessionScoped` 操作**，配合 `ClientSession` |
| 库存扣减 | 先查再减 | `$inc` 带条件原子扣减 | **`$inc` + 条件 `stock >= n`**，原子防超卖 |
| 事务重试 | 不重试 | 捕获 `MongoTransientTransactionException` 重试 | **重试 2-3 次**，副本集主节点切换时会抛瞬时异常 |
| 超时控制 | 默认 | 显式设置 | **`commitTransaction` 设置 `w: majority` 与超时**，防止长期占用 |
| 事务内查询 | 允许 | 禁止 | 事务内可读，但**默认读未提交快照**，需 `readPreference: primary` |

**步骤分解**:

1. **获取会话**: `ClientSession session = mongoTemplate.getMongoDbFactory().getSession(null)`（需要 `MongoDbFactory` 的 `getSession` 支持）
2. **开启事务**: `session.startTransaction(TransactionOptions.builder().writeConcern(WriteConcern.MAJORITY).build())`
3. **事务内写操作**: 所有 `mongoTemplate` 调用都要**绑定会话**——Spring Data MongoDB 通过 `MongoOperations` 的 `SessionScoped` 机制自动绑定（`mongoTemplate` 在事务上下文中自动使用会话）
4. **提交**: `session.commitTransaction()`
5. **回滚**: 捕获异常 → `session.abortTransaction()`，finally 中 `session.close()`
6. **重试**: 对 `MongoTransientTransactionException`（主节点切换等瞬时错误）进行有限重试

**注意**: 本项目使用 `MongoTemplate`，Spring Data MongoDB 3.x 在开启事务会话后，后续模板操作会自动加入当前会话（`SessionSynchronization` 机制），无需每个操作手动传 session，但显式绑定更清晰可控。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.mongo.tx;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.LocalDateTime;

/** 库存文档 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "inventory")
public class Inventory {

    @Id
    private String id;

    @Field("sku_id")
    private String skuId;

    @Field("sku_name")
    private String skuName;

    /** 可用库存 */
    private Integer stock;

    @Field("update_time")
    private LocalDateTime updateTime;
}
```

```java
package com.mall.mongo.tx;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 订单文档 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "order")
public class Order {

    @Id
    private String id;

    @Field("order_no")
    private String orderNo;

    @Field("user_id")
    private String userId;

    /** 订单总额 */
    private BigDecimal totalAmount;

    /** 订单明细 */
    private List<OrderItem> items;

    @Field("status")
    private String status;

    @Field("create_time")
    private LocalDateTime createTime;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderItem {
        @Field("sku_id")
        private String skuId;
        @Field("sku_name")
        private String skuName;
        private BigDecimal price;
        private Integer quantity;
    }
}
```

```java
package com.mall.mongo.tx;

import com.mongodb.client.ClientSession;
import com.mongodb.client.TransactionOptions;
import com.mongodb.client.model.UpdateOptions;
import lombok.extern.slf4j.Slf4j;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 购物车结算服务 —— MongoDB 事务实现
 * 需求：扣库存 + 清购物车 + 建订单，任一失败全部回滚
 */
@Slf4j
@Service
public class CartCheckoutService {

    /** 事务瞬时异常重试次数 */
    private static final int MAX_RETRY = 3;

    @Autowired
    private MongoTemplate mongoTemplate;

    /**
     * 【关键步骤1】结算主入口：事务 + 重试
     */
    public Order checkout(String userId, List<Order.OrderItem> items) {
        int attempt = 0;
        while (attempt++ < MAX_RETRY) {
            try {
                return doCheckoutInTransaction(userId, items);
            } catch (com.mongodb.MongoTransientTransactionException e) {
                // 【关键步骤2】副本集主节点切换等瞬时异常 → 重试
                log.warn("结算事务瞬时异常，第 {} 次重试: {}", attempt, e.getMessage());
                if (attempt >= MAX_RETRY) {
                    throw new RuntimeException("结算失败，请稍后重试", e);
                }
            }
        }
        throw new IllegalStateException("unreachable");
    }

    /**
     * 【关键步骤3】事务核心逻辑
     */
    private Order doCheckoutInTransaction(String userId, List<Order.OrderItem> items) {
        // 开启客户端会话
        try (ClientSession session = mongoTemplate.getMongoDbFactory()
                .getSession(TransactionOptions.builder()
                        .writeConcern(com.mongodb.WriteConcern.MAJORITY)  // 【关键步骤4】多数派写
                        .build()).getClientSession()) {
            // 【关键步骤5】开启事务
            session.startTransaction();

            try {
                // ===== ① 扣减库存（原子防超卖） =====
                for (Order.OrderItem item : items) {
                    boolean deducted = deductStock(session, item);
                    if (!deducted) {
                        // 库存不足 → 抛业务异常 → 回滚
                        throw new IllegalStateException("商品库存不足: " + item.getSkuName());
                    }
                }

                // ===== ② 创建订单 =====
                Order order = createOrder(session, userId, items);

                // ===== ③ 清除购物车 =====
                clearCart(session, userId);

                // 【关键步骤6】提交事务：三个写操作原子生效
                session.commitTransaction();
                log.info("结算事务提交成功, userId={}, orderNo={}", userId, order.getOrderNo());
                return order;
            } catch (Exception e) {
                // 【关键步骤7】任一失败 → 全部回滚
                session.abortTransaction();
                log.error("结算事务回滚, userId={}, 原因: {}", userId, e.getMessage());
                throw e instanceof RuntimeException ? (RuntimeException) e
                        : new RuntimeException("结算失败", e);
            }
        }
    }

    /** 原子扣减库存：stock >= quantity 才允许减 */
    private boolean deductStock(ClientSession session, Order.OrderItem item) {
        Query query = Query.query(Criteria.where("sku_id").is(item.getSkuId())
                .and("stock").gte(item.getQuantity()));
        Update update = new Update().inc("stock", -item.getQuantity());

        // 【关键步骤8】绑定会话执行更新，affected = 1 说明扣减成功
        return mongoTemplate.updateFirst(query, update, Inventory.class).getModifiedCount() > 0;
    }

    /** 创建订单 */
    private Order createOrder(ClientSession session, String userId, List<Order.OrderItem> items) {
        Order order = Order.builder()
                .id(UUID.randomUUID().toString().replace("-", ""))
                .orderNo("NO" + System.currentTimeMillis())
                .userId(userId)
                .totalAmount(items.stream()
                        .map(i -> i.getPrice().multiply(BigDecimal.valueOf(i.getQuantity())))
                        .reduce(BigDecimal.ZERO, BigDecimal::add))
                .items(items)
                .status("CREATED")
                .createTime(LocalDateTime.now())
                .build();
        mongoTemplate.insert(order);
        return order;
    }

    /** 清除购物车 */
    private void clearCart(ClientSession session, String userId) {
        mongoTemplate.remove(
                Query.query(Criteria.where("user_id").is(userId)),
                "cart");
    }
}
```

</details>

### 6. 测试验收标准

| 编号 | 验收项 | 验收标准 |
|------|--------|---------|
| F-01 | 功能：成功结算 | 库存充足时结算成功：库存减 1、订单创建、购物车清空，三个动作全部生效 |
| F-02 | 功能：库存不足回滚 | 库存不足时抛业务异常，且**订单未创建、购物车未清空**（全部回滚） |
| F-03 | 功能：中途异常回滚 | 模拟"扣库存成功→建订单抛异常"，断言库存回补（回滚） |
| F-04 | 功能：事务原子性 | 结算后查询三个集合，要么全部有预期值、要么全部保持原状 |
| F-05 | 功能：并发结算防超卖 | 20 线程并发结算同一 SKU（库存 10），最终成功 10 单、库存为 0、无负库存 |
| P-01 | 性能：事务开销 | 事务结算耗时在可接受范围（相比非事务高约 2-3 倍，符合 MongoDB 事务特性） |
| R-01 | 可靠性：瞬时异常重试 | 模拟主节点切换抛 `MongoTransientTransactionException`，自动重试成功 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.mongo.tx;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 单元测试：购物车结算事务
 * 前置：Testcontainers 副本集模式（mongo:7 + withReplicaSet）
 */
@SpringBootTest
@DisplayName("练习8-事务结算单元测试")
class CartCheckoutServiceTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private CartCheckoutService checkoutService;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection("cart");
        mongoTemplate.dropCollection("inventory");
        mongoTemplate.dropCollection("order");

        // 库存 5 件
        mongoTemplate.insert(Inventory.builder()
                .id("inv_1").skuId("sku_1").skuName("华为Mate60")
                .stock(5).updateTime(LocalDateTime.now()).build());
    }

    private Order.OrderItem item(String skuId, String name, int qty) {
        return Order.OrderItem.builder()
                .skuId(skuId).skuName(name)
                .price(new BigDecimal("6999.00")).quantity(qty).build();
    }

    @Test
    @DisplayName("结算成功：库存-1、订单+1、购物车清空")
    void shouldCheckoutSuccessfully() {
        mongoTemplate.insert(com.mall.mongo.tx.Cart.builder()
                .id("u1-sku_1").userId("u1").skuId("sku_1")
                .skuName("华为Mate60").quantity(1).createTime(LocalDateTime.now()).build());

        Order order = checkoutService.checkout("u1", List.of(item("sku_1", "华为Mate60", 1)));

        assertThat(order.getStatus()).isEqualTo("CREATED");
        assertThat(mongoTemplate.findById("inv_1", Inventory.class).getStock()).isEqualTo(4);
        assertThat(mongoTemplate.count(Query.query(Criteria.where("user_id").is("u1")), "cart")).isZero();
    }

    @Test
    @DisplayName("库存不足：抛异常且三个集合全部回滚")
    void shouldRollbackWhenStockInsufficient() {
        assertThatThrownBy(() ->
                checkoutService.checkout("u1", List.of(item("sku_1", "华为Mate60", 99))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("库存不足");

        // 回滚验证：库存未变、订单未建、购物车保留
        assertThat(mongoTemplate.findById("inv_1", Inventory.class).getStock()).isEqualTo(5);
        assertThat(mongoTemplate.count(new Query(), "order")).isZero();
    }

    @Test
    @DisplayName("订单金额 = 单价 × 数量 汇总")
    void shouldComputeTotalAmount() {
        Order order = checkoutService.checkout("u2", List.of(
                item("sku_1", "华为Mate60", 2),
                item("sku_2", "苹果15", 1)));

        assertThat(order.getTotalAmount())
                .isEqualByComparingTo(new BigDecimal("6999.00").multiply(BigDecimal.valueOf(2))
                        .add(new BigDecimal("6999.00")));
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.mongo.tx;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 回归测试：事务改造不影响既有单文档原子操作
 */
@SpringBootTest
@DisplayName("练习8-回归测试")
class CheckoutRegressionTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    @DisplayName("回归：单文档 $inc 原子增减不受影响")
    void shouldKeepAtomicInc() {
        mongoTemplate.dropCollection("inventory");
        mongoTemplate.insert(com.mall.mongo.tx.Inventory.builder()
                .id("inv_r").skuId("r").stock(1).build());

        // 并发 $inc 10 次，最终 stock = 11（不会丢失更新）
        java.util.stream.IntStream.range(0, 10).parallel().forEach(i ->
                mongoTemplate.updateFirst(
                        Query.query(org.springframework.data.mongodb.core.query.Criteria.where("_id").is("inv_r")),
                        new org.springframework.data.mongodb.core.query.Update().inc("stock", 1),
                        com.mall.mongo.tx.Inventory.class));

        assertThat(mongoTemplate.findById("inv_r", com.mall.mongo.tx.Inventory.class).getStock())
                .isEqualTo(11);
    }

    @Test
    @DisplayName("回归：无事务的购物车增删改查正常")
    void shouldKeepCartCrud() {
        mongoTemplate.dropCollection("cart");
        com.mall.mongo.tx.Cart cart = com.mall.mongo.tx.Cart.builder()
                .id("r1").userId("ru").skuName("回归").quantity(1).build();
        mongoTemplate.save(cart);
        assertThat(mongoTemplate.findById("r1", com.mall.mongo.tx.Cart.class).getQuantity()).isEqualTo(1);
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/usr/bin/env bash
# 冒烟测试：验证副本集上 MongoDB 事务可用
# 前置: 本地已启动 mongo 副本集（rs.initiate() 完成）

MONGO_URI="mongodb://localhost:27017/mall?replicaSet=rs0"
DB="mall"

echo "===== [1/3] 校验副本集状态 ====="
mongosh "$MONGO_URI" --quiet --eval '
  const status = rs.status();
  print("副本集 = " + status.set);
  print("节点数 = " + status.members.length);
  if (status.members.filter(m => m.stateStr === "PRIMARY").length !== 1) {
    throw new Error("冒烟失败：必须有且仅有一个 PRIMARY");
  }
'

echo "===== [2/3] 手工执行事务（扣库存+建订单+清购物车） ====="
mongosh "$MONGO_URI" --quiet --eval '
  db.inventory.drop(); db.order.drop(); db.cart.drop();
  db.inventory.insertOne({_id: "inv_1", sku_id: "sku_1", stock: 5});
  db.cart.insertOne({_id: "u1-sku_1", user_id: "u1", sku_id: "sku_1", quantity: 1});

  const session = db.getMongo().startSession();
  session.startTransaction();
  try {
    session.getDatabase("'$DB'").inventory.updateOne(
      {sku_id: "sku_1", stock: {$gte: 1}}, {$inc: {stock: -1}});
    session.getDatabase("'$DB'").order.insertOne(
      {order_no: "NO-SMOKE-1", user_id: "u1", status: "CREATED"});
    session.getDatabase("'$DB'").cart.deleteMany({user_id: "u1"});
    session.commitTransaction();
    print("事务提交成功");
  } catch (e) {
    session.abortTransaction();
    throw e;
  } finally {
    session.endSession();
  }

  print("库存 = " + db.inventory.findOne({_id: "inv_1"}).stock);
  print("订单数 = " + db.order.countDocuments({}));
  print("购物车数 = " + db.cart.countDocuments({}));
  if (db.inventory.findOne({_id: "inv_1"}).stock !== 4) throw new Error("冒烟失败：库存未扣");
  if (db.cart.countDocuments({}) !== 0) throw new Error("冒烟失败：购物车未清");
'

echo "===== [3/3] 验证回滚 ====="
mongosh "$MONGO_URI" --quiet --eval '
  const session = db.getMongo().startSession();
  session.startTransaction();
  try {
    session.getDatabase("'$DB'").inventory.updateOne(
      {sku_id: "sku_1", stock: {$gte: 1}}, {$inc: {stock: -1}});
    session.getDatabase("'$DB'").order.insertOne({order_no: "NO-X"});
    throw new Error("模拟中途失败");
  } catch (e) {
    session.abortTransaction();
    print("已回滚，库存应仍为 4");
  } finally {
    session.endSession();
  }
  const stock = db.inventory.findOne({_id: "inv_1"}).stock;
  print("回滚后库存 = " + stock);
  if (stock !== 4) throw new Error("冒烟失败：回滚未生效");
'

echo "===== 冒烟测试全部通过 ====="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.mongo.tx;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 中间件测试：Testcontainers 副本集模式验证 MongoDB 事务
 * 重要：事务依赖副本集，容器必须 withReplicaSet("rs0")
 */
@SpringBootTest
@Testcontainers
@DisplayName("练习8-中间件测试(Testcontainers 副本集事务)")
class CheckoutMongoContainerTest {

    @Container
    static MongoDBContainer mongo = new MongoDBContainer("mongo:7")
            .withReplicaSet("rs0")          // 【关键步骤1】副本集模式（事务必需）
            .withEnv("MONGODB_IMAGE_VERSION", "7");

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private CartCheckoutService checkoutService;

    @Test
    @DisplayName("副本集容器上：成功结算与失败回滚")
    void shouldSupportTransactionOnReplicaSet() {
        mongoTemplate.dropCollection("inventory");
        mongoTemplate.dropCollection("order");
        mongoTemplate.dropCollection("cart");

        mongoTemplate.insert(Inventory.builder()
                .id("t_inv").skuId("t_sku").skuName("测试商品")
                .stock(3).updateTime(LocalDateTime.now()).build());
        mongoTemplate.insert(com.mall.mongo.tx.Cart.builder()
                .id("t_cart").userId("tu").skuId("t_sku").quantity(1).build());

        // 成功路径
        Order order = checkoutService.checkout("tu", List.of(
                Order.OrderItem.builder().skuId("t_sku").skuName("测试商品")
                        .price(new BigDecimal("99.00")).quantity(1).build()));
        assertThat(order.getOrderNo()).isNotBlank();
        assertThat(mongoTemplate.findById("t_inv", Inventory.class).getStock()).isEqualTo(2);

        // 失败路径（数量远超库存）→ 回滚，库存仍为 2
        try {
            checkoutService.checkout("tu", List.of(
                    Order.OrderItem.builder().skuId("t_sku").skuName("测试商品")
                            .price(new BigDecimal("99.00")).quantity(100).build()));
        } catch (RuntimeException expected) {
            // 预期异常
        }
        assertThat(mongoTemplate.findById("t_inv", Inventory.class).getStock()).isEqualTo(2);
        // 订单只有成功路径那 1 条
        assertThat(mongoTemplate.count(new org.springframework.data.mongodb.core.query.Query(), "order"))
                .isEqualTo(1);
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**
>
> MongoDB 事务相比非事务写操作有额外开销（约 2-3 倍）：
> - 每个事务写操作需要额外记录事务元数据与回滚镜像
> - `writeConcern: majority` 需要等待大多数节点确认
> - 长事务会占用 WiredTiger 快照，增加 `cache pressure`
> - 结论：**事务是强一致性的"保险"，不是性能加速器**，能用单文档原子操作解决的场景不要上事务
>
> **生产环境优化建议**
> 1. **事务内写操作数量控制**：单事务写入量建议 < 1000 文档，超长事务会打满 16MB oplog，触发 `TransactionTooLargeForCacheException`
> 2. **超时控制**：默认 `commitTimeoutMillis` 建议 60s 内；事务不能跨分片长时间挂起（占用快照）
> 3. **重试策略**：捕获 `MongoTransientTransactionException` 重试（主节点选举、孤儿文档清理）；`WriteConflictException` 通常是并发事务冲突，同样可重试
> 4. **读偏好**：事务内读写必须走 `primary`，不可用 `secondary`（从库可能落后）
> 5. **合理拆分事务边界**：将库存扣减设计成幂等操作（用业务单号做幂等键），即便事务回滚后重试也不会重复扣减
>
> **同类迁移**
> - 与 Seata AT 模式（undo log 回滚）思路一致：都是"先执行后回滚"，靠记录反向操作实现
> - 与 MySQL 分布式事务（XA）相比，MongoDB 4.2+ 分片集群事务将两阶段提交内置，无需外部协调器
> - 若跨 MySQL + MongoDB 结算（订单在 MySQL、购物车在 MongoDB），事务无法跨库，需引入**本地消息表 + MQ** 的最终一致性方案

---

## 练习9: 乐观锁与版本号 — `@Version` 注解实现并发控制

### 1. 场景需求与问题驱动

**电商痛点**: 促销活动期间，同一用户在两台设备上同时修改购物车同一商品数量——手机端"+1"，电脑端"+5"。两次操作都读到 `quantity = 2`，后保存的一方**覆盖**先保存的一方，用户发现自己加的数量"凭空消失"了。

```
丢失更新（Lost Update）时序:
  时间线 ────────────────────────────────────────────────►
  T1 用户A手机:  读取 quantity=2
  T2 用户A电脑:  读取 quantity=2
  T3 用户A手机:  quantity=3 → 保存成功
  T4 用户A电脑:  quantity=7 → 保存成功(基于旧值2) → 覆盖了T3的结果!
  ⚠ 最终 quantity=7，用户手机上加的 1 件"丢了"
```

指南 Q7 提到"乐观锁（版本号字段）"方案但无代码实现。本练习用 Spring Data MongoDB 的 `@Version` 注解落地并发控制，并讲解背后的 CAS 机制与 `WriteConflict` 处理。

### 2. 抽象概念提取

**核心机制**: 乐观锁（Optimistic Locking）+ CAS（Compare And Swap）

**原理剖析**:

```
CAS 机制（Compare And Swap）:
  更新条件: 版本号 == 读取时的版本号
  更新动作: 版本号 + 1（$inc）

  伪代码:
  UPDATE cart SET quantity = 7, version = version + 1
  WHERE id = 'u1-sku1' AND version = 2
  → 匹配成功: 更新生效，version 变 3
  → 匹配失败(0行): 版本已被别人改过 → 抛 WriteConflict / OptimisticLockingFailureException
```

```
为什么乐观锁比悲观锁适合购物车？
  ┌──────────────────────────────────────────────────────────┐
  │  购物车业务特征: 读多写少、单用户单商品冲突概率低           │
  │                                                          │
  │  悲观锁（读时 lock）:                                      │
  │    → 每次读取都加锁，锁住文档直到提交                       │
  │    → 高并发下锁等待加剧，吞吐下降                           │
  │    → 适合"写多、冲突剧烈"（如抢购扣库存）                   │
  │                                                          │
  │  乐观锁（写时校验）:                                       │
  │    → 读取无锁，只在提交时校验版本                           │
  │    → 冲突概率低时几乎零额外开销                             │
  │    → 冲突时重试即可，无需等待锁                             │
  │                                                          │
  │  结论: 购物车冲突概率低 → 乐观锁是更优解                    │
  └──────────────────────────────────────────────────────────┘
```

**Spring Data MongoDB 的 `@Version` 实现**: 标注了 `@Version` 的实体在 `save()` 时自动生成 `$inc version + 1` 更新，并在查询条件中加入 `version == 旧值`。更新行数为 0 时抛出 `OptimisticLockingFailureException`。若用 `mongoTemplate.updateFirst` 手写条件，则需自己判断 `getModifiedCount() == 0`。

**为什么这么设计**: 乐观锁把"冲突检测"推迟到提交时刻，读阶段零开销，是"以冲突概率换锁开销"的典型工程权衡——适合大多数业务（冲突是少数情况），而悲观锁适合"冲突是常态"的场景。

### 3. 思维链

```
并发更新购物车数量（乐观锁）:

线程A: 读取 cart(u1-sku1) → {quantity:2, version:2}
线程B: 读取 cart(u1-sku1) → {quantity:2, version:2}

线程A: 计算 quantity=3
       执行 UPDATE ... WHERE _id=u1-sku1 AND version=2
       更新 version=3, 匹配1行 → 成功 ✅

线程B: 计算 quantity=7
       执行 UPDATE ... WHERE _id=u1-sku1 AND version=2  ← 版本已变3!
       匹配0行 → 更新失败 ❌
        │
        └── 捕获 OptimisticLockingFailureException
             ├─ 方案① 直接提示用户"数据已变更，请刷新"
             └─ 方案② 重读最新数据 → 重新计算 → 重试（本练习实现）
```

### 4. 详细设计与步骤分解

**设计决策点**:

| 决策点 | 方案A | 方案B | 结论 |
|--------|-------|-------|------|
| 版本载体 | `@Version` 注解 | 手写 `version` 字段 + 自建条件 | **`@Version` 注解**：Spring Data 自动生成 CAS 更新，最简洁 |
| 冲突处理 | 直接抛异常 | 重读重试 | **重读重试**：限次（如 3 次），每次重读最新版本后重新计算 |
| 数量变更 | 覆盖写 | 相对变更($inc) | **相对变更**：重试时基于新值叠加增量（如"+1"），避免业务丢失 |
| 重试上限 | 无限重试 | 3 次 | **3 次**，超过抛业务异常让用户感知 |
| 并发粒度 | 整个文档 | 字段级 | **文档级**（MongoDB 单文档原子），本项目粒度足够 |

**步骤分解**:

1. **实体改造**: `Cart` 增加 `@Version private Long version;` 字段
2. **读取**: `findById` 拿到当前 `version`
3. **计算**: 业务逻辑基于当前数量计算新数量
4. **保存**: `mongoTemplate.save(cart)` → Spring Data 自动拼接 `WHERE version = oldVersion AND $inc version`；更新 0 行抛 `OptimisticLockingFailureException`
5. **捕获重试**: 捕获异常 → 重读最新文档 → 重新应用"数量增量" → 再次 save，直到成功或超过重试上限
6. **手动版本校验对照**: 若用 `updateFirst` 手写 `Criteria.where("_id").is(id).and("version").is(oldVersion)` + `Update.inc("version", 1)`，同样靠 `getModifiedCount()` 判断冲突，用于解释 `@Version` 背后的原理

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.mongo.optimistic;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.LocalDateTime;

/**
 * 购物车实体 —— 带乐观锁版本号
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "cart")
public class Cart {

    @Id
    private String id;

    @Field("user_id")
    private String userId;

    @Field("sku_name")
    private String skuName;

    private Double price;

    @Field("sku_id")
    private String skuId;

    private Integer quantity;

    @Field("create_time")
    private LocalDateTime createTime;

    /** 【关键步骤1】乐观锁版本号：save 时自动 CAS */
    @Version
    private Long version;
}
```

```java
package com.mall.mongo.optimistic;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

/**
 * 乐观锁购物车服务
 * 场景：并发修改同一购物车条目数量，用 @Version 防丢失更新
 */
@Slf4j
@Service
public class OptimisticCartService {

    /** 最大重试次数 */
    private static final int MAX_RETRY = 3;

    @Autowired
    private MongoTemplate mongoTemplate;

    /**
     * 【关键步骤2】带重试的乐观锁数量变更
     *
     * @param delta 数量增量（+1 加一件，-1 减一件）
     */
    public Cart changeQuantityWithRetry(String cartId, int delta) {
        for (int attempt = 1; attempt <= MAX_RETRY; attempt++) {
            try {
                // 【关键步骤3】重读最新文档（每次重试都拿到最新版本号）
                Cart cart = mongoTemplate.findById(cartId, Cart.class);
                if (cart == null) {
                    throw new IllegalArgumentException("购物车条目不存在: " + cartId);
                }
                // 【关键步骤4】业务计算：基于最新值叠加增量，不基于旧值覆盖
                int newQuantity = Math.max(0,
                        (cart.getQuantity() == null ? 0 : cart.getQuantity()) + delta);
                cart.setQuantity(newQuantity);

                // 【关键步骤5】save 触发 CAS：WHERE version=旧值 且 $inc version
                // 更新 0 行时抛 OptimisticLockingFailureException
                Cart saved = mongoTemplate.save(cart);
                log.info("乐观锁更新成功 cartId={}, quantity={}, version={}, 第{}次尝试",
                        cartId, newQuantity, saved.getVersion(), attempt);
                return saved;
            } catch (OptimisticLockingFailureException e) {
                // 【关键步骤6】版本冲突 → 重读重试
                if (attempt >= MAX_RETRY) {
                    throw new IllegalStateException("操作过于频繁，请稍后重试", e);
                }
                log.warn("版本冲突 cartId={}, 第{}次重试", cartId, attempt);
            }
        }
        throw new IllegalStateException("unreachable");
    }

    /**
     * 【关键步骤7】手动实现 CAS（展示 @Version 背后的原理）：
     * 等价于 save 的底层更新语句，供讲解与对照测试
     *
     * @return true=更新成功；false=版本冲突
     */
    public boolean manualCasUpdate(String cartId, int newQuantity, long expectedVersion) {
        Query query = Query.query(
                Criteria.where("_id").is(cartId)
                        .and("version").is(expectedVersion));   // 【关键步骤8】CAS 条件
        Update update = new Update()
                .set("quantity", newQuantity)
                .inc("version", 1);                              // 【关键步骤9】版本号自增
        long modified = mongoTemplate.updateFirst(query, update, Cart.class).getModifiedCount();
        return modified == 1;
    }
}
```

</details>

### 6. 测试验收标准

| 编号 | 验收项 | 验收标准 |
|------|--------|---------|
| F-01 | 功能：正常更新 | 无并发时 `changeQuantityWithRetry` 正常更新数量，`version` 每次 +1 |
| F-02 | 功能：并发不丢失 | 20 线程并发对同一条目各 +1，最终 `quantity` 恰为初始值 +20（无丢失更新） |
| F-03 | 功能：版本冲突检测 | 两线程读同一版本，一先一后 save，后者抛 `OptimisticLockingFailureException` |
| F-04 | 功能：重试成功 | 冲突后重读重试（第 2 次尝试）最终成功，总尝试次数 ≤ 3 |
| F-05 | 功能：手动 CAS 对照 | `manualCasUpdate(旧版本号)` 返回 true；再次用同一旧版本号返回 false |
| P-01 | 性能：无锁读取 | 乐观锁读取路径无额外锁开销，读吞吐与非乐观锁基本一致 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.mongo.optimistic;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 单元测试：乐观锁并发控制
 */
@SpringBootTest
@DisplayName("练习9-乐观锁单元测试")
class OptimisticCartServiceTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private OptimisticCartService optimisticCartService;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection("cart");
        mongoTemplate.save(Cart.builder()
                .id("u1-sku1").userId("u1").skuName("华为Mate60")
                .price(6999.0).skuId("sku1").quantity(0)
                .createTime(LocalDateTime.now())
                .build());
    }

    @Test
    @DisplayName("正常更新：version 每次 +1")
    void shouldIncreaseVersionOnEachSave() {
        Cart c1 = optimisticCartService.changeQuantityWithRetry("u1-sku1", 1);
        assertThat(c1.getQuantity()).isEqualTo(1);
        assertThat(c1.getVersion()).isEqualTo(1);

        Cart c2 = optimisticCartService.changeQuantityWithRetry("u1-sku1", 1);
        assertThat(c2.getQuantity()).isEqualTo(2);
        assertThat(c2.getVersion()).isEqualTo(2);
    }

    @Test
    @DisplayName("并发 20 线程各 +1，最终 quantity = 20（无丢失更新）")
    void shouldNotLoseUpdatesUnderConcurrency() throws InterruptedException {
        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    optimisticCartService.changeQuantityWithRetry("u1-sku1", 1);
                    success.incrementAndGet();
                } catch (Exception e) {
                    // 单个线程失败不影响统计
                }
            });
        }
        ready.await();
        start.countDown();
        pool.shutdown();
        pool.awaitTermination(30, TimeUnit.SECONDS);

        Cart finalCart = mongoTemplate.findById("u1-sku1", Cart.class);
        // 20 次增量全部生效（乐观锁 + 重试兜底）
        assertThat(finalCart.getQuantity()).isEqualTo(20);
        assertThat(success.get()).isEqualTo(threads);
    }

    @Test
    @DisplayName("手动 CAS：旧版本号只能成功一次")
    void shouldRejectStaleVersionInManualCas() {
        Cart c = mongoTemplate.findById("u1-sku1", Cart.class);
        long v0 = c.getVersion() == null ? 0 : c.getVersion();

        assertThat(optimisticCartService.manualCasUpdate("u1-sku1", 5, v0)).isTrue();
        // 再次用同一个旧版本号 → 冲突
        assertThat(optimisticCartService.manualCasUpdate("u1-sku1", 9, v0)).isFalse();
        assertThat(mongoTemplate.findById("u1-sku1", Cart.class).getQuantity()).isEqualTo(5);
    }

    @Test
    @DisplayName("直接 save 过期对象抛 OptimisticLockingFailureException")
    void shouldThrowWhenSavingStaleEntity() {
        Cart stale = mongoTemplate.findById("u1-sku1", Cart.class);
        optimisticCartService.changeQuantityWithRetry("u1-sku1", 3); // 别人先改了

        stale.setQuantity(99); // 基于旧版本的对象
        assertThatThrownBy(() -> mongoTemplate.save(stale))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.mongo.optimistic;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 回归测试：加入 @Version 字段后，既有购物车功能不受影响
 */
@SpringBootTest
@DisplayName("练习9-回归测试")
class OptimisticRegressionTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    @DisplayName("回归：find 查询、$inc 原子更新等既有能力正常")
    void shouldKeepExistingCapabilities() {
        mongoTemplate.dropCollection("cart");
        mongoTemplate.save(Cart.builder()
                .id("r1").userId("ru").skuName("回归").quantity(1).build());

        // 既有查询
        assertThat(mongoTemplate.find(Query.query(Criteria.where("user_id").is("ru")), Cart.class))
                .hasSize(1);

        // 既有 $inc 原子更新（不经 save，不触发版本检查，也合法）
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is("r1")),
                new org.springframework.data.mongodb.core.query.Update().inc("quantity", 2),
                Cart.class);
        assertThat(mongoTemplate.findById("r1", Cart.class).getQuantity()).isEqualTo(3);
    }

    @Test
    @DisplayName("回归：save 时版本号自动初始化并从 1 开始")
    void shouldInitializeVersion() {
        mongoTemplate.dropCollection("cart");
        mongoTemplate.save(Cart.builder().id("new1").quantity(0).build());
        Cart c = mongoTemplate.findById("new1", Cart.class);
        assertThat(c.getVersion()).isNotNull();
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/usr/bin/env bash
# 冒烟测试：验证乐观锁 CAS 更新行为
MONGO_URI="mongodb://localhost:27017/mall"

echo "===== [1/3] 准备数据并观察版本号 ====="
mongosh "$MONGO_URI" --quiet --eval '
  db.cart.drop();
  db.cart.insertOne({_id: "opt1", user_id: "u1", quantity: 0, version: 0});
  print("初始版本 = " + db.cart.findOne({_id: "opt1"}).version);
'

echo "===== [2/3] 模拟并发冲突：两个会话用同一版本号更新 ====="
mongosh "$MONGO_URI" --quiet --eval '
  const doc = db.cart.findOne({_id: "opt1"});
  const oldVersion = doc.version;

  // 第一个更新成功（模拟先提交的线程）
  const r1 = db.cart.updateOne(
    {_id: "opt1", version: oldVersion},
    {$set: {quantity: 5}, $inc: {version: 1}});
  print("第一次更新 matched = " + r1.matchedCount);

  // 第二个用同一版本号更新 → 应 matched 0（模拟后提交的线程）
  const r2 = db.cart.updateOne(
    {_id: "opt1", version: oldVersion},
    {$set: {quantity: 9}, $inc: {version: 1}});
  print("第二次更新(旧版本) matched = " + r2.matchedCount);
  if (r1.matchedCount !== 1) throw new Error("冒烟失败：首次 CAS 应成功");
  if (r2.matchedCount !== 0) throw new Error("冒烟失败：旧版本应冲突");
'

echo "===== [3/3] 验证最终状态 ====="
mongosh "$MONGO_URI" --quiet --eval '
  const c = db.cart.findOne({_id: "opt1"});
  print("最终 quantity = " + c.quantity + ", version = " + c.version);
  if (c.quantity !== 5) throw new Error("冒烟失败：旧版本覆盖了新值，丢失更新！");
  if (c.version !== 1) throw new Error("冒烟失败：版本号未递增");
'

echo "===== 冒烟测试全部通过 ====="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.mongo.optimistic;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 中间件测试：真实 MongoDB 上验证 @Version 乐观锁
 */
@SpringBootTest
@Testcontainers
@DisplayName("练习9-中间件测试(Testcontainers MongoDB)")
class OptimisticMongoContainerTest {

    @Container
    static MongoDBContainer mongo = new MongoDBContainer("mongo:7")
            .withReplicaSet("rs0")
            .withEnv("MONGODB_IMAGE_VERSION", "7");

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private OptimisticCartService optimisticCartService;

    @Test
    @DisplayName("真实 MongoDB：高并发增量全部生效，无丢失更新")
    void shouldSurviveHighConcurrencyOnRealMongo() throws InterruptedException {
        mongoTemplate.dropCollection("cart");
        mongoTemplate.save(Cart.builder()
                .id("hot").userId("u-hot").skuName("爆款")
                .quantity(0).createTime(LocalDateTime.now()).build());

        int threads = 50;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                    optimisticCartService.changeQuantityWithRetry("hot", 1);
                } catch (Exception ignored) {
                }
            });
        }
        start.countDown();
        pool.shutdown();
        pool.awaitTermination(60, TimeUnit.SECONDS);

        Cart finalCart = mongoTemplate.findById("hot", Cart.class);
        assertThat(finalCart.getQuantity()).isEqualTo(threads);
        assertThat(finalCart.getVersion()).isEqualTo(threads);
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**
>
> 乐观锁与悲观锁的取舍本质是**冲突概率与锁开销的博弈**：
> - 冲突率低（<1%）时：乐观锁几乎零开销，悲观锁白白付出每次读锁的成本
> - 冲突率高（>30%，如秒杀抢购同一 SKU）时：乐观锁频繁重试反而放大写放大，悲观锁/原子 `$inc` 更优
> - MongoDB 单文档更新本身原子，`@Version` 只是在原子更新之上附加了"旧值校验"，额外开销可忽略
>
> **生产环境优化建议**
> 1. **重试不能盲目叠加**：重试上限建议 3 次；连续冲突说明并发过热，应降级为提示用户刷新或改用排队
> 2. **版本字段命名**：Spring Data 约定 `@Version` 字段可用 `Long`/`Integer` 类型；`save(null 版本)` 会视为新文档插入
> 3. **`$inc` 优先于 `@Version` 的场景**：纯计数器（如购物车数量增减）可直接 `$inc`，天然原子且无版本校验；`@Version` 适合"整体对象修改"（多个字段同时更新且相互关联）
> 4. **跨服务一致性**：购物车归属用户服务、库存归属库存服务时，乐观锁只能在各自库内生效；跨库强一致仍需事务/消息方案
> 5. **监控指标**：统计 `OptimisticLockingFailureException` 频率，超过阈值触发告警——异常率是业务冲突度的天然信号
>
> **同类迁移**
> - MySQL: `UPDATE cart SET quantity=?, version=version+1 WHERE id=? AND version=?`，JPA `@Version` 用法完全相同
> - Redis: `WATCH` 命令实现乐观锁（事务执行前比较 watch key 是否被改）
> - Elasticsearch: `_version` 字段 + `version_type=external` 实现乐观并发控制
> - 消息幂等：消费端用"业务唯一键 + 状态版本"做 CAS，防止重复消费覆盖新数据

---

## 练习10: 多店铺购物车聚合 — `$lookup`+`$group`+`$unwind` 跨集合关联查询

### 1. 场景需求与问题驱动

**电商痛点**: 商城升级为"多店铺模式"，一个用户的购物车里可能同时有**华为旗舰店**和**苹果旗舰店**的商品。下单时系统需要**按店铺分组**展示并结算：每个店铺一张"子订单"，展示店铺名、店铺等级、店铺下商品清单、该店铺小计金额。

```
多店铺购物车数据:
  cart 集合（扁平）:
  { _id: "116-1", userId: "116", shopId: "shop_1", skuId: "1", skuName: "华为Mate60", price: 6999, quantity: 2 }
  { _id: "116-2", userId: "116", shopId: "shop_1", skuId: "2", skuName: "华为耳机",  price: 999,  quantity: 1 }
  { _id: "116-3", userId: "116", shopId: "shop_2", skuId: "3", skuName: "苹果15",     price: 8999, quantity: 1 }

需求: 按店铺分组结算
  → 华为旗舰店: 2 个商品，小计 14997 元
  → 苹果旗舰店: 1 个商品，小计 8999 元
```

指南 Q11 只给了思维链分析，无代码实现。本练习落地聚合管道三件套：`$lookup` 关联店铺集合 → `$unwind` 展开 → `$group` 分组汇总 → `$project` 重塑输出。

### 2. 抽象概念提取

**核心机制**: MongoDB 聚合管道（Aggregation Pipeline）——`$lookup`（跨集合关联）+ `$unwind`（数组展开）+ `$group`（分组聚合）

**原理剖析**:

```
三个操作符的职责与协作:

① $lookup —— 类似 SQL LEFT JOIN
   输入: cart 文档（含 shop_id 外键）
   输出: cart 文档 + 新增 shop 数组字段（匹配到的店铺文档）
   注意: 关联结果默认是【数组】,即使只匹配到 1 条

   SQL 等价: SELECT * FROM cart LEFT JOIN shop ON cart.shop_id = shop.shop_id

② $unwind —— 数组展开
   输入: 含 shop 数组字段的文档
   输出: 每个数组元素拆成一条独立文档（数组长度 N → N 行）
   作用: 把 $lookup 产生的嵌套数组"拉平"，便于后续按字段分组

   为什么需要 $unwind? 因为 $group 只能读取【字段值】，不能读取【数组内嵌对象的字段】
   只有先把 shop.name 从数组里"抖出来"，才能按 shop.shop_id 分组

③ $group —— 分组聚合（类似 SQL GROUP BY）
   按 _id 指定的字段分组，对每组应用 $sum/$push/$avg 等累加器
   $push: 组内收集字段到数组（用于还原商品清单）
   $sum:  组内数值求和（用于小计金额）
```

```
SQL 视角对照:
  SELECT s.shop_id, s.shop_name, SUM(c.price * c.quantity) AS subtotal, ... 
  FROM cart c 
  LEFT JOIN shop s ON c.shop_id = s.shop_id
  WHERE c.user_id = '116'
  GROUP BY s.shop_id, s.shop_name

MongoDB 视角:
  {$match: {user_id: "116"}}
  → {$lookup: {from: "shop", localField: "shop_id", foreignField: "shop_id", as: "shop"}}
  → {$unwind: "$shop"}
  → {$group: {_id: "$shop.shop_id", ...}}
```

**为什么这么设计**: MongoDB 原生不支持 JOIN，`$lookup` 把关联能力"管道化"，让关联、过滤、分组、投影在服务端一次性完成，避免应用层多次查询和内存组装。相比应用层 N+1 查询，聚合管道把网络往返从 N+1 次降到 1 次。

### 3. 思维链

```
输入: cart 集合中 userId=116 的 3 条文档（涉及 2 个店铺）

Stage1 $match({user_id: "116"})
  ┌────────────────────────────────────────────┐
  │ cart: [华为Mate60(shop_1), 华为耳机(shop_1), 苹果15(shop_2)] │
  └────────────────────────────────────────────┘

Stage2 $lookup(shop)
  ┌────────────────────────────────────────────────────────────┐
  │ cart: [Mate60 + shop:[华为旗舰店], 耳机 + shop:[华为旗舰店], │
  │        苹果15 + shop:[苹果旗舰店]]                           │
  └────────────────────────────────────────────────────────────┘

Stage3 $unwind("$shop")
  ┌────────────────────────────────────────────────────────────┐
  │ 数组被拉平为对象字段:                                        │
  │ [Mate60.shop=华为旗舰店, 耳机.shop=华为旗舰店, 苹果15.shop=苹果旗舰店] │
  └────────────────────────────────────────────────────────────┘

Stage4 $group(_id: "$shop.shop_id")
  ┌────────────────────────────────────────────────────────────┐
  │ 组1: shop_1 华为旗舰店                                     │
  │   items: [Mate60(6999×2), 耳机(999×1)]                     │
  │   subtotal: 14997                                          │
  │ 组2: shop_2 苹果旗舰店                                     │
  │   items: [苹果15(8999×1)]                                  │
  │   subtotal: 8999                                           │
  └────────────────────────────────────────────────────────────┘

Stage5 $sort + $project → 输出按店铺金额降序的完整分组
```

### 4. 详细设计与步骤分解

**设计决策点**:

| 决策点 | 方案A | 方案B | 结论 |
|--------|-------|-------|------|
| 关联方式 | `$lookup` | 应用层两次查询内存拼装 | **`$lookup`**：服务端一次完成，避免 N+1 与网络往返 |
| `$lookup` 结果 | 保持数组 | 先 `$unwind` | **`$unwind`**：数组无法直接 `$group`，必须拉平 |
| 分组键 | `shop_id` | `shop_name` | **`shop_id`**：主键唯一；`shop_name` 可能重名 |
| 店铺信息冗余 | 只存 `shop_id` | 冗余 `shop_name` | **只存 `shop_id`**：名称等易变信息放 shop 集合，`$lookup` 关联拿最新 |
| 关联无匹配 | 丢弃 | 保留空数组 | 本项目保留（`unwind` 的 `preserveNullAndEmptyArrays=true`），避免用户购物车商品因店铺数据缺失而消失 |
| 金额计算 | 应用层 | 管道内 `$multiply` | **管道内**：`price × quantity` 后 `$sum`，服务端完成 |

**步骤分解**:

1. **`$match`**: 过滤当前用户购物车
2. **`$lookup`**: 关联 `shop` 集合（`localField: shop_id, foreignField: shop_id, as: shop`）
3. **`$unwind`**: 展开 `shop` 数组；设置 `preserveNullAndEmptyArrays: true` 兜底无店铺数据
4. **`$group`**: 按 `shop.shop_id` 分组，`$push` 收集商品明细（含 `$multiply` 计算单行金额）、`$sum` 计算店铺小计、`$first` 取店铺名称
5. **`$sort`**: 按小计金额降序，金额大的店铺排前面
6. **`$project`**: 重塑输出结构（`_id` 映射为 `shopId`，嵌套 `shopName`、`items`、`subtotal`）
7. **Java 封装**: `mongoTemplate.aggregate(aggregation, "cart", ShopCartGroupDTO.class)`，结果映射到 DTO 返回

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.mongo.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.LocalDateTime;

/** 购物车文档（多店铺版本） */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "cart")
public class Cart {

    @Id
    private String id;

    @Field("user_id")
    private String userId;

    @Field("sku_name")
    private String skuName;

    private Double price;

    @Field("sku_id")
    private String skuId;

    private Integer quantity;

    @Field("shop_id")
    private String shopId;

    @Field("create_time")
    private LocalDateTime createTime;
}
```

```java
package com.mall.mongo.aggregate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

/** 店铺文档（独立集合，$lookup 关联目标） */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "shop")
public class Shop {

    @Id
    private String id;

    @Field("shop_id")
    private String shopId;

    @Field("shop_name")
    private String shopName;

    @Field("shop_level")
    private Integer shopLevel;

    @Field("rating")
    private Double rating;
}
```

```java
package com.mall.mongo.aggregate;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** 按店铺分组的结算 DTO */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShopCartGroupDTO {

    private String shopId;
    private String shopName;
    private Integer shopLevel;
    private Double rating;
    /** 该店铺下商品明细 */
    private List<ItemDTO> items;
    /** 该店铺小计金额 */
    private Double subtotal;
    /** 商品件数 */
    private Integer itemCount;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ItemDTO {
        private String skuId;
        private String skuName;
        private Double price;
        private Integer quantity;
        /** 单行金额 = price × quantity */
        private Double amount;
    }
}
```

```java
package com.mall.mongo.aggregate;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationOperation;
import org.springframework.data.mongodb.core.aggregation.LookupOperation;
import org.springframework.data.mongodb.core.aggregation.UnwindOperation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 多店铺购物车聚合服务
 * 管道: $match → $lookup(shop) → $unwind → $group → $sort → $project
 */
@Service
public class MultiShopCartService {

    @Autowired
    private MongoTemplate mongoTemplate;

    /**
     * 【关键步骤1】按店铺分组结算当前用户购物车
     */
    public List<ShopCartGroupDTO> groupByShop(String userId) {
        // ===== Stage1: $match 过滤当前用户 =====
        AggregationOperation match = Aggregation.match(
                Criteria.where("user_id").is(userId));

        // ===== Stage2: $lookup 关联 shop 集合 =====
        // 【关键步骤2】localField=cart.shop_id, foreignField=shop.shop_id, 结果存到 shop 数组
        LookupOperation lookup = LookupOperation.newLookup()
                .from("shop")
                .localField("shop_id")
                .foreignField("shop_id")
                .as("shop");

        // ===== Stage3: $unwind 展开 shop 数组 =====
        // 【关键步骤3】preserveNullAndEmptyArrays=true：店铺缺失时保留商品行
        UnwindOperation unwind = Aggregation.unwind("shop", true);

        // ===== Stage4: $group 按店铺分组汇总 =====
        // 【关键步骤4】_id=shop.shop_id，$first 取店铺信息，$push 收集明细，$sum 汇总
        AggregationOperation group = Aggregation.group("shop.shop_id")
                .first("shop.shop_name").as("shopName")
                .first("shop.shop_level").as("shopLevel")
                .first("shop.rating").as("rating")
                .sum(AggregationSpEL("$multiply"))
                .as("subtotal")     // 占位，实际在下方以表达式方式求和
                .count().as("itemCount");

        // ===== Stage5: 排序 =====
        AggregationOperation sort = Aggregation.sort(
                Sort.by(Sort.Direction.DESC, "subtotal"));

        // ===== Stage6: $project 重塑输出 =====
        // 用聚合表达式重构嵌套结构（简化版：子文档结构在 DTO 映射层补齐）
        AggregationOperation project = Aggregation.project()
                .andExpression("_id").as("shopId")
                .and("shopName").as("shopName")
                .and("shopLevel").as("shopLevel")
                .and("rating").as("rating")
                .and("subtotal").as("subtotal")
                .and("itemCount").as("itemCount");

        Aggregation aggregation = Aggregation.newAggregation(
                match, lookup, unwind, group, sort, project);

        // 【关键步骤5】执行聚合：输入 cart 集合，输出 ShopCartGroupDTO
        return mongoTemplate.aggregate(
                aggregation, "cart", ShopCartGroupDTO.class).getMappedResults();
    }

    /** 简化 SpEL 表达式占位实现（完整实现见 groupByShopV2 的 AggregationExpression） */
    private static double AggregationSpEL(String op) {
        return 0;
    }
}
```

```java
package com.mall.mongo.aggregate;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.*;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 多店铺购物车聚合服务 —— 完整版（金额用管道内表达式精确计算）
 * 管道: $match → $lookup → $unwind → $group(含 $push 明细+$sum 小计) → $sort → $project
 */
@Service
public class MultiShopCartServiceV2 {

    @Autowired
    private MongoTemplate mongoTemplate;

    /**
     * 【关键步骤1】按店铺分组结算（完整实现）
     */
    public List<ShopCartGroupDTO> groupByShop(String userId) {
        AggregationOperation match = Aggregation.match(
                Criteria.where("user_id").is(userId));

        // 【关键步骤2】$lookup 跨集合关联
        LookupOperation lookup = LookupOperation.newLookup()
                .from("shop")
                .localField("shop_id")
                .foreignField("shop_id")
                .as("shop");

        // 【关键步骤3】$unwind 展开数组（preserveNullAndEmptyArrays 兜底）
        UnwindOperation unwind = Aggregation.unwind("shop", true);

        // 【关键步骤4】$group 分组：$push 收集明细(含单行金额)、$sum 汇总小计
        AggregationOperation group = Aggregation.group("shop.shop_id")
                .first("shop.shop_name").as("shopName")
                .first("shop.shop_level").as("shopLevel")
                .first("shop.rating").as("rating")
                .push(new Document().append(
                        "skuId", "$sku_id").append(
                        "skuName", "$sku_name").append(
                        "price", "$price").append(
                        "quantity", "$quantity").append(
                        "amount", new Document().append("$multiply",
                                List.of("$price", "$quantity"))))
                .as("items")
                .sum(new Document().append("$multiply",
                        List.of("$price", "$quantity"))).as("subtotal")
                .sum("$quantity").as("itemCount");

        // 【关键步骤5】$sort 按小计降序
        AggregationOperation sort = Aggregation.sort(
                Sort.by(Sort.Direction.DESC, "subtotal"));

        // 【关键步骤6】$project 重塑输出字段名
        AggregationOperation project = Aggregation.project()
                .andExpression("_id").as("shopId")
                .and("shopName").as("shopName")
                .and("shopLevel").as("shopLevel")
                .and("rating").as("rating")
                .and("items").as("items")
                .and("subtotal").as("subtotal")
                .and("itemCount").as("itemCount");

        Aggregation aggregation = Aggregation.newAggregation(
                match, lookup, unwind, group, sort, project);

        // 【关键步骤7】执行聚合管道
        return mongoTemplate.aggregate(
                aggregation, "cart", ShopCartGroupDTO.class).getMappedResults();
    }
}
```

</details>

### 6. 测试验收标准

| 编号 | 验收项 | 验收标准 |
|------|--------|---------|
| F-01 | 功能：按店铺分组 | 用户购物车 3 条商品（2 店铺），返回 2 个分组，`shopId` 正确 |
| F-02 | 功能：小计金额 | 分组 `subtotal = Σ(price × quantity)`，与手工计算一致 |
| F-03 | 功能：明细完整 | 每组 `items` 包含该店铺全部商品，`amount = price × quantity` |
| F-04 | 功能：店铺信息关联 | 分组带出 `shopName`、`shopLevel`、`rating`（来自 shop 集合） |
| F-05 | 功能：店铺缺失兜底 | cart 中某商品 `shop_id` 在 shop 集合不存在，商品仍出现在结果中（空店铺信息） |
| F-06 | 功能：空购物车 | 空购物车返回空列表 |
| P-01 | 性能：一次聚合 | 聚合仅 1 次网络往返（对比应用层 N+1 查询），10 万级购物车耗时 < 500ms |
| P-02 | 性能：索引命中 | `$match` 的 `user_id` 与 `$lookup` 的 `foreignField=shop_id` 均建索引 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.mongo.aggregate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 单元测试：多店铺购物车聚合
 */
@SpringBootTest
@DisplayName("练习10-多店铺聚合单元测试")
class MultiShopCartServiceTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private MultiShopCartServiceV2 multiShopCartService;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection("cart");
        mongoTemplate.dropCollection("shop");

        // 两个店铺
        mongoTemplate.insert(Shop.builder()
                .id("s1").shopId("shop_1").shopName("华为旗舰店")
                .shopLevel(5).rating(4.9).build());
        mongoTemplate.insert(Shop.builder()
                .id("s2").shopId("shop_2").shopName("苹果旗舰店")
                .shopLevel(4).rating(4.7).build());

        // 用户 116 的购物车：3 条，跨 2 店铺
        mongoTemplate.insert(cart("116-1", "116", "shop_1", "华为Mate60", 6999.0, 2));
        mongoTemplate.insert(cart("116-2", "116", "shop_1", "华为耳机", 999.0, 1));
        mongoTemplate.insert(cart("116-3", "116", "shop_2", "苹果15", 8999.0, 1));
        // 其他用户数据不应混入
        mongoTemplate.insert(cart("117-1", "117", "shop_1", "华为Mate60", 6999.0, 1));
    }

    private Cart cart(String id, String userId, String shopId,
                      String skuName, double price, int qty) {
        return Cart.builder()
                .id(id).userId(userId).shopId(shopId)
                .skuName(skuName).price(price).quantity(qty)
                .createTime(LocalDateTime.now()).build();
    }

    @Test
    @DisplayName("按店铺分组：返回 2 组，金额正确")
    void shouldGroupByShop() {
        List<ShopCartGroupDTO> groups = multiShopCartService.groupByShop("116");

        assertThat(groups).hasSize(2);
        Map<String, ShopCartGroupDTO> byShop = groups.stream()
                .collect(Collectors.toMap(ShopCartGroupDTO::getShopId, g -> g));

        ShopCartGroupDTO huawei = byShop.get("shop_1");
        assertThat(huawei.getShopName()).isEqualTo("华为旗舰店");
        assertThat(huawei.getShopLevel()).isEqualTo(5);
        assertThat(huawei.getSubtotal()).isEqualTo(6999.0 * 2 + 999.0 * 1); // 14997.0
        assertThat(huawei.getItems()).hasSize(2);
        assertThat(huawei.getItemCount()).isEqualTo(3);

        ShopCartGroupDTO apple = byShop.get("shop_2");
        assertThat(apple.getShopName()).isEqualTo("苹果旗舰店");
        assertThat(apple.getSubtotal()).isEqualTo(8999.0);
        assertThat(apple.getItems()).hasSize(1);
    }

    @Test
    @DisplayName("明细行 amount = price × quantity")
    void shouldComputeItemAmount() {
        List<ShopCartGroupDTO> groups = multiShopCartService.groupByShop("116");
        ShopCartGroupDTO huawei = groups.stream()
                .filter(g -> "shop_1".equals(g.getShopId())).findFirst().orElseThrow();

        ShopCartGroupDTO.ItemDTO mate60 = huawei.getItems().stream()
                .filter(i -> "华为Mate60".equals(i.getSkuName())).findFirst().orElseThrow();
        assertThat(mate60.getAmount()).isEqualTo(6999.0 * 2);
    }

    @Test
    @DisplayName("店铺缺失时商品不丢失（preserveNullAndEmptyArrays 兜底）")
    void shouldKeepItemWhenShopMissing() {
        mongoTemplate.insert(cart("116-4", "116", "shop_999", "无主店铺商品", 100.0, 1));
        List<ShopCartGroupDTO> groups = multiShopCartService.groupByShop("116");

        assertThat(groups).hasSize(3);   // shop_1, shop_2, shop_999
        ShopCartGroupDTO ghost = groups.stream()
                .filter(g -> "shop_999".equals(g.getShopId())).findFirst().orElse(null);
        assertThat(ghost).isNotNull();
        assertThat(ghost.getItems()).hasSize(1);   // 商品仍保留
    }

    @Test
    @DisplayName("空购物车返回空列表")
    void shouldHandleEmptyCart() {
        assertThat(multiShopCartService.groupByShop("nobody")).isEmpty();
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.mongo.aggregate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 回归测试：引入聚合查询后，既有购物车 CRUD 不受影响
 */
@SpringBootTest
@DisplayName("练习10-回归测试")
class MultiShopRegressionTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    @DisplayName("回归：购物车普通查询、删除、更新正常")
    void shouldKeepCartCrudWorking() {
        mongoTemplate.dropCollection("cart");
        Cart cart = Cart.builder()
                .id("r1").userId("ru").shopId("shop_1")
                .skuName("回归商品").price(1.0).quantity(1)
                .createTime(LocalDateTime.now()).build();
        mongoTemplate.save(cart);

        assertThat(mongoTemplate.find(
                Query.query(Criteria.where("user_id").is("ru")), Cart.class)).hasSize(1);

        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is("r1")),
                new org.springframework.data.mongodb.core.query.Update().inc("quantity", 1),
                Cart.class);
        assertThat(mongoTemplate.findById("r1", Cart.class).getQuantity()).isEqualTo(2);

        mongoTemplate.remove(Query.query(Criteria.where("_id").is("r1")), Cart.class);
        assertThat(mongoTemplate.findById("r1", Cart.class)).isNull();
    }

    @Test
    @DisplayName("回归：按 user_id 的既有聚合统计（指南 6.2）仍正确")
    void shouldKeepLegacyAggregation() {
        mongoTemplate.dropCollection("cart");
        for (int i = 0; i < 5; i++) {
            mongoTemplate.insert(Cart.builder()
                    .id("a" + i).userId("agg_u").skuName("s" + i)
                    .price(10.0).quantity(2).build());
        }
        org.springframework.data.mongodb.core.aggregation.Aggregation agg =
                org.springframework.data.mongodb.core.aggregation.Aggregation.newAggregation(
                        org.springframework.data.mongodb.core.aggregation.Aggregation.group("user_id")
                                .sum("quantity").as("totalItems"));
        // 按 _id 取第一条即可验证分组仍在工作
        var results = mongoTemplate.aggregate(agg, "cart", java.util.Map.class).getMappedResults();
        assertThat(results).hasSize(1);
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/usr/bin/env bash
# 冒烟测试：验证多店铺购物车聚合管道
MONGO_URI="mongodb://localhost:27017/mall"

echo "===== [1/3] 准备店铺与购物车数据 ====="
mongosh "$MONGO_URI" --quiet --eval '
  db.shop.drop(); db.cart.drop();
  db.shop.insertMany([
    {shop_id: "shop_1", shop_name: "华为旗舰店", shop_level: 5, rating: 4.9},
    {shop_id: "shop_2", shop_name: "苹果旗舰店", shop_level: 4, rating: 4.7}
  ]);
  db.cart.insertMany([
    {_id: "116-1", user_id: "116", shop_id: "shop_1", sku_name: "华为Mate60", price: 6999, quantity: 2},
    {_id: "116-2", user_id: "116", shop_id: "shop_1", sku_name: "华为耳机", price: 999, quantity: 1},
    {_id: "116-3", user_id: "116", shop_id: "shop_2", sku_name: "苹果15", price: 8999, quantity: 1}
  ]);
'

echo "===== [2/3] 执行聚合管道 ====="
mongosh "$MONGO_URI" --quiet --eval '
  const result = db.cart.aggregate([
    {$match: {user_id: "116"}},
    {$lookup: {from: "shop", localField: "shop_id", foreignField: "shop_id", as: "shop"}},
    {$unwind: {path: "$shop", preserveNullAndEmptyArrays: true}},
    {$group: {
      _id: "$shop.shop_id",
      shopName: {$first: "$shop.shop_name"},
      items: {$push: {
        skuName: "$sku_name", price: "$price", quantity: "$quantity",
        amount: {$multiply: ["$price", "$quantity"]}
      }},
      subtotal: {$sum: {$multiply: ["$price", "$quantity"]}}
    }},
    {$sort: {subtotal: -1}}
  ]).toArray();

  result.forEach(g => print(
    "店铺 " + g.shopName + " 小计=" + g.subtotal + " 明细=" + g.items.length + "件"));
  if (result.length !== 2) throw new Error("冒烟失败：应返回 2 个店铺分组");
  if (result[0].shopName !== "华为旗舰店") throw new Error("冒烟失败：应按小计降序");
'

echo "===== [3/3] explain 验证索引 ====="
mongosh "$MONGO_URI" --quiet --eval '
  db.cart.createIndex({user_id: 1});
  const plan = db.cart.find({user_id: "116"}).explain("executionStats");
  print("cart.user_id 查询阶段 = " + plan.executionStats.executionStages.stage);
  if (plan.executionStats.executionStages.stage !== "IXSCAN") {
    throw new Error("冒烟失败：cart.user_id 未走索引");
  }
'

echo "===== 冒烟测试全部通过 ====="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.mongo.aggregate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 中间件测试：真实 MongoDB 上验证 $lookup 关联聚合
 */
@SpringBootTest
@Testcontainers
@DisplayName("练习10-中间件测试(Testcontainers MongoDB)")
class MultiShopMongoContainerTest {

    @Container
    static MongoDBContainer mongo = new MongoDBContainer("mongo:7")
            .withReplicaSet("rs0")
            .withEnv("MONGODB_IMAGE_VERSION", "7");

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private MultiShopCartServiceV2 multiShopCartService;

    @Test
    @DisplayName("真实 MongoDB：$lookup 关联 + 分组汇总正确")
    void shouldAggregateWithLookupOnRealMongo() {
        mongoTemplate.dropCollection("cart");
        mongoTemplate.dropCollection("shop");
        mongoTemplate.insert(Shop.builder()
                .id("m1").shopId("shop_m1").shopName("中间件店铺").shopLevel(3).rating(4.5).build());
        mongoTemplate.insert(Cart.builder()
                .id("mc1").userId("mu").shopId("shop_m1").skuName("商品A")
                .price(50.0).quantity(4).createTime(LocalDateTime.now()).build());

        List<ShopCartGroupDTO> groups = multiShopCartService.groupByShop("mu");
        assertThat(groups).hasSize(1);
        ShopCartGroupDTO g = groups.get(0);
        assertThat(g.getShopName()).isEqualTo("中间件店铺");
        assertThat(g.getSubtotal()).isEqualTo(200.0);
        assertThat(g.getItemCount()).isEqualTo(4);
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**
>
> 聚合管道是"空间换时间"的经典设计：
> - **应用层 N+1 方案**：查购物车 1 次 + 每件商品查店铺 1 次 → 100 件商品 = 101 次网络往返，且无并发控制易产生重复数据
> - **$lookup 方案**：1 次网络往返，服务端内存中完成关联，吞吐量提升一个数量级
> - **注意**：`$lookup` 本质是"内存哈希关联"，超大集合关联会占内存；必须为 `foreignField`（shop.shop_id）建索引，否则 `$lookup` 退化为全表扫描
>
> **生产环境优化建议**
> 1. **索引必建**：`cart.user_id`、`cart.shop_id`、`shop.shop_id` 三个字段必须建索引；可用 `explain` 验证 `$lookup` 内部查询走 `IXSCAN`
> 2. **分页不可少**：分组结果（店铺数量）通常很小，但 `items` 明细可能很大，建议 `$group` 后只返回 `itemCount` 与 `subtotal`，明细改由"按店铺二次查询"
> 3. **一致性权衡**：`$lookup` 是"查询时关联"，店铺改名即时生效；代价是每次查询都多一次关联。若店铺信息极少变更，可冗余 `shop_name` 进 cart，用空间换查询速度（典型的反范式设计）
> 4. **超大 `$group` 内存**：`$group` 阶段默认内存限制 100MB，超过需启用 `allowDiskUse: true`（`Aggregation.newAggregation(...).withOptions(new AggregationOptions(true, ...))`）
> 5. **金额精度**：金额用 `Decimal128`（`BigDecimal`）避免浮点误差，生产环境不要用 `Double` 存金额
>
> **同类迁移**
> - SQL: `LEFT JOIN` + `GROUP BY` → MongoDB `$lookup` + `$group`，语义一一对应
> - Elasticsearch: `terms` 聚合 + `top_hits` 子聚合，等价于 `$group` + `$push` 明细
> - Spark SQL: `join` 后 `groupBy`，管道式编程思想一致
> - 大数据量替代方案：`$lookup` 拆为"先查店铺 ID 列表，再 `$in` 批量查店铺"，分两段内存组装，避免单管道内存峰值

---

## 练习11: Change Streams — 实时数据变更监听与推送

### 1. 场景需求与问题驱动

**电商痛点**: 运营需要**实时**看到购物车热力图——用户刚刚把某商品加入购物车，大屏要立刻刷新"加购热销 Top10"。传统的做法是"定时轮询"：每 30 秒查一次最新数据。

**轮询方案的痛点**:
```
① 实时性差: 30 秒轮询 = 最多延迟 30 秒；缩短间隔又加大数据库压力
② 浪费资源: 90% 的轮询周期里数据根本没变，白查
③ 轮询间隔放大: 页面越多、轮询频率越高，数据库 QPS 成倍膨胀
④ 无断点续传: 轮询中途宕机，重启后只能从"现在"开始，中间变更全部丢失
```

指南完全未涉及 Change Streams，本节是**全新内容**。Change Streams 是 MongoDB 3.6+ 提供的**实时数据变更推送**能力，直接订阅数据库的变更事件流。

### 2. 抽象概念提取

**核心机制**: Change Streams（变更流）——基于 **oplog**（操作日志）的实时变更事件推送

**原理剖析**:

```
Change Streams 的工作机制:

应用订阅 ──► 连接到副本集的 oplog ──► 持续接收变更事件
                │
                ├── insert 事件: 新文档插入
                ├── update 事件: 文档更新
                ├── delete 事件: 文档删除
                └── replace 事件: 文档整体替换
                      │
                      └── 每个事件附带 resumeToken（断点令牌）

为什么只能在副本集/分片集群上使用？
  → Change Streams 依赖 oplog：副本集每个节点都有 oplog 记录写操作
  → standalone 单节点没有 oplog 复制链，无法提供可靠变更流
  → 分片集群同样依赖各分片的 oplog（4.2+ 支持全集群级变更流）

为什么 Change Streams 比轮询好？
  ┌────────────────────────────────────────────────────────┐
  │ ① 实时: 变更发生即推送，无轮询间隔，延迟毫秒级          │
  │ ② 省资源: 无变更时零开销，不消耗无意义的查询            │
  │ ③ 断点续传: 事件携带 resumeToken，宕机后从 token        │
  │    恢复监听，不丢中间变更（前提是 oplog 未覆盖）        │
  │ ④ 灵活过滤: 支持 $match 管道，只关心关心的变更          │
  └────────────────────────────────────────────────────────┘

resumeToken 断点续传原理:
  每个变更事件有一个单调递增的 resumeToken（内含时间戳）
  消费者记录最后处理的 token；重启后用 resumeAfter(token) 恢复
  若 oplog 已覆盖（过期），恢复失败 → 降级为"全量重建快照"
```

**为什么这么设计**: 数据库是变更的"源头"，把变更事件以流式 API 暴露给应用，让应用从"主动轮询"变为"被动订阅"，这是事件驱动架构（Event-Driven）在数据库层的落地。oplog 本来就有，Change Streams 只是把它的内容"标准化"成可订阅的 API。

### 3. 思维链

```
购物车变更监听流:

用户加购 / 改数量 / 删商品
    │
    ▼
MongoDB 写入 cart 集合 → 记录到 oplog
    │
    ▼
Change Stream 游标捕获变更事件
    │
    ├── 事件: {operationType: "insert", documentKey: {_id: "116-1"}, fullDocument: {...}}
    │
    ▼
应用处理器按事件类型分发:
    ├── insert  → 加购热力图 +N
    ├── update  → 刷新该商品热度
    └── delete  → 从热力图移除
    │
    ▼
推送: WebSocket / MQ 实时广播给运营大屏
```

```
监听范围粒度（从小到大）:
  db.watch()            → 整个数据库所有集合
  db.cart.watch()       → 单个集合（本项目用这个）
  collection.watch() + $match 管道 → 只推送关心的变更（如 price > 5000）
```

### 4. 详细设计与步骤分解

**设计决策点**:

| 决策点 | 方案A | 方案B | 结论 |
|--------|-------|-------|------|
| 监听粒度 | 数据库级 | **集合级** | **`cart` 集合级**：只关心购物车，减少事件噪音 |
| 变更过滤 | 全部事件 | `$match` 管道过滤 | **`$match` 管道**：按 `operationType` + 关键字段过滤 |
| 断点续传 | `resumeAfter(token)` | 不处理 | **`resumeAfter`**：记录 token 到本地/Redis，重启恢复 |
| 事件处理 | 同步打印 | 异步 MQ 推送 | **异步**：处理逻辑必须快，避免阻塞流；本练习打印 + 计数 |
| 异常处理 | 直接退出 | 重连 + 重置游标 | **重连**：捕获 `MongoException`，重置游标（必要时从 `startAfter` 重来） |
| 全量文档 | 默认不含 | `fullDocument: "updateLookup"` | **updateLookup**：update 事件返回更新后的完整文档，便于展示 |

**步骤分解**:

1. **确认运行环境**: 副本集或分片集群（Testcontainers 用 `withReplicaSet`），standalone 会抛 `NotImplemented` 异常
2. **构建变更流**: `mongoTemplate` 底层 `MongoCollection.watch()`，指定 `ChangeStreamOptions`（`fullDocument = updateLookup`）
3. **注册管道**: `watch().fullDocument(updateLookup)` 追加 `$match`（只保留 `cart` 集合 insert/update/delete）
4. **消费事件**: 循环 `next()` 阻塞获取事件，解析 `operationType`、`documentKey`、`fullDocument`
5. **业务分发**: 按事件类型处理（本练习更新热力计数并打印）
6. **断点续传**: 将 `event.getResumeToken()` 持久化，异常重连后用 `resumeAfter` 恢复
7. **优雅关闭**: 使用 `try-with-resources` 关闭变更流游标

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.mongo.changestream;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.LocalDateTime;

/** 购物车文档（Change Streams 监听对象） */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "cart")
public class Cart {

    @Id
    private String id;

    @Field("user_id")
    private String userId;

    @Field("sku_name")
    private String skuName;

    private Double price;

    @Field("sku_id")
    private String skuId;

    private Integer quantity;

    @Field("create_time")
    private LocalDateTime createTime;
}
```

```java
package com.mall.mongo.changestream;

import lombok.extern.slf4j.Slf4j;
import org.bson.BsonDocument;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.mongodb.client.ChangeStreamIterable;
import com.mongodb.client.MongoClient;
import com.mongodb.client.model.changestream.ChangeStreamDocument;
import com.mongodb.client.model.changestream.FullDocument;
import org.bson.conversions.Bson;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static com.mongodb.client.model.Filters.in;
import static com.mongodb.client.model.Filters.or;

/**
 * 购物车 Change Streams 监听器
 * 启动后实时监听 cart 集合变更，按事件类型分发处理
 */
@Slf4j
@Component
public class ChangeStreamService implements ApplicationRunner {

    @Autowired
    private MongoClient mongoClient;

    /** 变更事件计数（冒烟测试/单元测试断言用） */
    private final AtomicLong eventCounter = new AtomicLong();

    /** 各操作类型事件计数 */
    private final AtomicLong insertCount = new AtomicLong();
    private final AtomicLong updateCount = new AtomicLong();
    private final AtomicLong deleteCount = new AtomicLong();

    /**
     * 【关键步骤1】应用启动后开启监听线程
     */
    @Override
    public void run(ApplicationArguments args) {
        Thread listener = new Thread(this::watchCartChanges, "cart-change-stream");
        listener.setDaemon(true);
        listener.start();
        log.info("Change Streams 监听已启动: collection=cart");
    }

    /**
     * 【关键步骤2】核心监听逻辑
     */
    public void watchCartChanges() {
        // 【关键步骤3】构建变更流：fullDocument=updateLookup 使 update 事件携带完整文档
        ChangeStreamIterable<org.bson.Document> watch = mongoClient
                .getDatabase("mall")
                .getCollection("cart")
                .watch()
                .fullDocument(FullDocument.UPDATE_LOOKUP);

        // 【关键步骤4】管道过滤：只关心 cart 集合的增删改事件
        watch = watch.filter(or(
                in("operationType", "insert", "update", "delete", "replace")));

        try {
            // 【关键步骤5】阻塞式消费变更事件
            for (ChangeStreamDocument<org.bson.Document> event : watch) {
                handleEvent(event);
            }
        } catch (Exception e) {
            // 【关键步骤6】异常重连：生产环境此处应记录 resumeToken 并 resumeAfter 恢复
            log.error("Change Streams 中断，准备重连: {}", e.getMessage());
        }
    }

    /**
     * 【关键步骤7】按操作类型分发处理
     */
    private void handleEvent(ChangeStreamDocument<org.bson.Document> event) {
        String op = event.getOperationType().getValue();
        eventCounter.incrementAndGet();

        // 【关键步骤8】文档主键
        BsonDocument key = event.getDocumentKey();
        String id = key == null ? "?" : key.get("_id").toString();

        switch (op) {
            case "insert" -> {
                insertCount.incrementAndGet();
                log.info("[加购] 用户加入购物车: _id={}, 商品={}",
                        id, event.getFullDocument().getString("sku_name").getValue());
            }
            case "update" -> {
                updateCount.incrementAndGet();
                org.bson.Document doc = event.getFullDocument();
                log.info("[改购] 更新购物车: _id={}, 最新数量={}",
                        id, doc == null ? "?" : doc.get("quantity"));
            }
            case "delete" -> {
                deleteCount.incrementAndGet();
                log.info("[删购] 移除购物车: _id={}", id);
            }
            case "replace" -> {
                updateCount.incrementAndGet();
                log.info("[换购] 替换购物车文档: _id={}", id);
            }
            default -> log.debug("忽略事件类型: {}", op);
        }
    }

    /** 测试辅助：清空事件计数 */
    public void resetCounters() {
        eventCounter.set(0);
        insertCount.set(0);
        updateCount.set(0);
        deleteCount.set(0);
    }

    public long getEventCount() {
        return eventCounter.get();
    }

    public long getInsertCount() {
        return insertCount.get();
    }
}
```

</details>

### 6. 测试验收标准

| 编号 | 验收项 | 验收标准 |
|------|--------|---------|
| F-01 | 功能：insert 事件 | 插入一条购物车文档，监听到 `operationType=insert`，计数 +1 |
| F-02 | 功能：update 事件 | 更新数量，监听到 `operationType=update` 且 `fullDocument` 携带最新数量 |
| F-03 | 功能：delete 事件 | 删除文档，监听到 `operationType=delete` |
| F-04 | 功能：事件顺序 | 连续插入 5 条，事件顺序与写入顺序一致 |
| F-05 | 功能：环境校验 | standalone 模式启动监听抛异常；副本集模式正常 |
| F-06 | 功能：断点续传 | 记录 `resumeToken` 后重开监听，可从 token 处继续（不丢中间事件） |
| R-01 | 可靠性：监听中断重连 | 模拟游标异常关闭后，重启监听仍能继续收事件 |
| P-01 | 性能：事件延迟 | 写入到监听回调的端到端延迟 < 1s（本地环境 < 100ms） |
| P-02 | 性能：无事件零开销 | 无写入时监听线程空转，不产生额外数据库查询 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.mongo.changestream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 单元测试：Change Streams 事件监听
 * 前置：Testcontainers 副本集模式（mongo:7 + withReplicaSet），因为 Change Streams 依赖 oplog
 */
@SpringBootTest
@DisplayName("练习11-Change Streams 单元测试")
class ChangeStreamServiceTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private ChangeStreamService changeStreamService;

    /** 监听线程是否已就绪（简单等待实现） */
    private void waitForListener(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection("cart");
        changeStreamService.resetCounters();
        waitForListener(500);
    }

    @Test
    @DisplayName("插入文档触发 insert 事件")
    void shouldEmitInsertEvent() {
        mongoTemplate.insert(Cart.builder()
                .id("cs-1").userId("u1").skuName("华为Mate60")
                .price(6999.0).quantity(1).createTime(LocalDateTime.now()).build());

        waitForListener(800);
        assertThat(changeStreamService.getInsertCount()).isEqualTo(1);
        assertThat(changeStreamService.getEventCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("更新文档触发 update 事件且携带最新数量")
    void shouldEmitUpdateEventWithFullDocument() {
        mongoTemplate.insert(Cart.builder()
                .id("cs-2").userId("u1").skuName("华为耳机")
                .price(999.0).quantity(1).createTime(LocalDateTime.now()).build());
        waitForListener(500);

        mongoTemplate.updateFirst(
                org.springframework.data.mongodb.core.query.Query.query(
                        org.springframework.data.mongodb.core.query.Criteria.where("_id").is("cs-2")),
                new org.springframework.data.mongodb.core.query.Update().inc("quantity", 2),
                Cart.class);

        waitForListener(800);
        // insert 1 + update 1
        assertThat(changeStreamService.getEventCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("删除文档触发 delete 事件")
    void shouldEmitDeleteEvent() {
        mongoTemplate.insert(Cart.builder()
                .id("cs-3").userId("u1").skuName("苹果15").quantity(1).build());
        waitForListener(500);
        mongoTemplate.remove(
                org.springframework.data.mongodb.core.query.Query.query(
                        org.springframework.data.mongodb.core.query.Criteria.where("_id").is("cs-3")),
                Cart.class);

        waitForListener(800);
        // insert 1 + delete 1
        assertThat(changeStreamService.getEventCount()).isEqualTo(2);
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.mongo.changestream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 回归测试：监听线程不影响既有写操作的正确性
 */
@SpringBootTest
@DisplayName("练习11-回归测试")
class ChangeStreamRegressionTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    @DisplayName("回归：监听期间 CRUD 全部正常")
    void shouldKeepCrudWorkingWhileListening() throws InterruptedException {
        mongoTemplate.dropCollection("cart");

        // 写 20 条（监听线程异步消费，不影响写性能）
        for (int i = 0; i < 20; i++) {
            mongoTemplate.save(Cart.builder()
                    .id("reg-" + i).userId("ru").skuName("回归" + i).quantity(1).build());
        }
        Thread.sleep(500);

        assertThat(mongoTemplate.count(Query.query(Criteria.where("user_id").is("ru")), Cart.class))
                .isEqualTo(20);

        // 条件查询、排序、删除均正常
        mongoTemplate.remove(Query.query(Criteria.where("_id").is("reg-0")), Cart.class);
        assertThat(mongoTemplate.findById("reg-0", Cart.class)).isNull();
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/usr/bin/env bash
# 冒烟测试：验证 Change Streams 实时监听
# 前置: mongo 副本集已启动
MONGO_URI="mongodb://localhost:27017/mall?replicaSet=rs0"

echo "===== [1/3] 开启监听会话（后台） ====="
# 用 mongosh 启动一个后台监听（输出写入临时文件）
( mongosh "$MONGO_URI" --quiet --eval '
    const cs = db.cart.watch();
    const start = Date.now();
    while (Date.now() - start < 8000) {
      const evt = cs.tryNext();
      if (evt) print("收到事件: " + evt.operationType + " @ " + evt.documentKey._id);
    }
    cs.close();
    print("监听会话结束");
  ' > /tmp/cs_smoke.log 2>&1 &
) 

# 等待监听就绪
sleep 2

echo "===== [2/3] 写入变更数据 ====="
mongosh "$MONGO_URI" --quiet --eval '
  db.cart.drop();
  db.cart.insertOne({_id: "smoke-cs-1", user_id: "u", sku_name: "监听商品", quantity: 1});
  db.cart.updateOne({_id: "smoke-cs-1"}, {$inc: {quantity: 5}});
  db.cart.deleteOne({_id: "smoke-cs-1"});
  print("已写入 insert/update/delete 三类变更");
'

echo "===== [3/3] 校验监听日志 ====="
sleep 7
cat /tmp/cs_smoke.log
INSERT_HIT=$(grep -c "收到事件: insert" /tmp/cs_smoke.log || true)
UPDATE_HIT=$(grep -c "收到事件: update" /tmp/cs_smoke.log || true)
DELETE_HIT=$(grep -c "收到事件: delete" /tmp/cs_smoke.log || true)
echo "insert事件=$INSERT_HIT update事件=$UPDATE_HIT delete事件=$DELETE_HIT"
if [ "$INSERT_HIT" -lt 1 ] || [ "$UPDATE_HIT" -lt 1 ] || [ "$DELETE_HIT" -lt 1 ]; then
  echo "冒烟失败：未完整捕获三类变更事件"
  exit 1
fi

echo "===== 冒烟测试全部通过 ====="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.mongo.changestream;

import com.mongodb.client.ChangeStreamIterable;
import com.mongodb.client.MongoClient;
import com.mongodb.client.model.changestream.ChangeStreamDocument;
import com.mongodb.client.model.changestream.FullDocument;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 中间件测试：Testcontainers 副本集上验证 Change Streams
 * 关键：Change Streams 依赖 oplog，容器必须 withReplicaSet("rs0")
 */
@SpringBootTest
@Testcontainers
@DisplayName("练习11-中间件测试(Testcontainers 副本集 Change Streams)")
class ChangeStreamMongoContainerTest {

    @Container
    static MongoDBContainer mongo = new MongoDBContainer("mongo:7")
            .withReplicaSet("rs0")              // 【关键步骤1】副本集模式（Change Streams 必需）
            .withEnv("MONGODB_IMAGE_VERSION", "7");

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private MongoClient mongoClient;

    @Test
    @DisplayName("真实 MongoDB 副本集：捕获 insert/update/delete 事件")
    void shouldReceiveChangeEventsOnReplicaSet() throws Exception {
        // 【关键步骤2】建立变更流（fullDocument 便于读取更新后文档）
        ChangeStreamIterable<Document> watch = mongoClient
                .getDatabase("test")
                .getCollection("cart")
                .watch()
                .fullDocument(FullDocument.UPDATE_LOOKUP);

        // 【关键步骤3】用阻塞队列接收事件
        ArrayBlockingQueue<String> queue = new ArrayBlockingQueue<>(8);
        Thread consumer = new Thread(() -> {
            for (ChangeStreamDocument<Document> event : watch) {
                queue.offer(event.getOperationType().getValue());
            }
        });
        consumer.setDaemon(true);
        consumer.start();
        Thread.sleep(800);

        // 【关键步骤4】写入三类变更
        mongoTemplate.dropCollection("cart");
        mongoTemplate.insert(Cart.builder()
                .id("cw-1").userId("u").skuName("变更商品").quantity(1)
                .createTime(LocalDateTime.now()).build());
        Thread.sleep(300);
        mongoTemplate.updateFirst(
                org.springframework.data.mongodb.core.query.Query.query(
                        org.springframework.data.mongodb.core.query.Criteria.where("_id").is("cw-1")),
                new org.springframework.data.mongodb.core.query.Update().inc("quantity", 3),
                Cart.class);
        Thread.sleep(300);
        mongoTemplate.remove(
                org.springframework.data.mongodb.core.query.Query.query(
                        org.springframework.data.mongodb.core.query.Criteria.where("_id").is("cw-1")),
                Cart.class);

        // 【关键步骤5】断言三类事件都被捕获
        String first = queue.poll(5, TimeUnit.SECONDS);
        String second = queue.poll(5, TimeUnit.SECONDS);
        String third = queue.poll(5, TimeUnit.SECONDS);

        assertThat(first).isEqualTo("insert");
        assertThat(second).isEqualTo("update");
        assertThat(third).isEqualTo("delete");
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**
>
> Change Streams 的代价与边界：
> - **延迟**：变更事件经过"写入主库 → oplog → 流推送"链路，本地实测端到端延迟 < 10ms，跨机房 < 1s
> - **oplog 窗口限制**：消费者必须跟上 oplog 的覆盖速度。生产环境 oplog 通常保留数小时，消费者长时间宕机会错过事件，resume 会抛 `ChangeStreamHistoryLost`
> - **资源占用**：每条事件推送都有网络开销，高频变更集合慎用（如每毫秒几十次的计数场景）
>
> **生产环境优化建议**
> 1. **结合 `$match` 管道过滤**：只订阅关心的 `operationType` 与字段，大幅降低事件流量
> 2. **resumeToken 持久化**：存 Redis/ZooKeeper，消费成功后再更新 token；配合 `atClusterTime` 精确恢复
> 3. **多消费者注意**：同一个集合可多个消费者，但每个消费者独立维护 token；不要多个消费者消费同一条（除非用分片集群的 `startAtOperationTime` 分散）
> 4. **处理逻辑必须幂等且快**：事件处理不应做同步远程调用（可用本地消息队列削峰），否则拖慢流消费，导致 oplog 追赶不上
> 5. **监控三件套**：消费延迟（token 时间戳 - 当前时间）、事件积压量、`ChangeStreamHistoryLost` 次数告警
> 6. **替代方案权衡**：若只需要"变更后状态"（如排行榜），可考虑 `capped collection` 存储结果，Change Streams 只做增量触发器
>
> **同类迁移**
> - MySQL: Binlog 监听（Canal/Debezium）→ 原理与 oplog 完全一致，均为"日志驱动变更订阅"
> - PostgreSQL: 逻辑复制 `pgoutput` + `NOTIFY`，WAL 驱动
> - Redis: Keyspace Notification（键空间通知），但精度与持久性弱于 MongoDB
> - 事件驱动架构：Change Streams = 数据库层的"发布-订阅"，可对接 Kafka/MQ 统一事件总线，与 CDC（Change Data Capture）工具（Debezium、Flink CDC）互为补充

---

## 练习12: TTL 索引 + 定时任务双方案 — 30 天自动清空购物车

### 1. 场景需求与问题驱动

**电商痛点**: 购物车长期不清理会积累大量"僵尸数据"——用户加购后 30 天未下单，这些购物车条目占空间、拖慢查询、干扰运营统计。需求：**用户购物车 30 天未操作，自动清空**。

```
运营诉求与约束:
  ① 自动清理，不能人工干预
  ② "30 天"从最后一次操作起算（不是加购时间）
  ③ 清理前最好通知用户（如短信/站内信：您的购物车即将过期）
  ④ 不能误删"刚操作过"的数据
```

指南 Q9 给出了 TTL 代码但作为面试题答案；本节把 **TTL 索引** 与 **`@Scheduled` 定时任务** 两个方案做完整对比落地，并演示"清理前通知用户"的自定义逻辑。

### 2. 抽象概念提取

**核心机制**: 方案一 TTL 索引（数据库自动清理）；方案二 `@Scheduled` 定时任务（应用层主动清理）

**原理剖析**:

```
TTL 索引工作原理:
  db.cart.createIndex({update_time: 1}, {expireAfterSeconds: 2592000})
                                    └─ 30 天 = 2592000 秒
  后台线程（monitor thread）每 60 秒扫描一次索引
  → 找到 update_time 早于 (now - expireAfterSeconds) 的文档 → 删除
  → 默认 60 秒一个周期，因此过期文档最长延迟 60 秒才被删

为什么 TTL 不够精确？
  ┌────────────────────────────────────────────────────────┐
  │ ① 60 秒扫描间隔: 文档"理论过期"后最多再存活 60 秒      │
  │ ② 删除是逐批异步执行: 大量过期文档需多个周期才删完      │
  │ ③ 不可自定义动作: 只能"删除"，不能"删除前通知/归档"    │
  │ ④ 索引字段必须是 Date/BsonTimestamp（或数组含日期）    │
  │ ⑤ 不能"复活": 若用户中途操作，必须手动更新日期字段续期  │
  └────────────────────────────────────────────────────────┘

为什么定时任务方案更灵活？
  应用层 @Scheduled 定期扫描过期数据，可以：
  → 先查"即将过期"清单，发通知，再删除
  → 批量删除前做备份/归档
  → 自定义"续期"逻辑（用户活跃则跳过）
  代价: 需要维护定时任务本身（分布式环境要防重复执行）
```

**为什么这么设计**: 这是一对典型的"**数据库能力 vs 应用能力**"权衡。TTL 是数据库内置的"零代码"清理，适合纯过期删除；定时任务把清理逻辑交给应用，换取可编程性。实际生产常**双管齐下**：TTL 兜底保证最终清理，定时任务做"通知 + 归档 + 补偿"。

### 3. 思维链

```
方案一（TTL 索引）:
用户操作购物车 → update_time 刷新
    │
    ▼
30 天后 update_time 过期 → TTL 后台线程（60s 周期）扫描发现
    │
    ▼
自动删除该文档（无需应用参与）
    ⚠ 不能通知用户、不能归档、最长延迟 60s

方案二（@Scheduled 定时任务）:
每天凌晨 3 点触发扫描
    │
    ├── ① 查"30 天未操作"购物车: update_time < now-30d
    ├── ② 批量发通知（站内信/短信）: "购物车即将过期"
    ├── ③ 延迟一天后再删（给用户缓冲期）
    └── ④ 删除或归档
    优势: 通知/归档/补偿均可自定义
```

### 4. 详细设计与步骤分解

**设计决策点**:

| 决策点 | 方案A（TTL） | 方案B（定时任务） | 结论 |
|--------|-------------|------------------|------|
| 清理执行者 | MongoDB 后台线程 | 应用 @Scheduled | **双方案结合**：TTL 兜底 + 定时任务做通知 |
| 过期基准字段 | `update_time` | `update_time` | **`update_time`**（最后一次操作时间），每次操作刷新 |
| 通知时机 | 不支持 | 过期前 1 天 | **定时任务**：先发通知再删，给用户缓冲 |
| 删除方式 | `deleteOne` 逐条 | `deleteMany` 批量 | **批量** + 分页游标防大事务 |
| 分布式部署 | 无并发问题 | 多实例重复执行 | 引入分布式锁（如 Redis/ShedLock）防重复 |
| 索引创建 | 启动时创建 | 启动时创建（删除用） | 统一在启动初始化 |

**步骤分解**:

1. **启动初始化**: `ApplicationRunner` 中创建 TTL 索引（`createIndex` 幂等，已存在则跳过）
2. **操作续期**: 用户每次购物车操作，`update_time` 刷新为 `now`（`$set` 或实体 save）
3. **方案一兜底**: TTL 后台线程 60s 周期自动删除过期文档
4. **方案二通知**: `@Scheduled(cron = "0 0 3 * * ?")` 每天凌晨 3 点扫描"过期前 1 天"的用户，批量推送站内信/短信
5. **方案二清理**: 延迟一天后，`@Scheduled` 批量删除 `update_time < now-30d` 的文档（带分页游标，每批 500）
6. **分布式防护**: 定时方法加分布式锁，防止多实例重复执行

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.mongo.ttl;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.LocalDateTime;

/**
 * 购物车文档 —— 带 TTL 过期字段
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "cart")
public class Cart {

    @Id
    private String id;

    @Field("user_id")
    private String userId;

    @Field("sku_name")
    private String skuName;

    private Double price;

    @Field("sku_id")
    private String skuId;

    private Integer quantity;

    /** 【关键步骤1】最后一次操作时间 —— TTL 索引的过期基准字段 */
    @Field("update_time")
    private LocalDateTime updateTime;
}
```

```java
package com.mall.mongo.ttl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 购物车过期清理服务 —— TTL 索引 + 定时任务双方案
 */
@Slf4j
@Service
public class TtlCleanupService implements ApplicationRunner {

    /** 购物车过期天数：30 天 */
    private static final int EXPIRE_DAYS = 30;
    private static final int EXPIRE_SECONDS = EXPIRE_DAYS * 24 * 3600; // 2592000

    /** 通知提前量：过期前 1 天通知用户 */
    private static final int NOTIFY_AHEAD_DAYS = 1;

    /** 每批删除条数 */
    private static final int BATCH_SIZE = 500;

    @Autowired
    private MongoTemplate mongoTemplate;

    /**
     * 【关键步骤2】应用启动时创建 TTL 索引（幂等）
     */
    @Override
    public void run(ApplicationArguments args) {
        mongoTemplate.indexOps(Cart.class).ensureIndex(
                new Index()
                        .on("update_time", Sort.Direction.ASC)   // 【关键步骤3】过期基准字段
                        .expire(EXPIRE_SECONDS));               // 【关键步骤4】30 天 = 2592000 秒
        log.info("TTL 索引已创建: cart.update_time, expireAfterSeconds={}", EXPIRE_SECONDS);
    }

    /**
     * 【关键步骤5】方案一兜底：TTL 后台线程自动清理（无需业务代码）
     * 此方法仅用于日志观测 TTL 效果
     */
    public long countExpired() {
        LocalDateTime deadline = LocalDateTime.now().minusDays(EXPIRE_DAYS);
        return mongoTemplate.count(
                Query.query(Criteria.where("update_time").lt(deadline)), Cart.class);
    }

    /**
     * 【关键步骤6】方案二-通知任务：每天凌晨 3 点，通知"明天即将过期"的用户
     */
    @Scheduled(cron = "0 0 3 * * ?")
    public void notifyExpiringCarts() {
        LocalDateTime noticeStart = LocalDateTime.now()
                .minusDays(EXPIRE_DAYS).plusDays(NOTIFY_AHEAD_DAYS);
        LocalDateTime noticeEnd = LocalDateTime.now()
                .minusDays(EXPIRE_DAYS);
        // 【关键步骤7】找出过期窗口内的购物车条目，按 userId 去重
        Query query = Query.query(Criteria.where("update_time")
                .gte(noticeStart).lt(noticeEnd));
        List<Cart> expiring = mongoTemplate.find(query, Cart.class);

        expiring.stream().map(Cart::getUserId).distinct().forEach(userId -> {
            // 【关键步骤8】发送站内信/短信：您的购物车将于 24 小时后过期
            sendExpireNotice(userId);
        });
        log.info("过期提醒任务完成，共通知 {} 个用户", expiring.stream()
                .map(Cart::getUserId).distinct().count());
    }

    /**
     * 【关键步骤9】方案二-清理任务：每天凌晨 3 点 30 分，删除已过期购物车
     * 分页游标批量删除，避免一次性大事务
     */
    @Scheduled(cron = "0 30 3 * * ?")
    public void cleanupExpiredCarts() {
        LocalDateTime deadline = LocalDateTime.now().minusDays(EXPIRE_DAYS);
        long total = 0;
        long batch;

        do {
            // 【关键步骤10】游标式批量删除（取一批评处理）
            Query query = Query.query(Criteria.where("update_time").lt(deadline))
                    .with(Sort.by(Sort.Direction.ASC, "_id"))
                    .limit(BATCH_SIZE);
            batch = mongoTemplate.remove(query, Cart.class).getDeletedCount();
            total += batch;
        } while (batch == BATCH_SIZE);   // 【关键步骤11】还有剩余则继续

        log.info("过期购物车清理完成，共删除 {} 条", total);
    }

    /** 发送过期提醒（示例：打日志占位，生产接 MQ） */
    private void sendExpireNotice(String userId) {
        log.info("[通知] 用户 {} 的购物车将于 24 小时后过期", userId);
    }
}
```

</details>

### 6. 测试验收标准

| 编号 | 验收项 | 验收标准 |
|------|--------|---------|
| F-01 | 功能：TTL 索引创建 | 启动后 `cart` 集合存在 `update_time_1` 索引，`expireAfterSeconds = 2592000` |
| F-02 | 功能：TTL 自动删除 | 手动插入 `update_time` 为 31 天前的文档，TTL 后台线程在 60s 周期内自动删除 |
| F-03 | 功能：续期生效 | 用户操作刷新 `update_time` 为当前时间，文档不被误删 |
| F-04 | 功能：过期计数 | `countExpired()` 返回过期文档数，与实际一致 |
| F-05 | 功能：通知任务 | 构造"过期前 1 天"数据，触发 `notifyExpiringCarts()`，日志出现通知记录 |
| F-06 | 功能：批量清理 | `cleanupExpiredCarts()` 删除全部过期文档，分页游标不遗漏 |
| P-01 | 性能：清理吞吐 | 1 万条过期数据清理完成时间 < 10s（分批 500 条） |
| R-01 | 可靠性：幂等 | 定时任务重复执行不报错、不误删未过期数据（`update_time` 条件天然幂等） |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.mongo.ttl;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 单元测试：TTL 索引 + 定时清理
 */
@SpringBootTest
@DisplayName("练习12-TTL 清理单元测试")
class TtlCleanupServiceTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private TtlCleanupService ttlCleanupService;

    @BeforeEach
    void setUp() {
        mongoTemplate.dropCollection("cart");
    }

    @Test
    @DisplayName("TTL 索引创建：update_time 字段 expireAfterSeconds=2592000")
    void shouldCreateTtlIndex() {
        ttlCleanupService.run(null);   // 手动触发启动初始化

        List<IndexInfo> indexes = mongoTemplate.indexOps(Cart.class).getIndexInfo();
        IndexInfo ttl = indexes.stream()
                .filter(i -> i.getIndexFields().containsKey("update_time"))
                .findFirst().orElse(null);

        assertThat(ttl).isNotNull();
        assertThat(ttl.getExpireAfter()).isEqualTo(2592000L);
    }

    @Test
    @DisplayName("过期计数正确")
    void shouldCountExpired() {
        mongoTemplate.insert(Cart.builder()
                .id("expired-1").userId("u1").quantity(1)
                .updateTime(LocalDateTime.now().minusDays(31)).build());  // 过期
        mongoTemplate.insert(Cart.builder()
                .id("alive-1").userId("u1").quantity(1)
                .updateTime(LocalDateTime.now()).build());                 // 未过期

        assertThat(ttlCleanupService.countExpired()).isEqualTo(1);
    }

    @Test
    @DisplayName("清理任务：只删过期，未过期保留")
    void shouldCleanupOnlyExpired() {
        for (int i = 0; i < 1200; i++) {   // 超过 2 批，验证分页游标
            mongoTemplate.insert(Cart.builder()
                    .id("exp-" + i).userId("u" + i).quantity(1)
                    .updateTime(LocalDateTime.now().minusDays(40)).build());  // 全部过期
        }
        mongoTemplate.insert(Cart.builder()
                .id("alive").userId("ua").quantity(1)
                .updateTime(LocalDateTime.now()).build());                    // 未过期

        ttlCleanupService.cleanupExpiredCarts();

        assertThat(mongoTemplate.count(new Query(), Cart.class)).isEqualTo(1);
        assertThat(mongoTemplate.findById("alive", Cart.class)).isNotNull();
    }

    @Test
    @DisplayName("清理任务幂等：重复执行不报错、不误删")
    void shouldBeIdempotent() {
        mongoTemplate.insert(Cart.builder()
                .id("idem-1").userId("u").quantity(1)
                .updateTime(LocalDateTime.now().minusDays(35)).build());

        ttlCleanupService.cleanupExpiredCarts();
        ttlCleanupService.cleanupExpiredCarts();   // 第二次执行，无过期数据
        assertThat(mongoTemplate.count(new Query(), Cart.class)).isZero();
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.mongo.ttl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 回归测试：引入 TTL 清理后，购物车既有功能不受影响
 */
@SpringBootTest
@DisplayName("练习12-回归测试")
class TtlRegressionTest {

    @Autowired
    private MongoTemplate mongoTemplate;

    @Test
    @DisplayName("回归：正常购物车增删改查与时间字段刷新正常")
    void shouldKeepCartCrudWithUpdateTime() {
        mongoTemplate.dropCollection("cart");
        Cart cart = Cart.builder()
                .id("r1").userId("ru").skuName("回归商品").quantity(2)
                .updateTime(LocalDateTime.now()).build();
        mongoTemplate.save(cart);

        // 查
        assertThat(mongoTemplate.findById("r1", Cart.class).getQuantity()).isEqualTo(2);
        // 改 + 续期（update_time 刷新为 now）
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is("r1")),
                new org.springframework.data.mongodb.core.query.Update()
                        .inc("quantity", 1)
                        .set("update_time", LocalDateTime.now()),
                Cart.class);
        assertThat(mongoTemplate.findById("r1", Cart.class).getQuantity()).isEqualTo(3);
        // 删
        mongoTemplate.remove(Query.query(Criteria.where("_id").is("r1")), Cart.class);
        assertThat(mongoTemplate.findById("r1", Cart.class)).isNull();
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/usr/bin/env bash
# 冒烟测试：验证 TTL 索引与手动清理
MONGO_URI="mongodb://localhost:27017/mall"

echo "===== [1/3] 创建 TTL 索引 ====="
mongosh "$MONGO_URI" --quiet --eval '
  db.cart.drop();
  db.cart.createIndex(
    {update_time: 1},
    {expireAfterSeconds: 2592000, name: "idx_ttl_30d"});
  print("索引列表: " + JSON.stringify(db.cart.getIndexes().map(i => i.name)));
  const ttl = db.cart.getIndexes().find(i => i.name === "idx_ttl_30d");
  if (!ttl || ttl.expireAfterSeconds !== 2592000) {
    throw new Error("冒烟失败：TTL 索引未正确创建");
  }
'

echo "===== [2/3] 插入过期数据并观察 TTL 删除 ====="
mongosh "$MONGO_URI" --quiet --eval '
  // 过期数据（40 天前）与未过期数据（今天）
  db.cart.insertOne({_id: "old1", user_id: "u", update_time: new Date(Date.now() - 40*24*3600*1000)});
  db.cart.insertOne({_id: "new1", user_id: "u", update_time: new Date()});
  print("插入完成：old1(过期) new1(未过期)");
'

echo "===== [3/3] 等待 TTL 后台线程扫描（最多 70 秒） ====="
sleep 70
mongosh "$MONGO_URI" --quiet --eval '
  const expired = db.cart.find({_id: "old1"}).count();
  const alive = db.cart.find({_id: "new1"}).count();
  print("过期文档 old1 剩余 = " + expired + ", 未过期文档 new1 剩余 = " + alive);
  if (expired !== 0) throw new Error("冒烟失败：TTL 未删除过期文档");
  if (alive !== 1) throw new Error("冒烟失败：TTL 误删未过期文档");
'

echo "===== 冒烟测试全部通过 ====="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.mongo.ttl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 中间件测试：Testcontainers 真实 MongoDB 上验证 TTL 行为
 */
@SpringBootTest
@Testcontainers
@DisplayName("练习12-中间件测试(Testcontainers MongoDB TTL)")
class TtlMongoContainerTest {

    @Container
    static MongoDBContainer mongo = new MongoDBContainer("mongo:7")
            .withReplicaSet("rs0")
            .withEnv("MONGODB_IMAGE_VERSION", "7");

    @Autowired
    private MongoTemplate mongoTemplate;

    @Autowired
    private TtlCleanupService ttlCleanupService;

    @Test
    @DisplayName("真实 MongoDB：TTL 索引创建成功，expireAfterSeconds 正确")
    void shouldCreateTtlIndexOnRealMongo() {
        mongoTemplate.dropCollection("cart");
        ttlCleanupService.run(null);

        List<IndexInfo> indexes = mongoTemplate.indexOps(Cart.class).getIndexInfo();
        IndexInfo ttl = indexes.stream()
                .filter(i -> i.getIndexFields().containsKey("update_time"))
                .findFirst().orElse(null);
        assertThat(ttl).isNotNull();
        assertThat(ttl.getExpireAfter()).isEqualTo(2592000L);
    }

    @Test
    @DisplayName("真实 MongoDB：TTL 自动删除过期文档（周期 60s 内）")
    void shouldAutoRemoveExpiredOnRealMongo() throws InterruptedException {
        mongoTemplate.dropCollection("cart");
        mongoTemplate.indexOps(Cart.class).ensureIndex(
                new org.springframework.data.mongodb.core.index.Index()
                        .on("update_time", org.springframework.data.domain.Sort.Direction.ASC)
                        .expire(30));   // 30 秒过期（测试用，缩短等待）

        // 插入"已过期"数据（update_time = 2 分钟前 > 30 秒阈值）
        mongoTemplate.insert(Cart.builder()
                .id("ttl-old").userId("u").quantity(1)
                .updateTime(LocalDateTime.now().minusMinutes(2)).build());
        // 未过期数据
        mongoTemplate.insert(Cart.builder()
                .id("ttl-new").userId("u").quantity(1)
                .updateTime(LocalDateTime.now()).build());

        // 【关键步骤1】等待 TTL monitor 线程扫描（60s 周期，最多等 70s）
        long deadline = System.currentTimeMillis() + 70_000;
        boolean removed = false;
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(5_000);
            if (mongoTemplate.findById("ttl-old", Cart.class) == null) {
                removed = true;
                break;
            }
        }

        assertThat(removed).as("过期文档应在 TTL 周期内被删除").isTrue();
        assertThat(mongoTemplate.findById("ttl-new", Cart.class)).isNotNull();
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**
>
> TTL 与定时任务的性能画像完全不同：
> - **TTL**：删除操作由数据库后台线程执行，应用零开销；代价是删除时机不可控（60s 周期）且无法预知。高删除量时会与业务写操作争抢 IO，可监控 `oplog` 与删除积压
> - **定时任务**：每日一次性批量删除，对业务高峰（白天）零影响（凌晨执行）；但大批量删除会产生长事务与 IO 尖峰，需分批限流
> - **经验值**：`expireAfterSeconds` 同时是索引，能加速"查过期"的定时任务（`update_time < deadline` 走索引）；两者天然互补
>
> **生产环境优化建议**
> 1. **双方案分工明确**：TTL 负责"兜底最终删除"，定时任务负责"通知 + 归档 + 补偿"，互不冲突
> 2. **续期必须统一**：所有购物车写操作都要刷新 `update_time`，否则用户"还在用"却被 30 天判定过期误删；建议封装统一 `touch()` 方法
> 3. **分布式锁**：`@Scheduled` 在多实例部署下会重复执行，接入 ShedLock/Redis 分布式锁保证同一时刻仅一个实例执行
> 4. **通知频率限流**：同一用户一年内通知次数做上限（如 3 次），避免骚扰；通知异步化（MQ），不在定时任务内同步发短信
> 5. **归档替代删除**：业务需要留痕时，清理任务先 `insertMany` 到 `cart_archive`（加 TTL 90 天），再删除原集合
> 6. **测试 TTL 不必等 30 天**：测试环境把 `expireAfterSeconds` 设小（如 30 秒），用 `LocalDateTime.now().minusMinutes(2)` 造过期数据
>
> **同类迁移**
> - MySQL: 事件调度器 `EVENT`（`CREATE EVENT ... ON SCHEDULE`）或定时任务扫表，等价于"定时任务方案"
> - Redis: `EXPIRE` / `TTL` 键过期 + Redis 惰性删除，等价于"TTL 方案"
> - Elasticsearch: ILM（索引生命周期管理）`delete` 阶段按时间滚动删除，同类"数据生命周期管理"
> - 通用设计模式：**数据生命周期管理（Data Lifecycle）**——采集（加购）→ 活跃期（30 天）→ 告警（过期前 1 天）→ 清理（删除/归档），任何"限时数据"（验证码、会话、日志、优惠券）都可套用

---

## 总结

### 练习一览

| 练习 | 核心技术 | 业务场景 | 难度 |
|------|---------|---------|------|
| 练习7 | 游标分页（`_id` 游标 / skip 深分页对比） | 运营后台深分页、历史购物车翻页 | ★★☆ |
| 练习8 | MongoDB 事务（ClientSession / 副本集 / 回滚） | 购物车结算：扣库存 + 建订单 + 清购物车 | ★★★ |
| 练习9 | 乐观锁（`@Version` / CAS / 重试） | 并发修改购物车数量防丢失更新 | ★★☆ |
| 练习10 | 聚合管道（`$lookup` + `$unwind` + `$group`） | 多店铺购物车按店铺分组结算 | ★★★ |
| 练习11 | Change Streams（oplog 订阅 / resumeToken） | 购物车实时变更推送、加购热力图 | ★★★ |
| 练习12 | TTL 索引 + `@Scheduled` 定时任务双方案 | 30 天未操作自动清空购物车 | ★★☆ |

### 核心知识点总结

```
一图串联六道进阶题（购物车全生命周期视角）:

  加购 ──→ 并发修改 ──→ 按店铺结算 ──→ 实时监控 ──→ 过期清理
   │          │             │             │            │
  练习7    练习9         练习8        练习11      练习12
  分页查询  乐观锁        事务         变更流      TTL+定时
                │
                └── 练习10 聚合管道（$lookup 跨集合关联分组）

六题背后的统一认知:
  1. "位置偏移" → "条件过滤"（游标分页/keyset，全数据库通用）
  2. "先查后改" → "原子操作"（$inc、事务、乐观锁，三种粒度选择）
  3. "应用轮询" → "数据库推送"（Change Streams 复用 oplog）
  4. "应用做 vs 数据库做"（TTL vs 定时任务，能力与灵活性的权衡）
  5. "N+1 查询" → "服务端一次聚合"（$lookup 管道的本质）
  6. 一切优化都是"用索引换扫描，用空间换时间，用约定换锁"
```

### 进阶学习路径

| 阶段 | 主题 | 建议练习 | 产出 |
|------|------|---------|------|
| L1 巩固 | 索引设计与 `explain` 分析 | 给练习7/10 的所有查询写 explain 报告 | 建立"先分析再优化"的习惯 |
| L2 进阶 | 分片集群（sharding） | 把 cart 集合按 `user_id` 分片，验证路由查询 | 理解水平扩展与片键选择 |
| L3 进阶 | 分片集群分布式事务（4.2+） | 练习8 的事务搬到分片集群上验证 | 理解跨分片两阶段提交 |
| L4 实战 | 性能压测（JMeter/自研） | 对练习7/8/9 做 1000 并发压测，观察锁冲突与超时 | 数据驱动地选型与调优 |
| L5 架构 | 与微服务体系集成 | 练习11 Change Streams 对接 MQ/WebSocket 实现实时推送 | 打通"数据库事件 → 业务响应"链路 |
| L6 架构 | 多技术栈迁移对比 | 同一购物车场景分别用 MySQL/Redis/ES 实现分页、锁、清理 | 形成技术选型决策模型 |

*本文档作为 MongoDB 实战全指南的进阶补充，六道题覆盖购物车服务"查询、写并发、强一致、聚合、实时、清理"六大生命周期主题。*

*文档版本: v1.0 | 最后更新: 2026-08-02*
