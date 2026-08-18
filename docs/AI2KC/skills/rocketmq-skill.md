# RocketMQ Skill — 消息队列中间件

> **一句话定位**：RocketMQ 是阿里巴巴开源的分布式消息中间件，在 mall-micro-cloud 中承担异步解耦、流量削峰、事务消息等核心角色。
> **项目模块**：mall-order-service（订单消息）、mall-pay-service（支付消息）、mall-consumer-service（消息消费）、mall-seckill-service（秒杀消息）
> **版本**：RocketMQ 5.x / Spring Cloud Stream 4.x / Spring Cloud Alibaba 2023.x

---

## 1. 核心概念

### 1.1 架构组件
| 组件 | 说明 |
|------|------|
| NameServer | 轻量级路由注册中心，无状态，可水平扩展 |
| Broker | 消息存储服务器，主从架构，多副本 |
| Producer | 消息生产者，可分组 |
| Consumer | 消息消费者，集群/广播消费 |
| Topic | 消息主题，一级分类 |
| Tag | 消息标签，二级分类，同一 Topic 可按 Tag 订阅 |
| MessageQueue | 消息队列，Topic 的物理分区，并发单位 |

### 1.2 消息类型
- **普通消息**：可靠同步/异步/单向发送
- **顺序消息**：全局顺序（单队列）/ 分区顺序（sharding key）
- **延时消息**：18 个等级（1s/5s/10s/30s/1m/2m/3m/4m/5m/6m/7m/8m/9m/10m/20m/30m/1h/2h）
- **事务消息**：二阶段提交，解决本地事务与消息发送一致性
- **批量消息**：同一 Topic 同属性批量发送

### 1.3 消费模式
| 模式 | 说明 | 适用场景 |
|------|------|---------|
| 集群消费 | 一条消息只被一个消费者消费 | 默认，负载均衡 |
| 广播消费 | 每条消息被所有消费者消费 | 数据同步、缓存预热 |
| 顺序消费 | 单线程消费保证顺序 | 订单创建、库存扣减 |
| 并发消费 | 多线程消费提高吞吐 | 一般业务 |

### 1.4 消息可靠性
- **Producer 端**：同步发送 + 重试（默认 3 次）
- **Broker 端**：同步刷盘 / 异步刷盘，主从复制 SYNC_MASTER / ASYNC_MASTER
- **Consumer 端**：消费失败重试（默认 16 次），死信队列

---

## 2. 配置模板

### 2.1 Spring Cloud Stream 配置
```yaml
spring:
  cloud:
    stream:
      rocketmq:
        binder:
          name-server: 192.168.150.101:9876
        bindings:
          order-output:
            producer:
              group: order-producer-group
              sync: true
      bindings:
        order-output:
          destination: order-topic
          content-type: application/json
        order-input:
          destination: order-topic
          group: order-consumer-group
          consumer:
            maxAttempts: 3
```

### 2.2 RocketMQ 原生配置
```yaml
rocketmq:
  name-server: 192.168.150.101:9876
  producer:
    group: mall-producer-group
    send-message-timeout: 3000
    retry-times-when-send-failed: 3
    max-message-size: 4194304
```

---

## 3. 代码示例

### 3.1 Spring Cloud Stream 消息发送
```java
package itcast.cloud.mall.order.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class MessageSendServiceImpl implements IMessageSendService {

    private final StreamBridge streamBridge;

    @Override
    public void sendMessage(String topic, Object message) {
        // binding 名称需与 application.yml 中 bindings 的 key 对应
        streamBridge.send(topic, message);
        log.info("消息发送成功 topic={}, message={}", topic, message);
    }
}
```

### 3.2 消息消费
```java
package itcast.cloud.mall.consumer.handler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;

import java.util.function.Consumer;

@Slf4j
@Component
@RequiredArgsConstructor
public class DeleteCartHandler {

    private final ICartService cartService;

    @Bean
    public Consumer<OrderCreateMessage> deleteCartConsumer() {
        return message -> {
            log.info("收到删除购物车消息: orderNo={}, userId={}", 
                    message.getOrderNo(), message.getUserId());
            cartService.removeCheckedItems(message.getUserId());
        };
    }
}
```

### 3.3 RocketMQ 原生事务消息
```java
package itcast.cloud.mall.order.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TransactionMessageSender {

    private final RocketMQTemplate rocketMQTemplate;

    public void sendTransactionMessage(String topic, Object payload, Object arg) {
        rocketMQTemplate.sendMessageInTransaction(
            topic,
            MessageBuilder.withPayload(payload).build(),
            arg
        );
    }
}
```

```java
package itcast.cloud.mall.order.rocketmq;

import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQTransactionListener;
import org.apache.rocketmq.spring.core.RocketMQLocalTransactionListener;
import org.apache.rocketmq.spring.core.RocketMQLocalTransactionState;
import org.springframework.messaging.Message;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RocketMQTransactionListener
public class OrderTransactionListener implements RocketMQLocalTransactionListener {

    @Override
    public RocketMQLocalTransactionState executeLocalTransaction(
            Message msg, Object arg) {
        try {
            // 执行本地事务：保存订单
            orderService.createOrder((OrderCreateDTO) arg);
            return RocketMQLocalTransactionState.COMMIT;
        } catch (Exception e) {
            log.error("本地事务执行失败", e);
            return RocketMQLocalTransactionState.ROLLBACK;
        }
    }

    @Override
    public RocketMQLocalTransactionState checkLocalTransaction(Message msg) {
        // 事务回查：查询订单是否存在
        String orderNo = (String) msg.getHeaders().get("orderNo");
        boolean exists = orderService.checkOrderExists(orderNo);
        return exists ? RocketMQLocalTransactionState.COMMIT
                      : RocketMQLocalTransactionState.ROLLBACK;
    }
}
```

---

## 4. 场景实战

### 4.1 异步删购物车（下单成功 → 清空购物车）
```
流程：
1. 用户下单成功，订单服务发送"删除购物车"消息
2. 购物车服务消费消息，删除已购商品
3. 使用普通消息即可（最终一致性）
```

### 4.2 订单支付回调（支付成功 → 更新订单状态）
```
流程：
1. 支付服务接收支付宝回调，记录支付流水
2. 使用事务消息：支付流水入库 + 发送"订单已支付"消息 = 原子操作
3. 订单服务消费消息，更新订单状态为已支付
```

### 4.3 腾讯/秒杀削峰填谷
```
流程：
1. 秒杀请求先进 Redis 限流 + 预扣库存
2. 通过消息队列排队异步处理下单
3. 消费者按实际处理能力消费，避免数据库打爆
```

### 4.4 数据同步到 ES（商品变更 → 更新搜索索引）
```java
@Bean
public Consumer<ProductChangeMessage> syncDataToEsConsumer() {
    return message -> esService.upsertProduct(message);
}
```

---

## 5. 面试必备

| 问题 | 要点 |
|------|------|
| 为什么选 RocketMQ 不选 Kafka？ | 事务消息、延时消息、低延迟、Java 生态、消息轨迹 |
| 消息可靠投递怎么保证？ | 同步刷盘 + SYNC_MASTER + 生产者重试 + 消费重试 |
| 消息幂等怎么做？ | 消费端去重表 + 业务幂等键（如 orderNo）|
| 顺序消息是怎么实现的？ | 同一 queue 顺序写入 + 消费端顺序消费（单线程）|
| 消息积压怎么处理？ | 扩容 consumer、重置消费位点、临时队列 |
| 事务消息原理？ | 半消息 → 本地事务 → COMMIT/ROLLBACK → 状态回查 |
| 消息丢失在哪几个环节？ | Producer 发送、Broker 存储、Consumer 消费 |
| 死信队列是什么？ | 消费失败超过重试次数的消息进入 DLQ |
| 削峰填谷的实现？ | 把突发流量写入 MQ，消费者按能力消费 |
| 消息重复消费影响？ | 下游必须幂等，否则数据错乱 |

---

## 6. 故障排查

### 6.1 消息丢失排查
```bash
# 检查集群信息
mqadmin clusterInfo -n 192.168.150.101:9876
# 检查 Topic 状态
mqadmin topicStatus -n 192.168.150.101:9876 -t order-topic
# 检查消费进度
mqadmin consumerProgress -n 192.168.150.101:9876 -g order-consumer-group
```

### 6.2 消息积压排查
```bash
# 查看消费进度（Diff 列即积压量）
mqadmin consumerProgress -n 192.168.150.101:9876 -g order-consumer-group

# 重置消费位点（回退从头消费）
mqadmin resetOffsetByTime -n 192.168.150.101:9876 \
  -g order-consumer-group -t order-topic -s <timestamp>
```

### 6.3 常见问题
| 问题 | 原因 | 解决 |
|------|------|------|
| 消息重复消费 | 网络重试、消费超时 | 消费端幂等设计 |
| 消息顺序乱 | 多 queue 并发消费 | 单 queue + 顺序消费模式 |
| 事务消息 hang | 回查逻辑异常 | 检查 checkLocalTransaction |
| 消费速度慢 | 消费逻辑耗时 | 增加 consumer、批量消费 |
| 消息丢失 | 刷盘策略/复制策略不当 | 同步刷盘 + SYNC_MASTER |

---

## 7. 参考链接

- [RocketMQ 官方文档](https://rocketmq.apache.org/docs/)
- [Spring Cloud Stream 官方文档](https://docs.spring.io/spring-cloud-stream/docs/current/reference/html/)
- [RocketMQ 学习站](https://rocketmq-learning.com/)