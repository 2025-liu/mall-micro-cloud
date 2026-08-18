# Canal Skill — 数据同步中间件

> **一句话定位**：Canal 是阿里巴巴开源的 MySQL binlog 订阅与消费中间件，在 mall-micro-cloud 中用于监听数据库变更，实现缓存同步、ES 索引同步、数据异构等场景。
> **项目模块**：mall-es-service（ES 数据同步）、mall-order-service（订单数据同步）
> **版本**：Canal 1.1.7 / MySQL 8.0+

---

## 1. 核心概念

### 1.1 Canal 原理
```
MySQL Master → Binary Log (binlog) → Canal Server (解析) → Canal Client (消费)
```
- Canal 模拟 MySQL Slave 的交互协议，伪装自己为 MySQL Slave
- 向 MySQL Master 发送 dump 协议请求
- MySQL Master 推送 binlog 给 Canal
- Canal 解析 binlog 为 RowData 供客户端消费

### 1.2 核心组件
| 组件 | 说明 |
|------|------|
| Canal Server | 核心服务，解析 binlog，管理 Instance |
| Canal Instance | 每个 Instance 对应一个 MySQL 数据源的监听 |
| Canal Client | 客户端，消费 Canal Server 推送的变更数据 |
| Canal Adapter | 适配器，直接同步到 ES/RDB/Kafka 等 |

### 1.3 支持的同步目标
| 目标 | 方式 | 场景 |
|------|------|------|
| Redis | Canal Adapter | 缓存同步 |
| Elasticsearch | Canal Adapter | 搜索引擎索引同步 |
| RocketMQ/Kafka | Canal + MQ | 消息队列异步消费 |
| MySQL | Canal + Client | 数据异构、多库同步 |

---

## 2. 配置模板

### 2.1 Canal Server 配置
```properties
# canal.properties
canal.instance.master.address=192.168.150.101:3306
canal.instance.dbUsername=canal
canal.instance.dbPassword=canal123
canal.instance.connectionCharset=UTF-8
canal.instance.tsdb.enable=true
canal.destinations=example
```

### 2.2 Instance 配置
```properties
# conf/example/instance.properties
canal.instance.master.address=192.168.150.101:3306
canal.instance.dbUsername=canal
canal.instance.dbPassword=canal123
canal.instance.connectionCharset=UTF-8
canal.instance.filter.regex=mall\\.(product|order|pay)
```

### 2.3 Canal Adapter ES 配置
```yaml
# application.yml
canal.conf:
  canalServerHost: 192.168.150.101:11111
  srcDataSources:
    defaultDS:
      url: jdbc:mysql://192.168.150.101:3306/mall
      username: canal
      password: canal123
  canalAdapters:
    - instance: example
      groups:
        - groupId: g1
          outerAdapters:
            - name: es7
              hosts: 192.168.150.101:9200
              properties:
                mode: rest
```

---

## 3. 代码示例

### 3.1 Canal Client 消费
```java
package itcast.cloud.mall.canal;

import com.alibaba.otter.canal.client.CanalConnector;
import com.alibaba.otter.canal.client.CanalConnectors;
import com.alibaba.otter.canal.protocol.Message;
import com.alibaba.otter.canal.protocol.CanalEntry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.net.InetSocketAddress;
import java.util.List;

@Slf4j
@Component
public class CanalClient {

    private final static int BATCH_SIZE = 1000;

    @PostConstruct
    public void start() {
        CanalConnector connector = CanalConnectors.newSingleConnector(
                new InetSocketAddress("192.168.150.101", 11111),
                "example", "", "");

        new Thread(() -> {
            connector.connect();
            connector.subscribe("mall\\..*");
            connector.rollback();
            while (true) {
                Message message = connector.getWithoutAck(BATCH_SIZE);
                long batchId = message.getId();
                if (batchId == -1 || message.getEntries().isEmpty()) {
                    try { Thread.sleep(1000); } catch (InterruptedException e) {}
                    continue;
                }
                processEntries(message.getEntries());
                connector.ack(batchId);
            }
        }, "canal-consumer").start();
    }

    private void processEntries(List<CanalEntry.Entry> entries) {
        for (CanalEntry.Entry entry : entries) {
            if (entry.getEntryType() != CanalEntry.EntryType.ROWDATA) continue;

            CanalEntry.RowChange rowChange;
            try {
                rowChange = CanalEntry.RowChange.parseFrom(entry.getStoreValue());
            } catch (Exception e) {
                log.error("解析 binlog 失败", e);
                continue;
            }

            String tableName = entry.getHeader().getTableName();
            CanalEntry.EventType eventType = rowChange.getEventType();

            for (CanalEntry.RowData rowData : rowChange.getRowDatasList()) {
                if (eventType == CanalEntry.EventType.DELETE) {
                    syncBeforeImage(tableName, rowData.getBeforeColumnsList());
                } else if (eventType == CanalEntry.EventType.INSERT) {
                    syncAfterImage(tableName, rowData.getAfterColumnsList());
                } else {
                    syncBeforeImage(tableName, rowData.getBeforeColumnsList());
                    syncAfterImage(tableName, rowData.getAfterColumnsList());
                }
            }
        }
    }

    private void syncBeforeImage(String table, List<CanalEntry.Column> columns) {
        log.info("同步前镜像 table={}, columns={}", table, columns);
    }

    private void syncAfterImage(String table, List<CanalEntry.Column> columns) {
        log.info("同步后镜像 table={}, columns={}", table, columns);
    }
}
```

### 3.2 RowData 解析
```java
private void processRowData(String table, RowData rowData, EventType eventType) {
    Map<String, String> before = new HashMap<>();
    Map<String, String> after = new HashMap<>();

    for (Column column : rowData.getBeforeColumnsList()) {
        before.put(column.getName(), column.getValue());
    }
    for (Column column : rowData.getAfterColumnsList()) {
        after.put(column.getName(), column.getValue());
    }

    switch (table) {
        case "product":
            updateESProductIndex(after);
            break;
        case "order":
            updateRedisOrderCache(after);
            break;
        case "pay":
            sendPayNotification(after);
            break;
    }
}
```

---

## 4. 场景实战

### 4.1 缓存同步
```
场景：商品表变更 → 更新 Redis 缓存
流程：
1. 运营后台修改商品信息 → MySQL 更新
2. Canal 监听 product 表 binlog → 解析变更数据
3. 更新 Redis 缓存中的商品信息
4. 缓存与数据库保持最终一致性
```

### 4.2 ES 搜索引擎同步
```
场景：商品表变更 → 同步 ES 搜索索引
流程：
1. 商品信息变更（新增/修改/删除）
2. Canal 监听 product 表 binlog
3. 解析后更新 ES sku_info 索引
4. 用户搜索立即生效
```

### 4.3 数据异构
```
场景：订单数据同步到 BI 分析库
流程：
1. 订单表变更 → Canal 监听
2. 解析后写入 MQ → 消费端写入数据仓库
3. 解耦在线业务和离线分析
```

---

## 5. 面试必备

| 问题 | 要点 |
|------|------|
| Canal 工作原理？ | 伪装 MySQL Slave，订阅 binlog，解析为 RowData |
| binlog 格式要求？ | 必须为 ROW 格式（statement 无法获取变更前后数据）|
| 全量同步 vs 增量同步？ | 全量：一次性导入；增量：Canal 实时监听 |
| 如何保证数据一致性？ | 先更新 DB，再同步缓存/ES，允许短暂不一致 |
| 高可用？ | Canal Server 集群 + ZooKeeper 协调 |
| 支持哪些数据源？ | Redis / ES / RocketMQ / Kafka / RDB |
| 和 MQ 的关系？ | Canal + MQ 实现解耦，增量数据先入 MQ 再消费 |
| 如何处理重复数据？ | 消费端幂等设计，用业务主键去重 |

---

## 6. 故障排查

### 6.1 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 连接不上 MySQL | 检查 MySQL 配置 | 开启 binlog，创建 canal 用户 |
| 收不到 binlog | 检查 Instance 配置 | 确认 filter.regex 匹配 |
| 数据同步延迟 | 检查 Canal 消费速度 | 增加消费线程，优化处理逻辑 |
| Canal 断连 | 检查网络 | 配置自动重连 |

### 6.2 MySQL 配置检查
```sql
-- 检查 binlog 是否开启
SHOW VARIABLES LIKE 'log_bin';
-- 检查 binlog 格式
SHOW VARIABLES LIKE 'binlog_format';
-- 应为 ROW

-- 创建 canal 用户
CREATE USER 'canal'@'%' IDENTIFIED BY 'canal123';
GRANT SELECT, REPLICATION SLAVE, REPLICATION CLIENT ON *.* TO 'canal'@'%';
FLUSH PRIVILEGES;
```

---

## 7. 参考链接

- [Canal 官方文档](https://github.com/alibaba/canal/wiki)
- [Canal Adapter](https://github.com/alibaba/canal/wiki/Adapter)