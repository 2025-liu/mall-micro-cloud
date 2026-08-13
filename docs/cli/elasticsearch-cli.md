# Elasticsearch CLI 速查手册

> **一句话定位**：Elasticsearch 是分布式全文搜索引擎，本手册覆盖 mall-micro-cloud 中 ES 的安装、索引管理、查询排障全流程。
> **主要命令**：curl REST API / elasticsearch-plugin / kibana DevTools
> **关联项目模块**：mall-es-service

---

## 1. 安装部署

### 1.1 Docker 部署
```bash
# 启动 ES（单机）
docker run -d --name elasticsearch \
  -p 9200:9200 -p 9300:9300 \
  -e "discovery.type=single-node" \
  -e "ES_JAVA_OPTS=-Xms512m -Xmx512m" \
  -v es-data:/usr/share/elasticsearch/data \
  docker.elastic.co/elasticsearch/elasticsearch:8.11.0

# 启动 Kibana
docker run -d --name kibana \
  -p 5601:5601 \
  -e "ELASTICSEARCH_HOSTS=http://elasticsearch:9200" \
  docker.elastic.co/kibana/kibana:8.11.0
```

### 1.2 Docker Compose
```yaml
version: '3.8'
services:
  elasticsearch:
    image: docker.elastic.co/elasticsearch/elasticsearch:8.11.0
    container_name: mall-elasticsearch
    ports:
      - "9200:9200"
      - "9300:9300"
    environment:
      - discovery.type=single-node
      - ES_JAVA_OPTS=-Xms512m -Xmx512m
      - xpack.security.enabled=false
    volumes:
      - es-data:/usr/share/elasticsearch/data
    networks:
      - es-net

  kibana:
    image: docker.elastic.co/kibana/kibana:8.11.0
    container_name: mall-kibana
    ports:
      - "5601:5601"
    environment:
      - ELASTICSEARCH_HOSTS=http://elasticsearch:9200
    depends_on:
      - elasticsearch
    networks:
      - es-net

volumes:
  es-data:
networks:
  es-net:
    driver: bridge
```

### 1.3 安装 IK 分词器
```bash
# 在容器内安装
docker exec -it elasticsearch bin/elasticsearch-plugin install \
  https://github.com/medcl/elasticsearch-analysis-ik/releases/download/v8.11.0/elasticsearch-analysis-ik-8.11.0.zip

# 重启生效
docker restart elasticsearch
```

---

## 2. 常用命令

### 2.1 集群管理
```bash
# 健康检查
curl -X GET "http://192.168.150.101:9200/_cluster/health?pretty"
# 结果: {"status":"green","number_of_nodes":1,...}

# 查看节点
curl -X GET "http://192.168.150.101:9200/_cat/nodes?v"

# 查看索引
curl -X GET "http://192.168.150.101:9200/_cat/indices?v"

# 查看分片
curl -X GET "http://192.168.150.101:9200/_cat/shards?v"

# 查看集群设置
curl -X GET "http://192.168.150.101:9200/_cluster/settings?pretty"
```

### 2.2 索引管理
```bash
# 创建索引
curl -X PUT "http://192.168.150.101:9200/sku_info" -H "Content-Type: application/json" -d '{
  "settings": {"number_of_shards": 3, "number_of_replicas": 1},
  "mappings": {
    "properties": {
      "skuId": {"type": "keyword"},
      "skuName": {"type": "text", "analyzer": "ik_max_word"},
      "price": {"type": "double"}
    }
  }
}'

# 查看索引
curl -X GET "http://192.168.150.101:9200/sku_info?pretty"

# 修改索引（只能加字段）
curl -X PUT "http://192.168.150.101:9200/sku_info/_mapping" -H "Content-Type: application/json" -d '{
  "properties": {"brandName": {"type": "keyword"}}
}'

# 删除索引
curl -X DELETE "http://192.168.150.101:9200/sku_info"

# 关闭/打开索引
curl -X POST "http://192.168.150.101:9200/sku_info/_close"
curl -X POST "http://192.168.150.101:9200/sku_info/_open"
```

### 2.3 文档操作
```bash
# 新增/更新文档
curl -X PUT "http://192.168.150.101:9200/sku_info/_doc/1001" -H "Content-Type: application/json" -d '{
  "skuId": 1001,
  "spuId": 100,
  "skuName": "华为 Mate70 Pro 512G",
  "price": 6999,
  "status": 1
}'

# 查询文档
curl -X GET "http://192.168.150.101:9200/sku_info/_doc/1001?pretty"

# 删除文档
curl -X DELETE "http://192.168.150.101:9200/sku_info/_doc/1001"

# 批量操作
curl -X POST "http://192.168.150.101:9200/sku_info/_bulk" -H "Content-Type: application/json" -d '
{"index": {"_id": "1002"}}
{"skuId": 1002, "skuName": "iPhone 15 Pro", "price": 8999}
{"index": {"_id": "1003"}}
{"skuId": 1003, "skuName": "小米 14 Ultra", "price": 5999}
'
```

### 2.4 搜索查询
```bash
# match 全文检索
curl -X GET "http://192.168.150.101:9200/sku_info/_search" -H "Content-Type: application/json" -d '{
  "query": {"match": {"skuName": "华为"}}
}'

# term 精确匹配
curl -X GET "http://192.168.150.101:9200/sku_info/_search" -H "Content-Type: application/json" -d '{
  "query": {"term": {"status": 1}}
}'

# 组合查询
curl -X GET "http://192.168.150.101:9200/sku_info/_search" -H "Content-Type: application/json" -d '{
  "query": {
    "bool": {
      "must": [{"match": {"skuName": "手机"}}],
      "filter": [
        {"term": {"categoryId": 100}},
        {"range": {"price": {"gte": 3000, "lte": 8000}}}
      ]
    }
  },
  "size": 10,
  "from": 0
}'

# 高亮查询
curl -X GET "http://192.168.150.101:9200/sku_info/_search" -H "Content-Type: application/json" -d '{
  "query": {"match": {"skuName": "手机"}},
  "highlight": {"fields": {"skuName": {"pre_tags": ["<em>"], "post_tags": ["</em>"]}}}
}'

# 聚合查询
curl -X GET "http://192.168.150.101:9200/sku_info/_search" -H "Content-Type: application/json" -d '{
  "size": 0,
  "aggs": {"category_group": {"terms": {"field": "categoryId"}}}
}'
```

### 2.5 分词测试
```bash
# 测试 IK 分词
curl -X GET "http://192.168.150.101:9200/sku_info/_analyze" -H "Content-Type: application/json" -d '{
  "text": "华为手机旗舰版",
  "analyzer": "ik_smart"
}'

# ik_max_word 分词
curl -X GET "http://192.168.150.101:9200/_analyze" -H "Content-Type: application/json" -d '{
  "text": "华为手机旗舰版",
  "analyzer": "ik_max_word"
}'
```

---

## 3. 参数速查表

### 3.1 查询参数
| 参数 | 说明 | 示例 |
|------|------|------|
| size | 返回数量 | size=10 |
| from | 起始位置 | from=20 |
| sort | 排序 | sort=price:desc |
| _source | 返回字段 | _source=skuId,skuName |
| highlight | 高亮 | highlight={...} |
| aggs | 聚合 | aggs={...} |

### 3.2 查询类型
| 查询 | 说明 | 场景 |
|------|------|------|
| match | 分词匹配 | 全文搜索 |
| match_phrase | 短语匹配 | 精确短语 |
| term | 精确匹配 | keyword 字段 |
| range | 范围查询 | 价格/日期 |
| bool | 组合查询 | must/filter/should/must_not |
| wildcard | 通配符 | 前缀匹配 |
| exists | 字段存在 | 非空判断 |

### 3.3 索引设置
| 设置 | 说明 | 推荐值 |
|------|------|--------|
| number_of_shards | 分片数 | 3（固定不可改）|
| number_of_replicas | 副本数 | 1 |
| refresh_interval | 刷新间隔 | 1s |
| max_result_window | 深分页上限 | 10000 |

---

## 4. 故障排查

### 4.1 集群状态
```bash
# 查看集群健康（red 需要紧急处理）
curl -X GET "http://192.168.150.101:9200/_cluster/health?pretty"

# 查看未分配分片
curl -X GET "http://192.168.150.101:9200/_cat/shards?v&h=index,shard,prirep,state,node"

# 查看集群分配原因
curl -X GET "http://192.168.150.101:9200/_cluster/allocation/explain?pretty"
```

### 4.2 性能诊断
```bash
# 查看节点统计
curl -X GET "http://192.168.150.101:9200/_nodes/stats?pretty"

# 查看 JVM 堆
curl -X GET "http://192.168.150.101:9200/_nodes/stats/jvm?pretty"

# 查看慢查询日志
curl -X PUT "http://192.168.150.101:9200/sku_info/_settings" -H "Content-Type: application/json" -d '{
  "index.search.slowlog.threshold.query.warn": "10s"
}'
```

### 4.3 常见错误
```bash
# 磁盘空间不足写保护
curl -X PUT "http://192.168.150.101:9200/_cluster/settings" -H "Content-Type: application/json" -d '{
  "transient": {"cluster.routing.allocation.disk.threshold_enabled": false}
}'

# Result window is too large 深分页错误
# 改用 search_after 或 scroll
```

---

## 5. 运维脚本

### 5.1 健康检查
```bash
#!/bin/bash
# es-healthcheck.sh
STATUS=$(curl -s "http://192.168.150.101:9200/_cluster/health" | python3 -c "import sys,json; print(json.load(sys.stdin)['status'])")
case $STATUS in
  green) echo "ES healthy"; exit 0 ;;
  yellow) echo "ES degraded (replica missing)"; exit 1 ;;
  red) echo "ES DOWN (primary shard missing)"; exit 2 ;;
esac
```

### 5.2 索引备份（快照）
```bash
#!/bin/bash
# es-backup.sh
# 1. 注册快照仓库
curl -X PUT "http://192.168.150.101:9200/_snapshot/my_backup" -H "Content-Type: application/json" -d '{
  "type": "fs",
  "settings": {"location": "/usr/share/elasticsearch/backup"}
}'

# 2. 创建快照
curl -X PUT "http://192.168.150.101:9200/_snapshot/my_backup/snapshot_$(date +%Y%m%d)"

# 3. 恢复快照
curl -X POST "http://192.168.150.101:9200/_snapshot/my_backup/snapshot_20260812/_restore"
```

### 5.3 索引重建
```bash
#!/bin/bash
# es-reindex.sh
# 索引重建（修改 mapping 后需要）
curl -X POST "http://192.168.150.101:9200/_reindex" -H "Content-Type: application/json" -d '{
  "source": {"index": "sku_info"},
  "dest": {"index": "sku_info_new"}
}'
# 然后删除旧索引，用别名切换
curl -X POST "http://192.168.150.101:9200/_aliases" -H "Content-Type: application/json" -d '{
  "actions": [
    {"remove": {"index": "sku_info", "alias": "sku_alias"}},
    {"add": {"index": "sku_info_new", "alias": "sku_alias"}}
  ]
}'
```

---

## 6. 参考链接

- [Elasticsearch 官方文档](https://www.elastic.co/guide/en/elasticsearch/reference/current/index.html)
- [ES REST API 参考](https://www.elastic.co/guide/en/elasticsearch/reference/current/rest-apis.html)
- [IK 分词器](https://github.com/medcl/elasticsearch-analysis-ik)