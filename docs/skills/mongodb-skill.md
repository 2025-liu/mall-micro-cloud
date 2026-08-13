# MongoDB Skill — 文档数据库中间件

> **一句话定位**：MongoDB 是面向文档的 NoSQL 数据库，在 mall-micro-cloud 中采用扁平文档模型存储购物车数据，利用文档模型的高灵活性支撑复杂的业务场景。
> **项目模块**：mall-cart-service（购物车数据存储）
> **版本**：MongoDB 7.0 / Spring Data MongoDB 4.0+

---

## 1. 核心概念

### 1.1 从 SQL 思维到文档思维
| SQL 概念 | MongoDB 概念 | 说明 |
|----------|-------------|------|
| Database | Database | 数据库，同级别 |
| Table | Collection | 集合，表结构对应 |
| Row | Document | 文档，BSON 格式 |
| Column | Field | 字段，键值对 |
| Primary Key | _id | 自动生成 ObjectId |
| Index | Index | 索引机制类似 |
| JOIN | $lookup | 聚合管道实现关联查询 |
| Transactions | Transactions | 4.0 开始支持多文档事务 |

### 1.2 文档模型设计
- **扁平模型**：所有字段在同一层级，适合确定性查询
- **嵌套模型**：字段包含子文档/数组，适合包含关系、一对多
- **引用模型**：文档间通过 _id 引用，类似外键

### 1.3 核心特性
- 自动分片（Sharding），基于 shard key
- 副本集（Replica Set），自动故障转移
- 聚合管道（Aggregation Pipeline），复杂数据处理
- Change Streams，订阅数据变更
- TTL 索引，自动过期数据清理

---

## 2. 配置模板

### 2.1 Spring Data MongoDB 配置
```yaml
spring:
  data:
    mongodb:
      host: 192.168.150.101
      port: 27017
      database: mall_cart
      username: ${MONGO_USER:}
      password: ${MONGO_PASS:}
      authentication-database: admin
```

### 2.2 MongoDB 配置类
```java
package itcast.cloud.mall.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.convert.DefaultMongoTypeMapper;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;

@Configuration
public class MongoConfig {

    @Bean
    public MongoTemplate mongoTemplate(MongoDatabaseFactory factory, MappingMongoConverter converter) {
        // 去除 _class 字段
        converter.setTypeMapper(new DefaultMongoTypeMapper(null));
        return new MongoTemplate(factory, converter);
    }
}
```

---

## 3. 代码示例

### 3.1 购物车实体
```java
package itcast.cloud.mall.cart.domain.entity;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Document(collection = "carts")
public class Cart {
    @Id
    private String id;
    private Long userId;
    private List<CartItem> items;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    @Data
    public static class CartItem {
        private Long skuId;
        private String skuName;
        private Integer quantity;
        private BigDecimal price;
        private Boolean checked;
    }
}
```

### 3.2 购物车服务
```java
package itcast.cloud.mall.cart.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CartServiceImpl implements ICartService {

    private final MongoTemplate mongoTemplate;

    @Override
    public Cart getCartByUserId(Long userId) {
        Query query = new Query(Criteria.where("userId").is(userId));
        return mongoTemplate.findOne(query, Cart.class);
    }

    @Override
    public void addItem(Long userId, CartItem item) {
        Query query = new Query(Criteria.where("userId").is(userId)
                .and("items.skuId").ne(item.getSkuId()));
        Update update = new Update()
                .push("items", item)
                .set("updateTime", LocalDateTime.now());
        mongoTemplate.upsert(query, update, Cart.class);
    }

    @Override
    public void updateQuantity(Long userId, Long skuId, Integer quantity) {
        Query query = new Query(Criteria.where("userId").is(userId)
                .and("items.skuId").is(skuId));
        Update update = new Update()
                .set("items.$.quantity", quantity)
                .set("updateTime", LocalDateTime.now());
        mongoTemplate.updateFirst(query, update, Cart.class);
    }

    @Override
    public void removeItem(Long userId, Long skuId) {
        Query query = new Query(Criteria.where("userId").is(userId));
        Update update = new Update()
                .pull("items", Query.query(Criteria.where("skuId").is(skuId)))
                .set("updateTime", LocalDateTime.now());
        mongoTemplate.updateFirst(query, update, Cart.class);
    }
}
```

### 3.3 聚合管道示例
```java
// 统计购物车商品总价
Aggregation aggregation = Aggregation.newAggregation(
    Aggregation.match(Criteria.where("userId").is(userId)),
    Aggregation.unwind("items"),
    Aggregation.group().sum(
        Aggregation.arithmeticOp()
            .multiplyOf("items.price", "items.quantity")
    ).as("totalPrice")
);
AggregationResults<CartSummary> results = mongoTemplate.aggregate(
    aggregation, "carts", CartSummary.class
);
```

---

## 4. 场景实战

### 4.1 扁平 vs 嵌套设计
**扁平**：每个商品独立文档，适合频繁修改单个商品
**嵌套**：购物车文档包含商品数组，适合一次查询全部

### 4.2 游标分页
避免大偏移量 skip/limit，使用 _id 游标：
```java
Query query = new Query()
    .addCriteria(Criteria.where("_id").gt(lastId))
    .limit(pageSize)
    .with(Sort.by(Sort.Direction.ASC, "_id"));
```

### 4.3 TTL 索引
订单超时自动取消：`expireAfterSeconds: 1800`

### 4.4 Change Streams
```java
MessageListenerContainer container = new DefaultMessageListenerContainer(mongoTemplate);
container.start();
container.register(new ChangeStreamRequest.ChangeStreamRequestBuilder<>()
    .collection("carts")
    .pipeline(aggregation)
    .build(), event -> {
        log.info("购物车变更: {}", event);
    });
```

---

## 5. 面试必备

| 问题 | 要点 |
|------|------|
| MongoDB 为什么快？ | 文档模型局部性、BSON 紧凑、内存映射、索引 |
| 文档模型 vs 关系模型？ | 文档：聚合、灵活；关系：规范化、ACID |
| 索引类型 | _id 唯一索引、单键、复合、多键、文本、哈希 |
| 聚合管道 | $match/$group/$project/$sort/$lookup/$unwind |
| 副本集 | 1 主 N 从，主挂自动选举，自动故障转移 |
| 分片集群 | shard key 决定数据分布，范围/哈希分片 |
| 事务支持 | 4.0 副本集多文档事务，7.0 分片集群事务 |
| Change Streams | 实时订阅数据变更，类似 CDC |
| 常见优化 | 慢查询分析、索引覆盖、projection 限制字段 |

---

## 6. 故障排查

### 6.1 慢查询分析
```javascript
db.setProfilingLevel(1, 100)
db.system.profile.find({millis: {$gt: 100}}).pretty()
```

### 6.2 索引优化
```javascript
db.carts.getIndexes()
db.carts.createIndex({userId: 1, updateTime: -1})
db.carts.aggregate([{$indexStats: {}}])
```

### 6.3 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 慢查询 | profile 日志 | 建索引、优化查询、限制返回字段 |
| 内存高 | serverStatus 查看 wiredTiger | 建高效索引、内存限制 |
| 大文档 | 查看文档大小 | 文档拆分、projection 限制 |
| 复制延迟 | rs.status() 查看 lag | 优化网络、主从同步策略 |

---

## 7. 参考链接

- [MongoDB 官方文档](https://www.mongodb.com/docs/)
- [Spring Data MongoDB](https://docs.spring.io/spring-data/mongodb/docs/current/reference/html/)