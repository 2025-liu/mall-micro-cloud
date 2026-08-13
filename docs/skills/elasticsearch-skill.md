# Elasticsearch Skill — 搜索引擎中间件

> **一句话定位**：Elasticsearch 是分布式全文搜索引擎，在 mall-micro-cloud 的 mall-es-service 中承担商品搜索、筛选、排序等核心能力，将 MySQL LIKE 查询升级为毫秒级全文检索。
> **项目模块**：mall-es-service（商品搜索服务 SKU 索引）
> **版本**：Elasticsearch 8.x / Spring Data Elasticsearch 5.x

---

## 1. 核心概念

### 1.1 倒排索引原理
| 概念 | 说明 |
|------|------|
| 正向索引 | 文档 → 词项，MySQL LIKE 全表扫描 |
| 倒排索引 | 词项 → 文档列表，检索时先查词项再定位文档 |
| 分词 | 将文本拆分为词项，IK 分词器支持中文 |
| 词项字典 | 有序排列的词项集合，支持二分查找 |
| 跳表 | 词项之间的跳跃表，加速 AND/OR 合并 |

### 1.2 核心组件
| 组件 | 说明 |
|------|------|
| Index | 索引，类似 MySQL 的 Table |
| Document | 文档，类似 MySQL 的 Row |
| Field | 字段，类似 MySQL 的 Column |
| Mapping | 映射，定义字段类型和分词方式 |
| Shard | 分片，数据水平切分单位 |
| Replica | 副本，分片的冗余备份 |
| Cluster | 集群，多个节点组成 |
| Node | 节点，单台服务器 |

### 1.3 分词器
| 分词器 | 说明 | 适用 |
|--------|------|------|
| standard | 标准分词，英文良好 | 英文文本 |
| IK (ik_smart) | 最粗粒度分词 | 中文搜索推荐 |
| IK (ik_max_word) | 最细粒度分词 | 中文索引推荐 |
| keyword | 不分词，整体作为词项 | 精确匹配、聚合 |

### 1.4 MySQL vs ES 对比
| MySQL | Elasticsearch |
|-------|--------------|
| Table | Index |
| Row | Document |
| Column | Field |
| LIKE %xx% | match 查询 |
| = 精确匹配 | term 查询 |
| JOIN | 宽表设计（冗余）|
| 事务 | 近实时（默认 1s 刷新）|

---

## 2. 配置模板

### 2.1 Spring Data Elasticsearch 配置
```yaml
spring:
  elasticsearch:
    uris: http://192.168.150.101:9200
    username: ${ES_USER:}
    password: ${ES_PASS:}
    connection-timeout: 3s
    socket-timeout: 10s
```

### 2.2 Mapping 设计
```json
{
  "mappings": {
    "properties": {
      "skuId": { "type": "keyword" },
      "spuId": { "type": "keyword" },
      "skuName": { "type": "text", "analyzer": "ik_max_word", "search_analyzer": "ik_smart" },
      "categoryId": { "type": "keyword" },
      "categoryName": { "type": "keyword" },
      "brandName": { "type": "keyword" },
      "price": { "type": "double" },
      "image": { "type": "keyword", "index": false },
      "status": { "type": "integer" },
      "createTime": { "type": "date", "format": "yyyy-MM-dd HH:mm:ss" }
    }
  }
}
```

---

## 3. 代码示例

### 3.1 实体映射
```java
package itcast.cloud.mall.services.es.domain.entity;

import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.DateFormat;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Document(indexName = "sku_info")
public class SkuInfo {
    @Id
    private Long skuId;

    @Field(type = FieldType.Keyword)
    private Long spuId;

    @Field(type = FieldType.Text, analyzer = "ik_max_word", searchAnalyzer = "ik_smart")
    private String skuName;

    @Field(type = FieldType.Keyword)
    private Long categoryId;

    @Field(type = FieldType.Keyword)
    private String categoryName;

    @Field(type = FieldType.Keyword)
    private String brandName;

    @Field(type = FieldType.Double)
    private BigDecimal price;

    @Field(type = FieldType.Keyword, index = false)
    private String image;

    @Field(type = FieldType.Integer)
    private Integer status;

    @Field(type = FieldType.Date, format = DateFormat.date_hour_minute_second)
    private LocalDateTime createTime;
}
```

### 3.2 搜索服务
```java
package itcast.cloud.mall.services.es.service.impl;

import itcast.cloud.mall.services.es.domain.entity.SkuInfo;
import lombok.RequiredArgsConstructor;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.data.elasticsearch.core.query.NativeSearchQuery;
import org.springframework.data.elasticsearch.core.query.NativeSearchQueryBuilder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SkuInfoServiceImpl implements ISkuInfoService {

    private final ElasticsearchOperations operations;

    @Override
    public List<SkuInfo> search(String keyword, Long categoryId, Double minPrice,
                                Double maxPrice, int page, int size) {
        BoolQueryBuilder boolQuery = QueryBuilders.boolQuery();

        // 关键词匹配
        if (keyword != null && !keyword.isEmpty()) {
            boolQuery.must(QueryBuilders.matchQuery("skuName", keyword));
        }
        // 分类筛选
        if (categoryId != null) {
            boolQuery.filter(QueryBuilders.termQuery("categoryId", categoryId));
        }
        // 价格范围
        BoolQueryBuilder priceRange = QueryBuilders.boolQuery();
        if (minPrice != null) {
            priceRange.must(QueryBuilders.rangeQuery("price").gte(minPrice));
        }
        if (maxPrice != null) {
            priceRange.must(QueryBuilders.rangeQuery("price").lte(maxPrice));
        }
        if (minPrice != null || maxPrice != null) {
            boolQuery.filter(priceRange);
        }
        // 上下架状态
        boolQuery.filter(QueryBuilders.termQuery("status", 1));

        NativeSearchQuery query = new NativeSearchQueryBuilder()
                .withQuery(boolQuery)
                .withPageable(PageRequest.of(page, size))
                .build();

        SearchHits<SkuInfo> hits = operations.search(query, SkuInfo.class);
        return hits.stream()
                .map(SearchHit::getContent)
                .collect(Collectors.toList());
    }
}
```

### 3.3 高亮查询
```java
NativeSearchQuery query = new NativeSearchQueryBuilder()
        .withQuery(QueryBuilders.matchQuery("skuName", keyword))
        .withHighlightBuilder(new HighlightBuilder().field("skuName")
                .preTags("<em>").postTags("</em>"))
        .build();

SearchHits<SkuInfo> hits = operations.search(query, SkuInfo.class);
hits.forEach(hit -> {
    List<String> highlights = hit.getHighlightFields().get("skuName");
    if (highlights != null && !highlights.isEmpty()) {
        hit.getContent().setSkuName(highlights.get(0));
    }
});
```

---

## 4. 场景实战

### 4.1 数据同步方案
**全量同步**：启动时从 MySQL 全量导入（定时任务）
**增量同步**：
1. Canal 订阅 binlog → 发送 MQ → 消费更新索引
2. 业务代码双写（先写 DB 再写 ES）
3. 定时任务轮询增量表

### 4.2 分页方案
| 方案 | 原理 | 适用 |
|------|------|------|
| from + size | 普通分页 | 深度 ≤ 10000 |
| search_after | 游标分页 | 深度分页推荐 |
| scroll | 快照遍历 | 全量导出 |

### 4.3 聚合分析
```java
NativeSearchQuery query = new NativeSearchQueryBuilder()
        .withQuery(QueryBuilders.matchAllQuery())
        .withAggregations(
            AggregationBuilders.terms("category_group").field("categoryId")
        )
        .build();
```

---

## 5. 面试必备

| 问题 | 要点 |
|------|------|
| 倒排索引原理？ | 词项 → 文档列表，分词 + 字典 + 跳表 |
| 为什么 ES 比 MySQL LIKE 快？ | 倒排索引 + 内存缓存 + 分片并行 |
| Match vs Term？ | match 分词匹配，term 精确匹配（keyword）|
| IK 分词器 ik_smart vs ik_max_word？ | 粗粒度 vs 细粒度，索引用 max，搜索用 smart |
| 分片与副本设计？ | 分片数 = 数据量/单分片容量，副本 ≥ 1 |
| 深分页问题？ | from+size 上限 10000，search_after 游标 |
| ES 数据同步方案？ | 全量 + 增量（Canal 订阅 binlog）|
| ES 近实时原因？ | 写入后 1s 内 refresh 才可搜索 |
| 读优化？ | filter 缓存、doc values、字段过滤 |
| 集群脑裂？ | discovery.zen.minimum_master_nodes = n/2 + 1 |

---

## 6. 故障排查

### 6.1 集群健康
```bash
curl -X GET "http://192.168.150.101:9200/_cluster/health?pretty"
# green: 正常 | yellow: 副本缺失 | red: 主分片缺失
```

### 6.2 慢查询
```json
GET /_cat/indices?v
GET /sku_info/_search?pretty
{
  "query": {"match": {"skuName": "手机"}}
}
```

### 6.3 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 集群变红 | _cluster/health 查看 unassigned | 恢复缺失分片、检查磁盘 |
| 内存不足 | _nodes/stats 查看 heap | 调整堆内存、分片均衡 |
| 查询慢 | profile API 分析查询 | 加索引、优化查询、filter 缓存 |
| 分词不对 | _analyze API 测试 | 配置 IK 扩展词典 |

---

## 7. 参考链接

- [Elasticsearch 官方文档](https://www.elastic.co/guide/en/elasticsearch/reference/current/index.html)
- [IK 分词器](https://github.com/medcl/elasticsearch-analysis-ik)
- [Spring Data Elasticsearch](https://docs.spring.io/spring-data/elasticsearch/docs/current/reference/html/)