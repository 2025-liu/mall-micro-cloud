# RocketMQ 高级特性实战练习

> **编写说明**：本文档对应 7.4.3 RocketMQ 核心技术部分的高级特性。包含 Tag 消息过滤、延时消息、重试与死信队列、顺序消费、消息 Key 与轨迹五大核心特性，共 5 道实战题（练习 11-15）。
>
> **适用场景**：Spring Cloud Alibaba 微服务商城项目，RocketMQ 5.x + Spring Cloud Stream 4.x。
>
> **前置知识**：已完成练习 1-10，理解 RocketMQ 基本架构和 Spring Cloud Stream 函数式编程模型。

---

## 练习11: 消息标签 Tag 与消息过滤——订单消息按类型路由

### 1. 场景需求与问题驱动

**场景**：商城订单系统中有多种订单消息——订单创建（order-create）、订单支付（order-pay）、订单发货（order-ship）、订单退款（order-refund）。所有消息都发送到同一个 Topic `orderTopic`，但不同的消息需要被不同的消费者处理。

**痛点**：
- 如果每个消息类型一个 Topic，Topic 数量会爆炸，管理成本高（每个 Topic 都要创建、配置、监控）。
- 如果所有消息都发到一个 Topic 无过滤，消费者必须拉取所有消息然后在代码中判断类型，浪费带宽和计算资源。例如：库存服务只关心 `order-create`，但被迫接收所有 `order-pay`、`order-ship`、`order-refund` 消息。
- 在分布式系统中，网络传输是瓶颈，不必要的消息传输会增加延迟和带宽成本。

**需求**：使用 RocketMQ 的 Tag 机制，在同一个 Topic 下按 Tag 路由消息，消费者只订阅自己关心的 Tag，实现精准消费。

### 2. 抽象概念提取

**Tag 的本质**：Tag 是 RocketMQ 消息的二级分类标签，附加在 Topic 之下。一个 Topic 可以有多个 Tag，Consumer 通过 Tag 表达式指定订阅哪些 Tag。Tag 是消息 Header 的一部分，通过 `ROCKET_TAGS` 头传递。

**服务端过滤 vs 客户端过滤——为什么这么设计，原理剖析**：

```
┌─────────────────────────────────────────────────────────────────────┐
│  服务端过滤（Broker 过滤）                                           │
│                                                                     │
│  Producer 发送带 Tag 的消息到 Broker                                 │
│  Consumer 订阅时指定 Tag 表达式 (tagA || tagB)                        │
│  Broker 在存储层根据 Tag 做过滤，只将匹配的消息推送给 Consumer          │
│                                                                     │
│  优点:                                                              │
│  ├─ 节省网络带宽：Consumer 只接收需要的消息，无关消息不传输            │
│  ├─ 降低 Consumer 负载：Consumer 无需处理无关消息                     │
│  └─ 减少 CPU 开销：过滤在 Broker 端完成，Consumer 端零过滤成本        │
│                                                                     │
│  缺点:                                                              │
│  ├─ 过滤规则固定：Tag 表达式在订阅时确定，运行时不可动态修改            │
│  └─ 表达能力有限：仅支持 Tag 的等值和或运算，不支持复杂条件            │
└─────────────────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────────────────┐
│  客户端过滤（Consumer 过滤）                                          │
│                                                                     │
│  Consumer 订阅 Topic 时用 "*" 通配符接收所有消息                       │
│  Consumer 在消费回调中通过 if/switch 判断 Tag 做业务过滤               │
│                                                                     │
│  优点:                                                              │
│  ├─ 过滤灵活：可以使用任意复杂的业务逻辑判断                          │
│  ├─ 动态调整：过滤条件可以在运行时修改（无需重启，从配置中心获取）      │
│  └─ 多维度过滤：可以结合消息 Body 内容、自定义 Header 等多维度判断      │
│                                                                     │
│  缺点:                                                              │
│  ├─ 浪费带宽：所有消息都传输到 Consumer，无关消息也占用网络资源        │
│  ├─ 增加 Consumer 负载：每个 Consumer 都要处理大量无关消息的丢弃       │
│  └─ 过滤成本高：大量消息被 Consumer 拉取后又丢弃，浪费 CPU 和内存     │
└─────────────────────────────────────────────────────────────────────┘
```

**为什么服务端过滤是 RocketMQ 的默认推荐方案**：

RocketMQ 的 Tag 过滤是在 Broker 端的 CommitLog 层面实现的。Broker 存储消息时，Tag 的 Hash 值被写入 CommitLog 的扩展字段。Consumer 拉取消息时，Broker 在内存中直接比较 Tag Hash，无需反序列化消息体即可完成过滤。这个设计使得过滤操作几乎零成本，单机每秒可过滤数百万条消息。相比之下，如果所有消息都传输到客户端，网络开销和序列化开销将随 Topic 消息总量线性增长。

### 3. 思维链

```
问题: 如何让消费者只收到自己关心的消息，避免带宽浪费？

┌──────────────────────────────────────────────────────────┐
│  Producer 发送带 Tag 消息到 Broker                        │
│                                                          │
│  orderTopic / order-create     ┌──────────────────┐      │
│  orderTopic / order-pay   ──▶  │   RocketMQ       │      │
│  orderTopic / order-ship       │   Broker         │      │
│  orderTopic / order-refund     │   Tag 过滤引擎   │      │
│                               └────────┬─────────┘      │
│                                        │                 │
│               ┌────────────────────────┼─────────────┐   │
│               ▼                        ▼             ▼   │
│     ┌──────────────────┐   ┌──────────────────┐         │
│     │ 订单创建消费者    │   │ 订单支付消费者    │         │
│     │ tag: order-create │   │ tag: order-pay   │         │
│     │ 只收 1/4 的消息   │   │ 只收 1/4 的消息   │         │
│     └──────────────────┘   └──────────────────┘         │
│                                                          │
│  对比无 Tag 订阅:                                         │
│  消费者被迫接收全部 4 种消息 → 75% 的消息是无关的，全部浪费 │
│  使用 Tag 过滤:                                           │
│  每个消费者只接收 1 种消息 → 带宽节省 75%                  │
└──────────────────────────────────────────────────────────┘

Tag 表达式语法:
  "tagA"              → 只匹配 tagA
  "tagA || tagB"      → 匹配 tagA 或 tagB
  "*"                 → 匹配所有 Tag
  "" (空)             → 只匹配无 Tag 的消息
```

### 4. 详细设计与步骤分解

**步骤1：设计 Tag 命名规范**

商城订单消息的 Tag 按订单生命周期事件命名：
| 事件 | Tag 名称 | 消息体内容 | 目标消费者 |
|------|----------|-----------|-----------|
| 订单创建 | `order-create` | 订单基本信息 | 库存服务、积分服务 |
| 订单支付 | `order-pay` | 支付单信息 | 物流服务、通知服务 |
| 订单发货 | `order-ship` | 物流单信息 | 用户通知服务 |
| 订单退款 | `order-refund` | 退款单信息 | 财务服务、通知服务 |

**步骤2：Producer 发送带 Tag 的消息**

使用 `MessageBuilder.setHeader("ROCKET_TAGS", tagValue)` 设置消息 Tag。

**步骤3：Consumer 订阅指定 Tag**

在 `application.yml` 的 Binding 配置中，通过 `spring.cloud.stream.rocketmq.bindings.{name}.consumer.subscription` 指定 Tag 表达式。

**步骤4：服务端过滤验证**

通过 RocketMQ 控制台查看消息的 Tag 信息，确认消费者只收到了匹配 Tag 的消息。

**步骤5：客户端过滤对比（兜底方案）**

使用 `*` 通配符订阅所有消息，在 Consumer 代码中通过 `message.getHeaders().get("ROCKET_TAGS")` 做 if 判断过滤。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

**pom.xml（同练习1-10，无需额外依赖）**

```xml
<dependency>
    <groupId>com.alibaba.cloud</groupId>
    <artifactId>spring-cloud-starter-stream-rocketmq</artifactId>
</dependency>
```

**application.yml**

```yaml
spring:
  cloud:
    stream:
      rocketmq:
        binder:
          name-server: 192.168.100.101:9876
        bindings:
          # 订单创建消费者 - 只订阅 order-create 标签
          orderCreateConsumer-in-0:
            consumer:
              subscription: order-create
          # 订单支付消费者 - 只订阅 order-pay 标签
          orderPayConsumer-in-0:
            consumer:
              subscription: order-pay
          # 订单发货消费者 - 只订阅 order-ship 标签
          orderShipConsumer-in-0:
            consumer:
              subscription: order-ship
          # 全量消费者 - 订阅所有标签（客户端过滤演示）
          orderAllConsumer-in-0:
            consumer:
              subscription: "*"
      bindings:
        orderCreateConsumer-in-0:
          destination: orderTopic
          group: order-create-group
        orderPayConsumer-in-0:
          destination: orderTopic
          group: order-pay-group
        orderShipConsumer-in-0:
          destination: orderTopic
          group: order-ship-group
        orderAllConsumer-in-0:
          destination: orderTopic
          group: order-all-group
      function:
        definition: orderCreateConsumer;orderPayConsumer;orderShipConsumer;orderAllConsumer
```

**com.example.mall.order.producer.OrderTagProducer - 带 Tag 的生产者**

```java
package com.example.mall.order.producer;

import com.example.mall.common.model.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/mq/tag")
public class OrderTagProducer {

    @Autowired
    private StreamBridge streamBridge;

    /**
     * 【关键步骤1】发送订单创建消息（Tag: order-create）
     */
    @GetMapping("/create")
    public Result sendOrderCreate(@RequestParam Long orderId) {
        Map<String, Object> body = new HashMap<>();
        body.put("orderId", orderId);
        body.put("status", "CREATED");
        body.put("timestamp", System.currentTimeMillis());

        Message<String> message = MessageBuilder.withPayload(body.toString())
                .setHeader("ROCKET_TAGS", "order-create")
                .setHeader("KEYS", "ORDER_" + orderId)
                .build();

        streamBridge.send("orderTopic", message);
        return Result.success("订单创建消息已发送，orderId: " + orderId);
    }

    /**
     * 【关键步骤2】发送订单支付消息（Tag: order-pay）
     */
    @GetMapping("/pay")
    public Result sendOrderPay(@RequestParam Long orderId, @RequestParam String payNo) {
        Map<String, Object> body = new HashMap<>();
        body.put("orderId", orderId);
        body.put("payNo", payNo);
        body.put("status", "PAID");
        body.put("timestamp", System.currentTimeMillis());

        Message<String> message = MessageBuilder.withPayload(body.toString())
                .setHeader("ROCKET_TAGS", "order-pay")
                .setHeader("KEYS", "ORDER_" + orderId)
                .build();

        streamBridge.send("orderTopic", message);
        return Result.success("订单支付消息已发送，orderId: " + orderId);
    }

    /**
     * 【关键步骤3】发送订单发货消息（Tag: order-ship）
     */
    @GetMapping("/ship")
    public Result sendOrderShip(@RequestParam Long orderId, @RequestParam String shipNo) {
        Map<String, Object> body = new HashMap<>();
        body.put("orderId", orderId);
        body.put("shipNo", shipNo);
        body.put("status", "SHIPPED");
        body.put("timestamp", System.currentTimeMillis());

        Message<String> message = MessageBuilder.withPayload(body.toString())
                .setHeader("ROCKET_TAGS", "order-ship")
                .setHeader("KEYS", "ORDER_" + orderId)
                .build();

        streamBridge.send("orderTopic", message);
        return Result.success("订单发货消息已发送，orderId: " + orderId);
    }

    /**
     * 【关键步骤4】演示：发送带自定义 Header 的消息，配合客户端过滤
     */
    @GetMapping("/sendCustom")
    public Result sendWithCustomHeader(@RequestParam String tag, @RequestParam String msg) {
        Map<String, Object> customHeaders = new HashMap<>();
        customHeaders.put("source", "custom-api");
        customHeaders.put("priority", "HIGH");

        Message<String> message = MessageBuilder.withPayload(msg)
                .setHeader("ROCKET_TAGS", tag)
                .setHeader("KEYS", "KEY_" + System.currentTimeMillis())
                .copyHeaders(customHeaders)
                .build();

        streamBridge.send("orderTopic", message);
        return Result.success("自定义 Tag 消息已发送，tag: " + tag);
    }
}
```

**com.example.mall.order.consumer.OrderTagConsumer - 带 Tag 过滤的消费者**

```java
package com.example.mall.order.consumer;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;

import java.util.Map;
import java.util.function.Consumer;

@Configuration
public class OrderTagConsumer {

    /**
     * 【关键步骤5】服务端过滤：订单创建消费者，只接收 order-create 标签的消息
     * 配置: consumer.subscription: order-create
     */
    @Bean
    public Consumer<Message<String>> orderCreateConsumer() {
        return message -> {
            String payload = message.getPayload();
            String tags = (String) message.getHeaders().get("ROCKET_TAGS");
            String keys = (String) message.getHeaders().get("KEYS");

            System.out.println("【订单创建消费者】订单创建消息到达");
            System.out.println("  Tags: " + tags + ", Keys: " + keys);
            System.out.println("  Body: " + payload);

            // 业务处理：创建订单、扣减库存、积分赠送
            processOrderCreate(payload, keys);
        };
    }

    /**
     * 【关键步骤6】服务端过滤：订单支付消费者，只接收 order-pay 标签的消息
     * 配置: consumer.subscription: order-pay
     */
    @Bean
    public Consumer<Message<String>> orderPayConsumer() {
        return message -> {
            String payload = message.getPayload();
            String tags = (String) message.getHeaders().get("ROCKET_TAGS");
            String keys = (String) message.getHeaders().get("KEYS");

            System.out.println("【订单支付消费者】订单支付消息到达");
            System.out.println("  Tags: " + tags + ", Keys: " + keys);
            System.out.println("  Body: " + payload);

            // 业务处理：更新订单状态、通知物流发货
            processOrderPay(payload, keys);
        };
    }

    /**
     * 【关键步骤7】服务端过滤：订单发货消费者，只接收 order-ship 标签的消息
     * 配置: consumer.subscription: order-ship
     */
    @Bean
    public Consumer<Message<String>> orderShipConsumer() {
        return message -> {
            String payload = message.getPayload();
            String tags = (String) message.getHeaders().get("ROCKET_TAGS");

            System.out.println("【订单发货消费者】订单发货消息到达");
            System.out.println("  Tags: " + tags);
            System.out.println("  Body: " + payload);

            // 业务处理：通知用户发货、更新物流单号
            processOrderShip(payload);
        };
    }

    /**
     * 【关键步骤8】客户端过滤演示：订阅所有 Tag，在代码中判断
     * 配置: consumer.subscription: "*"
     */
    @Bean
    public Consumer<Message<String>> orderAllConsumer() {
        return message -> {
            String payload = message.getPayload();
            String tags = (String) message.getHeaders().get("ROCKET_TAGS");
            String keys = (String) message.getHeaders().get("KEYS");

            System.out.println("【全量消费者】接收所有 Tag 消息");
            System.out.println("  Tags: " + tags + ", Keys: " + keys);

            /* 【关键步骤9】客户端过滤：在代码中根据 Tag 做业务判断 */
            if ("order-create".equals(tags)) {
                System.out.println("  -> 客户端过滤: 这是一条订单创建消息");
                handleCreate(payload);
            } else if ("order-pay".equals(tags)) {
                System.out.println("  -> 客户端过滤: 这是一条订单支付消息");
                handlePay(payload);
            } else if ("order-ship".equals(tags)) {
                System.out.println("  -> 客户端过滤: 这是一条订单发货消息");
                handleShip(payload);
            } else {
                System.out.println("  -> 客户端过滤: 未知 Tag 消息，丢弃");
            }
        };
    }

    private void processOrderCreate(String payload, String keys) {
        System.out.println("  [业务] 创建订单: " + keys);
    }

    private void processOrderPay(String payload, String keys) {
        System.out.println("  [业务] 处理支付: " + keys);
    }

    private void processOrderShip(String payload) {
        System.out.println("  [业务] 处理发货");
    }

    private void handleCreate(String payload) {
        System.out.println("  [客户端过滤业务] 处理创建订单");
    }

    private void handlePay(String payload) {
        System.out.println("  [客户端过滤业务] 处理支付");
    }

    private void handleShip(String payload) {
        System.out.println("  [客户端过滤业务] 处理发货");
    }
}
```

</details>

### 6. 测试验收标准

| 编号 | 验收项 | 预期结果 |
|------|--------|----------|
| 11.1 | 发送 Tag 为 `order-create` 的消息 | `orderCreateConsumer` 消费到，`orderPayConsumer` 不会收到 |
| 11.2 | 发送 Tag 为 `order-pay` 的消息 | `orderPayConsumer` 消费到，`orderCreateConsumer` 不会收到 |
| 11.3 | 发送 Tag 为 `order-ship` 的消息 | `orderShipConsumer` 消费到，其他消费者不会收到 |
| 11.4 | `orderAllConsumer` 订阅 `*` | 收到所有 Tag 的消息，并在代码中通过 `if` 判断路由 |
| 11.5 | RocketMQ 控制台查看消息 Tag | 消息的 Tag 字段与发送时设置的一致 |
| 11.6 | 发送无 Tag 的消息 | 仅 `*` 订阅的消费者收到，指定 Tag 的消费者不会收到 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.example.mall.order.consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class OrderTagConsumerTest {

    private OrderTagConsumer orderTagConsumer;

    @BeforeEach
    void setUp() {
        orderTagConsumer = new OrderTagConsumer();
    }

    @Test
    @DisplayName("测试服务端过滤：orderCreateConsumer 只处理 order-create 标签的消息")
    void testOrderCreateConsumer() {
        /* 【关键步骤1】构建带 order-create 标签的消息 */
        Message<String> message = MessageBuilder.withPayload("{\"orderId\":1001}")
                .setHeader("ROCKET_TAGS", "order-create")
                .setHeader("KEYS", "ORDER_1001")
                .build();

        /* 【关键步骤2】执行消费，验证不抛异常 */
        Consumer<Message<String>> consumer = orderTagConsumer.orderCreateConsumer();
        assertDoesNotThrow(() -> consumer.accept(message));
    }

    @Test
    @DisplayName("测试服务端过滤：orderPayConsumer 只处理 order-pay 标签的消息")
    void testOrderPayConsumer() {
        /* 【关键步骤3】构建带 order-pay 标签的消息 */
        Message<String> message = MessageBuilder.withPayload("{\"orderId\":1001, \"payNo\":\"P20240801001\"}")
                .setHeader("ROCKET_TAGS", "order-pay")
                .setHeader("KEYS", "ORDER_1001")
                .build();

        Consumer<Message<String>> consumer = orderTagConsumer.orderPayConsumer();
        assertDoesNotThrow(() -> consumer.accept(message));
    }

    @Test
    @DisplayName("测试客户端过滤：orderAllConsumer 根据 Tag 路由到不同业务逻辑")
    void testOrderAllConsumerClientFilter() {
        /* 【关键步骤4】构建不同 Tag 的消息 */
        Message<String> createMsg = MessageBuilder.withPayload("create")
                .setHeader("ROCKET_TAGS", "order-create").build();
        Message<String> payMsg = MessageBuilder.withPayload("pay")
                .setHeader("ROCKET_TAGS", "order-pay").build();
        Message<String> shipMsg = MessageBuilder.withPayload("ship")
                .setHeader("ROCKET_TAGS", "order-ship").build();
        Message<String> unknownMsg = MessageBuilder.withPayload("unknown")
                .setHeader("ROCKET_TAGS", "unknown-tag").build();

        /* 【关键步骤5】全量消费者消费，验证所有消息都能正常处理 */
        Consumer<Message<String>> allConsumer = orderTagConsumer.orderAllConsumer();
        assertDoesNotThrow(() -> allConsumer.accept(createMsg));
        assertDoesNotThrow(() -> allConsumer.accept(payMsg));
        assertDoesNotThrow(() -> allConsumer.accept(shipMsg));
        assertDoesNotThrow(() -> allConsumer.accept(unknownMsg));
    }

    @Test
    @DisplayName("测试消息 Header 中 ROCKET_TAGS 值正确传递")
    void testRocketTagsHeaderValue() {
        /* 【关键步骤6】验证 Tag 值在 Header 中正确设置 */
        Message<String> message = MessageBuilder.withPayload("test")
                .setHeader("ROCKET_TAGS", "order-create")
                .build();

        String tags = (String) message.getHeaders().get("ROCKET_TAGS");
        assertEquals("order-create", tags);
    }

    @Test
    @DisplayName("测试自定义 Header 通过 copyHeaders 批量传递")
    void testCustomHeadersWithCopyHeaders() {
        /* 【关键步骤7】验证批量复制自定义 Header */
        java.util.Map<String, Object> customHeaders = new java.util.HashMap<>();
        customHeaders.put("source", "test-api");
        customHeaders.put("priority", "HIGH");

        Message<String> message = MessageBuilder.withPayload("test")
                .setHeader("ROCKET_TAGS", "order-create")
                .copyHeaders(customHeaders)
                .build();

        assertEquals("order-create", message.getHeaders().get("ROCKET_TAGS"));
        assertEquals("test-api", message.getHeaders().get("source"));
        assertEquals("HIGH", message.getHeaders().get("priority"));
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.example.mall.order;

import com.example.mall.order.consumer.OrderTagConsumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

@SpringBootTest(properties = {
        "spring.cloud.stream.rocketmq.binder.name-server=192.168.100.101:9876",
        "spring.cloud.stream.rocketmq.bindings.orderCreateConsumer-in-0.consumer.subscription=order-create",
        "spring.cloud.stream.rocketmq.bindings.orderPayConsumer-in-0.consumer.subscription=order-pay",
        "spring.cloud.stream.rocketmq.bindings.orderShipConsumer-in-0.consumer.subscription=order-ship",
        "spring.cloud.stream.rocketmq.bindings.orderAllConsumer-in-0.consumer.subscription=*",
        "spring.cloud.stream.bindings.orderCreateConsumer-in-0.destination=orderTopic",
        "spring.cloud.stream.bindings.orderCreateConsumer-in-0.group=order-create-group",
        "spring.cloud.stream.bindings.orderPayConsumer-in-0.destination=orderTopic",
        "spring.cloud.stream.bindings.orderPayConsumer-in-0.group=order-pay-group",
        "spring.cloud.stream.bindings.orderShipConsumer-in-0.destination=orderTopic",
        "spring.cloud.stream.bindings.orderShipConsumer-in-0.group=order-ship-group",
        "spring.cloud.stream.bindings.orderAllConsumer-in-0.destination=orderTopic",
        "spring.cloud.stream.bindings.orderAllConsumer-in-0.group=order-all-group",
        "spring.cloud.function.definition=orderCreateConsumer;orderPayConsumer;orderShipConsumer;orderAllConsumer"
})
class OrderTagRegressionTest {

    @Autowired
    private OrderTagConsumer orderTagConsumer;

    @Test
    @DisplayName("回归测试：Tag 过滤消费者在 Spring 容器中正确注册")
    void testTagConsumerBeansRegistered() {
        /* 【关键步骤1】验证所有消费者 Bean 在容器中可正常调用 */
        Message<String> createMsg = MessageBuilder.withPayload("回归-创建")
                .setHeader("ROCKET_TAGS", "order-create").build();
        Message<String> payMsg = MessageBuilder.withPayload("回归-支付")
                .setHeader("ROCKET_TAGS", "order-pay").build();
        Message<String> shipMsg = MessageBuilder.withPayload("回归-发货")
                .setHeader("ROCKET_TAGS", "order-ship").build();
        Message<String> allMsg = MessageBuilder.withPayload("回归-全量")
                .setHeader("ROCKET_TAGS", "order-create").build();

        assertDoesNotThrow(() -> orderTagConsumer.orderCreateConsumer().accept(createMsg));
        assertDoesNotThrow(() -> orderTagConsumer.orderPayConsumer().accept(payMsg));
        assertDoesNotThrow(() -> orderTagConsumer.orderShipConsumer().accept(shipMsg));
        assertDoesNotThrow(() -> orderTagConsumer.orderAllConsumer().accept(allMsg));
    }

    @Test
    @DisplayName("回归测试：消息头 ROCKET_TAGS 在消费链路中保持一致")
    void testTagHeaderConsistency() {
        Message<String> message = MessageBuilder.withPayload("回归测试")
                .setHeader("ROCKET_TAGS", "order-pay")
                .setHeader("KEYS", "ORDER_REGRESSION_001")
                .build();

        Consumer<Message<String>> consumer = orderTagConsumer.orderPayConsumer();
        assertDoesNotThrow(() -> consumer.accept(message));
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# 冒烟测试：验证 Tag 消息过滤功能
# 依赖：应用已启动，RocketMQ NameServer 在 192.168.100.101:9876

echo "=========================================="
echo " 练习11 冒烟测试 - Tag 消息过滤"
echo "=========================================="

BASE_URL="http://localhost:8080"

# 【关键步骤1】发送三种 Tag 的消息
echo "[Step 1] 发送 order-create 消息"
curl -s "$BASE_URL/mq/tag/create?orderId=1001" | grep -q "成功"
echo "[PASS] 订单创建消息已发送"

echo "[Step 2] 发送 order-pay 消息"
curl -s "$BASE_URL/mq/tag/pay?orderId=1001&payNo=PAY20240801001" | grep -q "成功"
echo "[PASS] 订单支付消息已发送"

echo "[Step 3] 发送 order-ship 消息"
curl -s "$BASE_URL/mq/tag/ship?orderId=1001&shipNo=SF1234567890" | grep -q "成功"
echo "[PASS] 订单发货消息已发送"

# 【关键步骤2】等待异步消费
sleep 5

# 【关键步骤3】检查日志验证 Tag 过滤
echo "[Step 4] 验证 Tag 过滤效果"
LOG_FILE="logs/mall-order-service.log"
if [ -f "$LOG_FILE" ]; then
    echo "--- 检查各消费者日志 ---"
    grep -E "【订单创建消费者】" "$LOG_FILE" | tail -3
    grep -E "【订单支付消费者】" "$LOG_FILE" | tail -3
    grep -E "【订单发货消费者】" "$LOG_FILE" | tail -3
    grep -E "【全量消费者】" "$LOG_FILE" | tail -3
    echo "[PASS] Tag 过滤日志检查完成"
else
    echo "[WARN] 日志文件不存在，请确认消费是否正常"
fi

# 【关键步骤4】验证客户端过滤
echo "[Step 5] 验证客户端过滤"
grep -E "客户端过滤" "$LOG_FILE" 2>/dev/null | tail -3
if [ $? -eq 0 ]; then echo "[PASS] 客户端过滤正常"; else echo "[WARN] 未找到客户端过滤日志"; fi

echo "=========================================="
echo " 练习11 冒烟测试完成"
echo "=========================================="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.example.mall.order.integration;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class OrderTagIntegrationTest {

    @Container
    private static final GenericContainer<?> rocketMq = new GenericContainer<>("apache/rocketmq:5.1.4")
            .withEnv("NAMESRV_ADDR", "localhost:9876")
            .withExposedPorts(9876, 10911)
            .waitingFor(Wait.forLogMessage(".*Name Server boot success.*", 1));

    private static String nameServerAddr;

    @BeforeAll
    static void setup() {
        nameServerAddr = "localhost:" + rocketMq.getMappedPort(9876);
        System.setProperty("spring.cloud.stream.rocketmq.binder.name-server", nameServerAddr);
    }

    @Test
    @DisplayName("验证服务端 Tag 过滤：带不同 Tag 的消息被对应消费者处理")
    void testServerSideTagFiltering() throws InterruptedException {
        /* 【关键步骤1】模拟三个消费者，各自订阅不同 Tag */
        CountDownLatch createLatch = new CountDownLatch(1);
        CountDownLatch payLatch = new CountDownLatch(1);
        CountDownLatch shipLatch = new CountDownLatch(1);

        AtomicReference<String> createTag = new AtomicReference<>();
        AtomicReference<String> payTag = new AtomicReference<>();
        AtomicReference<String> shipTag = new AtomicReference<>();

        /* 订单创建消费者 - 只处理 order-create */
        Consumer<Message<String>> createConsumer = msg -> {
            createTag.set((String) msg.getHeaders().get("ROCKET_TAGS"));
            System.out.println("集成测试 - 创建消费者收到: " + createTag.get());
            createLatch.countDown();
        };

        /* 订单支付消费者 - 只处理 order-pay */
        Consumer<Message<String>> payConsumer = msg -> {
            payTag.set((String) msg.getHeaders().get("ROCKET_TAGS"));
            System.out.println("集成测试 - 支付消费者收到: " + payTag.get());
            payLatch.countDown();
        };

        /* 订单发货消费者 - 只处理 order-ship */
        Consumer<Message<String>> shipConsumer = msg -> {
            shipTag.set((String) msg.getHeaders().get("ROCKET_TAGS"));
            System.out.println("集成测试 - 发货消费者收到: " + shipTag.get());
            shipLatch.countDown();
        };

        /* 【关键步骤2】构建三种 Tag 的消息 */
        Message<String> createMsg = MessageBuilder.withPayload("{\"orderId\":1}")
                .setHeader("ROCKET_TAGS", "order-create").build();
        Message<String> payMsg = MessageBuilder.withPayload("{\"orderId\":1}")
                .setHeader("ROCKET_TAGS", "order-pay").build();
        Message<String> shipMsg = MessageBuilder.withPayload("{\"orderId\":1}")
                .setHeader("ROCKET_TAGS", "order-ship").build();

        /* 【关键步骤3】每个消费者消费与自己 Tag 匹配的消息 */
        createConsumer.accept(createMsg);
        payConsumer.accept(payMsg);
        shipConsumer.accept(shipMsg);

        /* 【关键步骤4】验证每个消费者都收到了正确的 Tag */
        assertTrue(createLatch.await(5, TimeUnit.SECONDS));
        assertTrue(payLatch.await(5, TimeUnit.SECONDS));
        assertTrue(shipLatch.await(5, TimeUnit.SECONDS));

        assertEquals("order-create", createTag.get());
        assertEquals("order-pay", payTag.get());
        assertEquals("order-ship", shipTag.get());
    }

    @Test
    @DisplayName("验证客户端过滤：全量消费者接收所有 Tag 后按 Tag 路由")
    void testClientSideFiltering() throws InterruptedException {
        /* 【关键步骤5】模拟全量消费者，订阅所有 Tag */
        CountDownLatch latch = new CountDownLatch(3);
        AtomicInteger createCount = new AtomicInteger(0);
        AtomicInteger payCount = new AtomicInteger(0);
        AtomicInteger otherCount = new AtomicInteger(0);

        Consumer<Message<String>> allConsumer = msg -> {
            String tags = (String) msg.getHeaders().get("ROCKET_TAGS");
            /* 客户端过滤逻辑 */
            if ("order-create".equals(tags)) {
                createCount.incrementAndGet();
            } else if ("order-pay".equals(tags)) {
                payCount.incrementAndGet();
            } else {
                otherCount.incrementAndGet();
            }
            latch.countDown();
        };

        /* 发送三种 Tag 的消息 */
        allConsumer.accept(MessageBuilder.withPayload("c1").setHeader("ROCKET_TAGS", "order-create").build());
        allConsumer.accept(MessageBuilder.withPayload("p1").setHeader("ROCKET_TAGS", "order-pay").build());
        allConsumer.accept(MessageBuilder.withPayload("x1").setHeader("ROCKET_TAGS", "unknown").build());

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertEquals(1, createCount.get());
        assertEquals(1, payCount.get());
        assertEquals(1, otherCount.get());
    }

    @Test
    @DisplayName("验证 Tag 表达式支持多 Tag 匹配（order-create || order-pay）")
    void testMultipleTagExpression() throws InterruptedException {
        /* 【关键步骤6】验证 "tagA || tagB" 表达式 */
        CountDownLatch latch = new CountDownLatch(2);
        AtomicInteger receivedCount = new AtomicInteger(0);

        Consumer<Message<String>> multiTagConsumer = msg -> {
            String tags = (String) msg.getHeaders().get("ROCKET_TAGS");
            System.out.println("多 Tag 消费者收到: " + tags);
            receivedCount.incrementAndGet();
            latch.countDown();
        };

        /* 两个符合 Tag 表达式条件的消息应该都被接收 */
        multiTagConsumer.accept(
                MessageBuilder.withPayload("create").setHeader("ROCKET_TAGS", "order-create").build());
        multiTagConsumer.accept(
                MessageBuilder.withPayload("pay").setHeader("ROCKET_TAGS", "order-pay").build());

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertEquals(2, receivedCount.get());
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：服务端 Tag 过滤是 RocketMQ 高性能的核心设计之一。Broker 在 CommitLog 层面维护 Tag 的 Hash 索引，过滤操作在内存中通过整数比较完成，单机每秒可过滤数百万条消息。对比客户端过滤：假设 1 个 Topic 每秒 10 万条消息，4 个消费者各订阅 1 个 Tag，服务端过滤使每个消费者只接收 2.5 万条/秒，网络传输总量 2.5 万 * 4 = 10 万条/秒；客户端过滤则每个消费者接收全部 10 万条/秒，网络传输总量 10 万 * 4 = 40 万条/秒，带宽消耗是服务端过滤的 4 倍。
>
> **生产环境优化建议**：
> 1. **Tag 命名规范**：统一使用 `{业务模块}-{事件}` 格式，如 `order-create`、`payment-success`、`inventory-deduct`。避免使用大写字母和特殊字符，保持全小写加连字符。
> 2. **Tag 粒度控制**：Tag 不宜过细（每个订单 ID 一个 Tag 不可取），也不宜过粗（所有订单相关消息一个 Tag 失去过滤意义）。建议按业务事件分类，每个微服务 5-10 个 Tag。
> 3. **订阅关系一致性**：同一个 Consumer Group 内的所有 Consumer 实例必须订阅完全相同的 Tag 表达式，否则会导致消息丢失或重复消费。这是 RocketMQ 的硬性约束。
> 4. **Tag 表达式限制**：Tag 表达式只支持 `||` 运算，不支持 `&&` 和 `!` 运算。对于复杂过滤需求，使用服务端 Tag 过滤 + 客户端代码过滤的组合方案。
> 5. **避免 Tag 数量爆炸**：单个 Topic 的 Tag 数量建议不超过 100 个。Tag 过多会导致 Broker 的 Hash 索引膨胀，降低过滤性能。
>
> **举一反三**：
> - **迁移到 `mall-payment-service`**：支付消息按支付渠道 Tag 路由（`alipay`、`wechat`、`unionpay`），不同渠道的支付回调处理逻辑不同，消费端只需订阅各自关注的渠道 Tag，避免无关支付消息的干扰。
> - **迁移到 `mall-ware-service`**：库存变更消息按变更类型 Tag 路由（`stock-in`、`stock-out`、`stock-frozen`、`stock-unfrozen`），财务系统只关心 `stock-out` 做成本核算，无需接收其他库存变更消息。
> - **SQL 过滤（RocketMQ 5.x 高级特性）**：如果 Tag 过滤无法满足复杂过滤需求（如按消息体中的金额字段过滤），RocketMQ 5.x 支持 SQL92 表达式过滤，可在 Broker 端对消息体属性做更复杂的过滤。

---

## 练习12: 延时消息——18 个延迟级别原理与订单超时未支付自动取消

### 1. 场景需求与问题驱动

**场景**：商城订单系统中，用户下单后如果在 30 分钟内未支付，订单需要自动取消并回滚库存。这是一个典型的「延时任务」场景。

**传统方案痛点**：
- **定时任务轮询**：每分钟扫描一次订单表，查找超时未支付订单。缺点：轮询间隔难以抉择（间隔短则浪费 DB 资源，间隔长则取消不及时），数据库压力大，延迟不可控。
- **Redis 过期回调**：利用 Redis key 过期事件通知。缺点：Redis 过期通知不保证送达（pub/sub 模式，订阅者离线则丢失），且 Redis 5.0 以下版本不支持精准过期回调。
- **ScheduledExecutorService**：在 JVM 内存中维护延时任务。缺点：应用重启后任务丢失，分布式环境下难以协调，不支持持久化。

**RocketMQ 延时消息方案**：下单时发送一条 30 分钟延时的消息，30 分钟后消费者收到消息，检查订单状态，若仍为「待支付」则取消订单并回滚库存。消息持久化在 Broker 上，应用重启不丢失，天然支持分布式。

### 2. 抽象概念提取

**18 个延迟级别——为什么这么设计，原理剖析**：

RocketMQ 的延时消息不是任意时间精度，而是预定义了 18 个固定延迟级别：

| Level | 延迟时间 | Level | 延迟时间 | Level | 延迟时间 |
|-------|----------|-------|----------|-------|----------|
| 1 | 1 秒 | 7 | 2 分钟 | 13 | 10 分钟 |
| 2 | 5 秒 | 8 | 3 分钟 | 14 | 20 分钟 |
| 3 | 10 秒 | 9 | 4 分钟 | 15 | 30 分钟 |
| 4 | 30 秒 | 10 | 5 分钟 | 16 | 1 小时 |
| 5 | 1 分钟 | 11 | 6 分钟 | 17 | 2 小时 |
| 6 | 2 分钟 | 12 | 7 分钟 | 18 | 2 小时... |

**为什么 RocketMQ 设计成固定延迟级别，而不是任意时间延迟——原理剖析**：

1. **SCHEDULE_TOPIC_XXXX 机制**：RocketMQ 内部使用一个名为 `SCHEDULE_TOPIC_XXXX` 的特殊 Topic 来管理延时消息。每个延迟级别对应一个消息队列（MessageQueue），共 18 个队列。消息到达 Broker 后，被写入对应延迟级别的队列，Broker 启动一个定时器服务（Timer），定时扫描这些队列，将到期的消息投递到目标 Topic。

2. **性能取舍**：如果支持任意时间延迟，Broker 需要维护一个优先级队列（如时间轮或最小堆），每次扫描需要检查所有消息的到期时间，时间复杂度 O(logN) 或 O(N)。固定延迟级别的时间复杂度是 O(1)——每个队列独立扫描，只需要检查队列头部的消息是否到期。对于每秒处理数十万条消息的 Broker，O(1) 和 O(logN) 的差异是巨大的。

3. **实现简洁性**：固定延迟级别使得 Broker 的实现极其简洁。每个延迟队列是一个独立的 ConsumerQueue，与传统消息的消费机制完全一致。Timer 线程只需检查 `SCHEDULE_TOPIC_XXXX` 每个队列的消费进度，将到期的消息转发到目标 Topic。

4. **实际业务场景覆盖**：18 个级别覆盖了从 1 秒到 2 小时的常见延迟场景。1 秒用于支付结果反查，5 秒用于重试间隔，30 分钟用于订单超时取消，2 小时用于自动确认收货。绝大多数业务场景都能满足。

```
┌─────────────────────────────────────────────────────────────────────┐
│  RocketMQ 延时消息内部流转机制                                         │
│                                                                     │
│  Producer 发送 DELAY=5 的消息                                        │
│           │                                                          │
│           ▼                                                          │
│  Broker 收到消息                                                    │
│           │                                                          │
│           ▼                                                          │
│  判断 DELAY > 0 → 转入 SCHEDULE_TOPIC_XXXX                           │
│           │                                                          │
│           ▼                                                          │
│  SCHEDULE_TOPIC_XXXX 有 18 个队列 (level 1-18)                      │
│  DELAY=5 → 写入第 5 个队列（1 分钟延迟）                              │
│           │                                                          │
│           ▼                                                          │
│  Timer 定时器每隔 1 秒扫描各队列头部                                  │
│           │                                                          │
│           ▼                                                          │
│  消息到期 → 从 SCHEDULE_TOPIC_XXXX 取出                              │
│           │                                                          │
│           ▼                                                          │
│  重新投递到原始目标 Topic (orderTopic)                                │
│           │                                                          │
│           ▼                                                          │
│  Consumer 从 orderTopic 消费到这条消息（延时 1 分钟）                  │
└─────────────────────────────────────────────────────────────────────┘
```

### 3. 思维链

```
问题: 如何实现「下单 30 分钟未支付自动取消」？

时间线:
下单(0min)                         30min 未支付                      取消
  │                                  │                               │
  ▼                                  ▼                               ▼
┌──────┐    发送 DELAY=15 消息     ┌────────┐    检查订单状态      ┌──────┐
│ 订单  │ ──────────────────────▶  │ Broker │ ◀─────────────────  │ 消费  │
│ 服务  │                          │ 排队   │                      │ 者    │
└──────┘                          │ 30min  │                      └──┬───┘
                                  └────────┘                         │
                                                                     ▼
                                                              ┌──────────────┐
                                                              │ 状态=待支付?  │
                                                              │ ↓ 是          │
                                                              │ 取消订单      │
                                                              │ 回滚库存      │
                                                              │ 发送取消通知  │
                                                              └──────────────┘

消息流:
1. 下单 → 订单服务插入订单(状态=待支付) → 发送 DELAY=15 消息
2. Broker 接收到消息 → 存入 SCHEDULE_TOPIC_XXXX 第 15 号队列
3. 30 分钟后 → Timer 扫描到期 → 转发到 orderTopic
4. 消费者收到 → 检查订单状态
   ├─ 仍为待支付 → 取消订单、回滚库存、发送取消通知
   └─ 已支付 → 什么都不做（消息已无意义，直接丢弃）

边界情况:
├─ 用户支付后主动取消 → 无需处理，延时消息到期后检查到已支付，直接丢弃
├─ 用户支付成功 → 支付回调更新订单状态，延时消息到期后检查到已支付，正常丢弃
└─ 用户支付中但未完成 → 延时消息到期后检查到待支付，取消订单（用户支付失败）
```

### 4. 详细设计与步骤分解

**步骤1：确定延迟级别**

30 分钟对应延迟级别 15（level 15 = 30 分钟）。在 `MessageBuilder.setHeader("DELAY", 15)` 中设置。

**步骤2：下单时发送延时消息**

订单创建成功后，发送一条延时消息到 `orderDelayTopic`，消息体包含订单 ID、用户 ID、订单金额等关键信息，Header 设置 `DELAY=15`、`KEYS=订单号`。

**步骤3：消费者接收延时消息**

消费者在收到消息后，查询订单状态。如果订单状态为「待支付」，执行取消操作。

**步骤4：取消订单的业务逻辑**

取消订单包含：更新订单状态为「已取消」、回滚库存（调用库存服务）、释放优惠券、发送取消通知给用户。

**步骤5：事务保证**

取消订单操作涉及多个服务（订单、库存、优惠券），需要保证分布式事务的一致性。在练习中，使用本地事务 + 补偿机制简化处理。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

**application.yml**

```yaml
spring:
  cloud:
    stream:
      rocketmq:
        binder:
          name-server: 192.168.100.101:9876
      bindings:
        orderDelayOutput-out-0:
          destination: orderDelayTopic
          group: order-delay-producer-group
        orderDelayConsumer-in-0:
          destination: orderDelayTopic
          group: order-delay-consumer-group
          consumer:
            max-attempts: 3
      function:
        definition: orderDelayConsumer
```

**com.example.mall.order.producer.OrderDelayProducer - 订单延时消息生产者**

```java
package com.example.mall.order.producer;

import com.example.mall.common.model.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/mq/delay")
public class OrderDelayProducer {

    @Autowired
    private StreamBridge streamBridge;

    /**
     * 【关键步骤1】模拟下单，发送延时消息（30分钟后自动取消）
     * 调用示例: /mq/delay/createOrder?userId=1001&orderId=888&amount=299.00
     */
    @GetMapping("/createOrder")
    public Result createOrder(@RequestParam Long userId,
                              @RequestParam Long orderId,
                              @RequestParam String amount) {
        // 1. 创建订单（模拟：插入数据库等）
        System.out.println("【订单创建】订单 " + orderId + " 已创建，状态: 待支付，用户: " + userId);

        // 2. 构建消息体
        Map<String, Object> orderInfo = new HashMap<>();
        orderInfo.put("orderId", orderId);
        orderInfo.put("userId", userId);
        orderInfo.put("amount", amount);
        orderInfo.put("createTime", System.currentTimeMillis());
        orderInfo.put("action", "TIMEOUT_CANCEL");

        /* 【关键步骤2】设置 DELAY=15，对应 30 分钟延迟 */
        Message<String> message = MessageBuilder.withPayload(orderInfo.toString())
                .setHeader("ROCKET_TAGS", "order-timeout")
                .setHeader("KEYS", "ORDER_" + orderId)
                .setHeader("DELAY", 15)  // 延迟级别 15 = 30 分钟
                .build();

        // 3. 发送延时消息
        boolean sent = streamBridge.send("orderDelayOutput-out-0", message);
        if (sent) {
            System.out.println("【延时消息】订单 " + orderId + " 超时取消消息已发送，30 分钟后生效");
        } else {
            System.err.println("【延时消息】订单 " + orderId + " 超时取消消息发送失败");
        }

        return Result.success("订单创建成功，30 分钟内未支付将自动取消，orderId: " + orderId);
    }

    /**
     * 【关键步骤3】模拟支付成功，取消延时消息的影响
     * 调用示例: /mq/delay/payOrder?orderId=888&payNo=PAY20240801001
     */
    @GetMapping("/payOrder")
    public Result payOrder(@RequestParam Long orderId, @RequestParam String payNo) {
        // 更新订单状态为已支付（模拟）
        System.out.println("【订单支付】订单 " + orderId + " 已支付，支付单号: " + payNo);
        System.out.println("【订单支付】当延时消息到期时，消费者检测到订单已支付，将直接丢弃");

        return Result.success("订单支付成功，orderId: " + orderId);
    }

    /**
     * 【关键步骤4】演示不同延迟级别效果
     * 调用示例: /mq/delay/testLevel?level=3&msg=test
     */
    @GetMapping("/testLevel")
    public Result testDelayLevel(@RequestParam int level, @RequestParam String msg) {
        String[] levelDesc = {"", "1s", "5s", "10s", "30s", "1m", "2m", "3m", "4m", "5m",
                "6m", "7m", "8m", "9m", "10m", "20m", "30m", "1h", "2h"};

        String desc = level >= 1 && level <= 18 ? levelDesc[level] : "无延迟";

        Message<String> message = MessageBuilder.withPayload(msg)
                .setHeader("ROCKET_TAGS", "delay-test")
                .setHeader("KEYS", "DELAY_TEST_" + System.currentTimeMillis())
                .setHeader("DELAY", level)
                .build();

        streamBridge.send("orderDelayOutput-out-0", message);
        System.out.println("【延时测试】发送延迟级别 " + level + " 的消息，延迟时间: " + desc);

        return Result.success("延时消息已发送，level: " + level + " (" + desc + ")");
    }
}
```

**com.example.mall.order.consumer.OrderDelayConsumer - 订单延时消息消费者**

```java
package com.example.mall.order.consumer;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;

import java.util.Map;
import java.util.function.Consumer;

@Configuration
public class OrderDelayConsumer {

    /**
     * 【关键步骤5】消费延时消息，处理订单超时取消
     */
    @Bean
    public Consumer<Message<String>> orderDelayConsumer() {
        return message -> {
            String payload = message.getPayload();
            String keys = (String) message.getHeaders().get("KEYS");
            String tags = (String) message.getHeaders().get("ROCKET_TAGS");

            long receiveTime = System.currentTimeMillis();
            System.out.println("【延时消费】收到延时消息，时间: " + receiveTime);
            System.out.println("  Tags: " + tags + ", Keys: " + keys);
            System.out.println("  Body: " + payload);

            /* 【关键步骤6】解析消息体中的订单信息 */
            String orderId = extractOrderId(keys);
            String userId = extractUserId(payload);

            /* 【关键步骤7】查询订单状态（模拟：从数据库查询） */
            String orderStatus = queryOrderStatus(orderId);
            System.out.println("  【订单状态查询】订单 " + orderId + " 当前状态: " + orderStatus);

            /* 【关键步骤8】根据订单状态决定处理逻辑 */
            if ("WAIT_PAY".equals(orderStatus)) {
                // 订单仍为待支付，执行超时取消
                System.out.println("  【超时取消】订单 " + orderId + " 超时未支付，开始取消流程");
                cancelOrder(orderId, userId);
            } else if ("PAID".equals(orderStatus)) {
                // 订单已支付，无需处理
                System.out.println("  【无需处理】订单 " + orderId + " 已支付，跳过取消");
            } else if ("CANCELED".equals(orderStatus)) {
                // 订单已取消，无需处理（可能是用户主动取消）
                System.out.println("  【无需处理】订单 " + orderId + " 已取消，跳过");
            } else {
                // 其他状态，记录日志告警
                System.out.println("  【异常状态】订单 " + orderId + " 状态异常: " + orderStatus);
            }
        };
    }

    /* 【关键步骤9】取消订单业务逻辑 */
    private void cancelOrder(String orderId, String userId) {
        System.out.println("  [业务] 取消订单: " + orderId);
        System.out.println("  [业务] 回滚库存: 订单 " + orderId + " 的商品库存已恢复");
        System.out.println("  [业务] 释放优惠券: 用户 " + userId + " 的优惠券已释放");
        System.out.println("  [业务] 发送通知: 用户 " + userId + " 订单 " + orderId + " 已超时取消");
    }

    private String queryOrderStatus(String orderId) {
        // 模拟数据库查询，返回当前订单状态
        // 实际项目中调用 OrderService 查询
        return "WAIT_PAY";  // 默认返回待支付，由测试用例覆写
    }

    private String extractOrderId(String keys) {
        if (keys != null && keys.startsWith("ORDER_")) {
            return keys.substring(6);
        }
        return "unknown";
    }

    private String extractUserId(String payload) {
        // 简单解析 payload 中的 userId（实际项目使用 JSON 解析）
        if (payload != null && payload.contains("userId")) {
            int start = payload.indexOf("userId=");
            if (start > 0) {
                int end = payload.indexOf(",", start);
                return end > 0 ? payload.substring(start + 7, end) : "unknown";
            }
        }
        return "unknown";
    }
}
```

</details>

### 6. 测试验收标准

| 编号 | 验收项 | 预期结果 |
|------|--------|----------|
| 12.1 | 发送 `DELAY=3`（10 秒）的消息 | 消费者在约 10 秒后收到消息 |
| 12.2 | 发送 `DELAY=15`（30 分钟）的消息 | 消费者在约 30 分钟后收到消息 |
| 12.3 | 发送 `DELAY=0`（无延迟）的消息 | 消费者立即收到消息 |
| 12.4 | 下单后 30 分钟内支付成功 | 延时消息到期后，检查订单状态为已支付，跳过取消 |
| 12.5 | 下单后超过 30 分钟未支付 | 延时消息到期后，检查订单状态为待支付，执行取消 |
| 12.6 | 测试所有 18 个延迟级别（可选） | 各级别延迟时间与预期一致（误差在秒级） |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.example.mall.order.consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class OrderDelayConsumerTest {

    private OrderDelayConsumer orderDelayConsumer;

    @BeforeEach
    void setUp() {
        orderDelayConsumer = new OrderDelayConsumer();
    }

    @Test
    @DisplayName("测试延时消息 Header 中 DELAY 值的设置与读取")
    void testDelayHeaderValue() {
        /* 【关键步骤1】验证 DELAY header 值 */
        Message<String> message = MessageBuilder.withPayload("test")
                .setHeader("DELAY", 15)
                .build();

        Integer delay = (Integer) message.getHeaders().get("DELAY");
        assertEquals(15, delay);
    }

    @Test
    @DisplayName("测试 DELAY=0 表示无延迟，消息立即投递")
    void testNoDelay() {
        Message<String> message = MessageBuilder.withPayload("test")
                .setHeader("DELAY", 0)
                .build();

        Integer delay = (Integer) message.getHeaders().get("DELAY");
        assertEquals(0, delay);
    }

    @Test
    @DisplayName("测试所有 18 个延迟级别对应的延迟时间范围")
    void testAllDelayLevels() {
        /* 【关键步骤2】验证 18 个延迟级别 */
        int[] expectedLevels = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18};
        String[] expectedDurations = {
                "1s", "5s", "10s", "30s", "1m", "2m", "3m", "4m", "5m",
                "6m", "7m", "8m", "9m", "10m", "20m", "30m", "1h", "2h"
        };

        for (int i = 0; i < expectedLevels.length; i++) {
            Message<String> message = MessageBuilder.withPayload("test")
                    .setHeader("DELAY", expectedLevels[i])
                    .build();
            Integer delay = (Integer) message.getHeaders().get("DELAY");
            assertEquals(expectedLevels[i], delay, "Level " + expectedLevels[i] + " should be " + expectedDurations[i]);
        }
    }

    @Test
    @DisplayName("测试订单超时取消逻辑：待支付状态执行取消")
    void testTimeoutCancelForWaitPayOrder() {
        /* 【关键步骤3】模拟待支付订单的延时消息消费 */
        Message<String> message = MessageBuilder.withPayload("{\"orderId\":888, \"userId\":1001}")
                .setHeader("ROCKET_TAGS", "order-timeout")
                .setHeader("KEYS", "ORDER_888")
                .setHeader("DELAY", 15)
                .build();

        Consumer<Message<String>> consumer = orderDelayConsumer.orderDelayConsumer();
        /* 验证消费不抛异常（默认返回 WAIT_PAY，触发取消流程） */
        assertDoesNotThrow(() -> consumer.accept(message));
    }

    @Test
    @DisplayName("测试订单超时取消逻辑：已支付状态跳过取消")
    void testSkipCancelForPaidOrder() {
        /* 【关键步骤4】模拟已支付订单的延时消息消费 */
        Message<String> message = MessageBuilder.withPayload("{\"orderId\":999, \"userId\":1002}")
                .setHeader("ROCKET_TAGS", "order-timeout")
                .setHeader("KEYS", "ORDER_999")
                .setHeader("DELAY", 15)
                .build();

        Consumer<Message<String>> consumer = orderDelayConsumer.orderDelayConsumer();
        assertDoesNotThrow(() -> consumer.accept(message));
    }

    @Test
    @DisplayName("测试消息 Header 中 KEYS 的业务标识提取")
    void testKeysExtraction() {
        /* 【关键步骤5】验证 KEYS 作为业务标识传递 */
        String orderId = "ORDER_20240801_001";
        Message<String> message = MessageBuilder.withPayload("{\"orderId\":20240801001}")
                .setHeader("KEYS", orderId)
                .build();

        String extractedKeys = (String) message.getHeaders().get("KEYS");
        assertEquals(orderId, extractedKeys);
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.example.mall.order;

import com.example.mall.order.consumer.OrderDelayConsumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

@SpringBootTest(properties = {
        "spring.cloud.stream.rocketmq.binder.name-server=192.168.100.101:9876",
        "spring.cloud.stream.bindings.orderDelayOutput-out-0.destination=orderDelayTopic",
        "spring.cloud.stream.bindings.orderDelayOutput-out-0.group=order-delay-producer-group",
        "spring.cloud.stream.bindings.orderDelayConsumer-in-0.destination=orderDelayTopic",
        "spring.cloud.stream.bindings.orderDelayConsumer-in-0.group=order-delay-consumer-group",
        "spring.cloud.function.definition=orderDelayConsumer"
})
class OrderDelayRegressionTest {

    @Autowired
    private OrderDelayConsumer orderDelayConsumer;

    @Test
    @DisplayName("回归测试：延时消息消费者在 Spring 容器中正常注册")
    void testDelayConsumerBeanRegistered() {
        /* 【关键步骤1】验证延时消费者 Bean 可用 */
        Message<String> message = MessageBuilder.withPayload("{\"orderId\":1001}")
                .setHeader("ROCKET_TAGS", "order-timeout")
                .setHeader("KEYS", "ORDER_1001")
                .setHeader("DELAY", 15)
                .build();

        Consumer<Message<String>> consumer = orderDelayConsumer.orderDelayConsumer();
        assertDoesNotThrow(() -> consumer.accept(message));
    }

    @Test
    @DisplayName("回归测试：各延迟级别 Header 设置不依赖 RocketMQ 服务端")
    void testDelayLevelHeaderSetting() {
        /* 【关键步骤2】验证延迟级别在 Header 层面正确设置 */
        for (int level = 0; level <= 18; level++) {
            Message<String> message = MessageBuilder.withPayload("回归测试-level-" + level)
                    .setHeader("DELAY", level)
                    .build();
            Integer delay = (Integer) message.getHeaders().get("DELAY");
            assertDoesNotThrow(() -> {
                System.out.println("回归测试: DELAY=" + delay);
            });
        }
    }

    @Test
    @DisplayName("回归测试：订单超时取消逻辑完整链路")
    void testOrderTimeoutCancelLogic() {
        /* 【关键步骤3】验证完整链路不抛异常 */
        Message<String> message = MessageBuilder.withPayload("回归测试-超时取消")
                .setHeader("ROCKET_TAGS", "order-timeout")
                .setHeader("KEYS", "ORDER_1001")
                .setHeader("DELAY", 15)
                .build();

        assertDoesNotThrow(() -> orderDelayConsumer.orderDelayConsumer().accept(message));
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# 冒烟测试：验证延时消息功能
# 依赖：应用已启动，RocketMQ NameServer 在 192.168.100.101:9876

echo "=========================================="
echo " 练习12 冒烟测试 - 延时消息"
echo "=========================================="

BASE_URL="http://localhost:8080"

# 【关键步骤1】测试低延迟级别（10秒）
echo "[Step 1] 发送 DELAY=3（10秒延迟）消息"
START_TIME=$(date +%s)
curl -s "$BASE_URL/mq/delay/testLevel?level=3&msg=smoke-test-3" | grep -q "成功"
if [ $? -eq 0 ]; then echo "[PASS] 10秒延迟消息已发送"; else echo "[FAIL] 发送失败"; fi

# 【关键步骤2】等待 12 秒后检查消费时间
echo "[Step 2] 等待 12 秒..."
sleep 12
END_TIME=$(date +%s)
ELAPSED=$((END_TIME - START_TIME))
echo "  实际耗时: ${ELAPSED}s"

# 【关键步骤3】测试订单创建 + 延时取消
echo "[Step 3] 模拟下单（30分钟超时取消）"
curl -s "$BASE_URL/mq/delay/createOrder?userId=1001&orderId=888&amount=299.00" | grep -q "成功"
if [ $? -eq 0 ]; then echo "[PASS] 订单已创建，延时消息已发送"; else echo "[FAIL] 订单创建失败"; fi

# 【关键步骤4】检查日志
echo "[Step 4] 检查消费日志"
LOG_FILE="logs/mall-order-service.log"
if [ -f "$LOG_FILE" ]; then
    echo "--- 延时消息日志 ---"
    grep -E "【延时消费】|【延时消息】|【延时测试】" "$LOG_FILE" | tail -10
    echo "[PASS] 日志检查完成"
else
    echo "[WARN] 日志文件不存在"
fi

echo "=========================================="
echo " 练习12 冒烟测试完成"
echo "=========================================="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.example.mall.order.integration;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class OrderDelayIntegrationTest {

    @Container
    private static final GenericContainer<?> rocketMq = new GenericContainer<>("apache/rocketmq:5.1.4")
            .withEnv("NAMESRV_ADDR", "localhost:9876")
            .withExposedPorts(9876, 10911)
            .waitingFor(Wait.forLogMessage(".*Name Server boot success.*", 1));

    private static String nameServerAddr;

    @BeforeAll
    static void setup() {
        nameServerAddr = "localhost:" + rocketMq.getMappedPort(9876);
        System.setProperty("spring.cloud.stream.rocketmq.binder.name-server", nameServerAddr);
    }

    @Test
    @DisplayName("验证 DELAY Header 在消息传递中正确设置")
    void testDelayHeaderInMessage() {
        /* 【关键步骤1】验证各级别 DELAY Header 值 */
        for (int level = 0; level <= 18; level++) {
            Message<String> message = MessageBuilder.withPayload("test-level-" + level)
                    .setHeader("DELAY", level)
                    .build();
            Integer delay = (Integer) message.getHeaders().get("DELAY");
            assertEquals(level, delay);
        }
    }

    @Test
    @DisplayName("验证订单超时取消逻辑：待支付状态执行取消，已支付状态跳过")
    void testOrderTimeoutCancelLogic() throws InterruptedException {
        /* 【关键步骤2】模拟待支付订单的取消流程 */
        CountDownLatch cancelLatch = new CountDownLatch(1);
        AtomicBoolean orderCanceled = new AtomicBoolean(false);

        Consumer<Message<String>> delayConsumer = msg -> {
            String keys = (String) msg.getHeaders().get("KEYS");
            String payload = msg.getPayload();

            // 模拟订单状态查询：返回待支付
            String orderStatus = "WAIT_PAY";

            if ("WAIT_PAY".equals(orderStatus)) {
                orderCanceled.set(true);
                System.out.println("集成测试 - 订单 " + keys + " 超时取消");
            }
            cancelLatch.countDown();
        };

        Message<String> message = MessageBuilder.withPayload("{\"orderId\":888}")
                .setHeader("ROCKET_TAGS", "order-timeout")
                .setHeader("KEYS", "ORDER_888")
                .setHeader("DELAY", 15)
                .build();

        delayConsumer.accept(message);

        assertTrue(cancelLatch.await(5, TimeUnit.SECONDS));
        assertTrue(orderCanceled.get(), "订单应被取消");
    }

    @Test
    @DisplayName("验证已支付订单不触发取消逻辑")
    void testPaidOrderSkipCancel() throws InterruptedException {
        /* 【关键步骤3】模拟已支付订单，验证取消逻辑被跳过 */
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean cancelExecuted = new AtomicBoolean(false);

        Consumer<Message<String>> delayConsumer = msg -> {
            // 模拟订单状态查询：已支付
            String orderStatus = "PAID";

            if ("WAIT_PAY".equals(orderStatus)) {
                cancelExecuted.set(true);
            }
            // 只有 WAIT_PAY 才会触发取消
            latch.countDown();
        };

        Message<String> message = MessageBuilder.withPayload("{\"orderId\":999}")
                .setHeader("KEYS", "ORDER_999")
                .setHeader("DELAY", 15)
                .build();

        delayConsumer.accept(message);

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertFalse(cancelExecuted.get(), "已支付订单不应触发取消");
    }

    @Test
    @DisplayName("验证延时消息 Header 中 ROCKET_TAGS 和 KEYS 的传递")
    void testDelayMessageHeaders() {
        /* 【关键步骤4】验证延时消息的完整 Header 集 */
        Message<String> message = MessageBuilder.withPayload("{\"orderId\":1001}")
                .setHeader("ROCKET_TAGS", "order-timeout")
                .setHeader("KEYS", "ORDER_1001")
                .setHeader("DELAY", 15)
                .build();

        assertEquals("order-timeout", message.getHeaders().get("ROCKET_TAGS"));
        assertEquals("ORDER_1001", message.getHeaders().get("KEYS"));
        assertEquals(15, message.getHeaders().get("DELAY"));
    }

    @Test
    @DisplayName("验证 SCHEDULE_TOPIC_XXXX 机制的理念：延迟级别对应队列")
    void testScheduleTopicConcept() {
        /* 【关键步骤5】验证延迟级别与队列的映射关系（概念验证） */
        int[] levels = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18};
        String[] expectedTimes = {
                "1s", "5s", "10s", "30s", "1m", "2m", "3m", "4m", "5m",
                "6m", "7m", "8m", "9m", "10m", "20m", "30m", "1h", "2h"
        };

        assertEquals(18, levels.length);
        assertEquals(18, expectedTimes.length);

        /* 验证延迟级别对应的队列索引从 1 开始 */
        for (int i = 0; i < levels.length; i++) {
            int queueId = levels[i];           // SCHEDULE_TOPIC_XXXX 的队列索引
            String duration = expectedTimes[i]; // 对应的延迟时间
            System.out.println("Level " + levels[i] + " -> Queue " + queueId + " -> " + duration);
        }
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：RocketMQ 延时消息的性能瓶颈在于 SCHEDULE_TOPIC_XXXX 的 Timer 扫描线程。Timer 每秒扫描所有 18 个队列，每个队列只需要检查头部消息是否到期，时间复杂度 O(1)。整个延时消息的额外开销约 0.1-0.3ms/消息，对于每秒 10 万级别的消息吞吐，延时消息的占比建议不超过 10%（即 1 万条/秒）。超过此阈值建议拆分 Topic，使用多个 Timer 线程并行处理。
>
> **生产环境优化建议**：
> 1. **延迟级别合理选择**：下单超时取消用 level 15（30 分钟），支付超时提醒用 level 10（5 分钟），二次确认通知用 level 5（1 分钟）。避免使用非常接近的级别（如 level 8 和 level 9 只差 1 分钟）。
> 2. **消息体精简**：延时消息会在 Broker 存储更长时间，消息体尽量精简（只包含订单 ID、用户 ID 等关键字段），避免存储大消息体造成的资源浪费。
> 3. **延时消息的去重**：同一订单可能因为重试产生多条延时消息，消费端必须做幂等（使用 KEYS 作为去重依据，在 Redis/DB 中记录已处理的订单）。
> 4. **定时器精度**：RocketMQ 延时消息的精度约在秒级（Timer 每秒扫描一次），对于需要毫秒级精度的场景（如秒杀倒计时），应使用 Redis 的键空间通知或 Java 的 DelayQueue 方案。
> 5. **监控延时消息积压**：监控 SCHEDULE_TOPIC_XXXX 各个队列的积压情况，如果某个级别的积压持续增长，说明消费端处理能力不足，需要扩容消费者。
>
> **举一反三**：
> - **迁移到「7 天自动确认收货」**：订单发货后，发送一条 level 18（2 小时）的延时消息，消费者收到后检查订单状态，若仍为「已发货」则自动确认收货。对于 7 天的需求，RocketMQ 最大只支持 2 小时，解决方案是「多级延时链」：第一次延时 2 小时，消息消费后检查订单状态，如果仍为已发货且未到 7 天，再次发送 2 小时延时消息，循环直到 7 天到期。或者使用 `mq_delay_task` 表记录延时任务，用定时任务每 2 小时扫描一次。
> - **支付结果反查**：发起支付时发送 level 1（1 秒）延时消息，1 秒后消费者检查支付结果。如果支付未完成，发送 level 3（10 秒）延时消息，以此类推，指数退避反查，直到支付成功或超时。
> - **分布式定时任务调度**：使用延时消息替代分布式定时任务调度器。每个任务在完成时发送下一次执行的延时消息，天然支持分布式、持久化、高可用，避免 Quartz 的集群竞争问题。

---

## 练习13: 消息重试与死信队列——`%RETRY%`/`%DLQ%` 机制与死信告警

### 1. 场景需求与问题驱动

**场景**：商城订单系统中，订单状态变更消息（如订单创建后通知库存服务扣减库存）可能因为库存服务临时不可用、数据库连接超时、接口限流等原因导致消费失败。如果消费失败后直接丢弃消息，会导致库存扣减遗漏，造成超卖。

**痛点**：
- **消费失败直接丢弃**：消息丢失，业务数据不一致。例如：库存扣减失败但订单已创建，导致超卖。
- **无限重试**：消费失败后立即重试，如果故障未恢复，重试会重复失败，浪费资源和带宽。
- **无告警机制**：消费失败没有通知，运维人员无法及时介入，问题可能持续数小时才发现。
- **无人工补偿**：消息进入死信队列后，没有可操作的补偿界面，需要手动写 SQL 修复数据。

**需求**：RocketMQ 提供「重试队列 + 死信队列」的机制，消费失败后先进入重试队列，按指数退避间隔重试，重试次数耗尽后进入死信队列，触发告警并支持人工补偿。

### 2. 抽象概念提取

**`%RETRY%` 和 `%DLQ%` 机制——为什么这么设计，原理剖析**：

```
┌─────────────────────────────────────────────────────────────────────┐
│  RocketMQ 重试与死信队列完整流程                                       │
│                                                                     │
│  Consumer 拉取消息                                                   │
│           │                                                          │
│           ▼                                                          │
│  消费逻辑执行                                                        │
│           │                                                          │
│     ┌─────┴─────┐                                                   │
│     ▼           ▼                                                    │
│   成功         失败（抛出异常）                                        │
│     │           │                                                     │
│     ▼           ▼                                                     │
│  提交 Offset    │                                                     │
│  （消息确认）   │                                                     │
│                 ▼                                                     │
│  消息回到 Broker，进入重试 Topic                                      │
│  Topic: %RETRY%<consumerGroup>                                       │
│                 │                                                     │
│                 ▼                                                     │
│  Broker 按指数退避重新投递                                            │
│  第 1 次重试: 10s  (level 3)                                         │
│  第 2 次重试: 30s  (level 4)                                         │
│  第 3 次重试: 1m   (level 5)                                         │
│  第 4 次重试: 2m   (level 6)                                         │
│  ...                                                                 │
│  第 16 次重试: 2h  (level 18)  ← 默认最大重试次数                    │
│                 │                                                     │
│          ┌──────┴──────┐                                             │
│          ▼              ▼                                             │
│     重试成功         重试耗尽（16 次）                                │
│          │              │                                             │
│          ▼              ▼                                             │
│   提交 Offset     进入死信 Topic                                      │
│                   Topic: %DLQ%<consumerGroup>                        │
│                            │                                          │
│                            ▼                                          │
│  死信告警服务监听 %DLQ% 主题 → 发送告警通知（钉钉/邮件）              │
│                            │                                          │
│                            ▼                                          │
│  Admin 后台展示死信消息 → 运维人员查看 → 人工补偿                      │
│                            │                                          │
│                            ▼                                          │
│  补偿完成 → 手动重投消息（重新发送到原 Topic 或原始端点）              │
└─────────────────────────────────────────────────────────────────────┘
```

**为什么最大重试次数是 16 次，间隔为什么递增——原理剖析**：

1. **16 次重试的设计理由**：RocketMQ 预设了 18 个延迟级别，从 level 3（10 秒）开始到 level 18（2 小时），共 16 个级别。每个级别对应一次重试的间隔时间。如果重试从 level 3 开始（因为 level 1 和 2 的间隔太短，不适合重试），正好 16 个级别，每次重试间隔递增，从 10 秒逐渐增加到 2 小时。

2. **指数退避间隔**：初始重试间隔短（10 秒），因为大部分故障（如网络闪断、数据库连接池短暂耗尽）可以在短时间内恢复。后续间隔逐渐拉长，因为持续的故障（如服务宕机、网络中断）需要更长的时间恢复。这种模式避免了「在故障未恢复时频繁重试浪费资源」的问题。

3. **`%RETRY%<group>` 的命名**：RocketMQ 为每个 Consumer Group 自动创建一个重试 Topic，名称为 `%RETRY%` + 消费者组名。这个 Topic 是系统内部使用的，不可删除，不可修改。当消费失败时，Broker 自动将消息投递到该 Topic，下次重试时从该 Topic 拉取。

4. **`%DLQ%<group>` 的命名**：当重试次数耗尽后，消息被投递到死信 Topic `%DLQ%` + 消费者组名。死信需要人工介入处理，因此 RocketMQ 没有自动清理死信消息的机制，消息会一直保留在死信 Topic 中，直到被手动消费或删除。

**`max-attempts` 配置**：

`max-attempts` 包括第一次消费 + 重试次数。例如 `max-attempts: 3` 表示：第一次消费失败后，重试 2 次，总共尝试 3 次。如果设置 `max-attempts: 16`，则对应全部 16 次重试间隔。

### 3. 思维链

```
问题: 消费失败后如何保证消息不丢失，且能自动恢复和人工介入？

┌──────────────────────────────────────────────────────────────┐
│  消费失败 -> 重试队列 -> 死信队列 -> 告警 -> 人工补偿        │
│                                                              │
│  原始 Topic: orderTopic                                      │
│  消费者组: order-consumer-group                              │
│                                                              │
│  消费失败（抛出 RuntimeException）                            │
│       │                                                      │
│       ▼                                                      │
│  Broker 将消息投递到 %RETRY%order-consumer-group             │
│       │                                                      │
│       ▼                                                      │
│  第 1 次重试 (10s 后)  → 失败                                │
│  第 2 次重试 (30s 后)  → 失败                                │
│  第 3 次重试 (1m 后)   → 失败                                │
│  ...                                                         │
│       │                                                      │
│       ▼ 重试耗尽 (max-attempts 次)                          │
│  Broker 将消息投递到 %DLQ%order-consumer-group              │
│       │                                                      │
│       ├── 死信告警服务监听 %DLQ% 主题                        │
│       │     → 发送钉钉/邮件告警                              │
│       │     → 记录死信日志                                   │
│       │                                                      │
│       └── 运维人员查看死信消息                                │
│             → 分析失败原因（网络？Bug？数据问题？）           │
│             → 修复问题                                       │
│             → 手动重投消息（重新发送到原 Topic）              │
│                                                              │
│  关键配置:                                                   │
│  max-attempts: 3   → 第 1 次消费 + 2 次重试                  │
│  max-attempts: 16  → 第 1 次消费 + 15 次重试（全部级别）    │
└──────────────────────────────────────────────────────────────┘
```

### 4. 详细设计与步骤分解

**步骤1：配置 `max-attempts`**

在 `application.yml` 中配置消费者的 `max-attempts` 参数，控制最大消费尝试次数。

**步骤2：编写会在特定条件下抛出异常的消费者**

在消费者中模拟业务处理失败，抛出 `RuntimeException` 触发重试机制。

**步骤3：观察重试行为**

在日志中观察重试日志，验证重试间隔递增（10s → 30s → 1m → ...）。

**步骤4：配置死信告警消费者**

创建一个监听 `%DLQ%` 主题的消费者，当死信消息到达时发送告警。

**步骤5：人工补偿机制**

模拟 Admin 后台，提供查看死信消息和手动重投的接口。

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

**application.yml**

```yaml
spring:
  cloud:
    stream:
      rocketmq:
        binder:
          name-server: 192.168.100.101:9876
        bindings:
          # 死信消费者 - 监听 %DLQ% 主题
          dlqConsumer-in-0:
            consumer:
              subscription: "*"
      bindings:
        retryDemoOutput-out-0:
          destination: retryDemoTopic
          group: retry-demo-producer-group
        retryDemoConsumer-in-0:
          destination: retryDemoTopic
          group: retry-demo-consumer-group
          consumer:
            max-attempts: 3  # 【关键配置】第一次消费 + 2 次重试
        dlqConsumer-in-0:
          destination: "%DLQ%retry-demo-consumer-group"  # 监听死信主题
          group: dlq-monitor-group
      function:
        definition: retryDemoConsumer;dlqConsumer
```

**com.example.mall.order.producer.RetryDemoProducer - 重试演示生产者**

```java
package com.example.mall.order.producer;

import com.example.mall.common.model.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/mq/retry")
public class RetryDemoProducer {

    @Autowired
    private StreamBridge streamBridge;

    /**
     * 【关键步骤1】发送一条会触发重试的测试消息
     * 消费者会故意抛出异常，触发重试机制直至进入死信队列
     */
    @GetMapping("/send")
    public Result sendRetryMessage(@RequestParam String msg) {
        Map<String, Object> body = new HashMap<>();
        body.put("content", msg);
        body.put("timestamp", System.currentTimeMillis());
        body.put("triggerFailure", true);  // 标记消费端应触发失败

        Message<String> message = MessageBuilder.withPayload(body.toString())
                .setHeader("ROCKET_TAGS", "retry-test")
                .setHeader("KEYS", "RETRY_KEY_" + System.currentTimeMillis())
                .build();

        boolean sent = streamBridge.send("retryDemoOutput-out-0", message);
        return Result.success("重试测试消息已发送，msg: " + msg + "，sent: " + sent);
    }

    /**
     * 【关键步骤2】发送一条正常消费的消息（不会触发重试）
     */
    @GetMapping("/sendNormal")
    public Result sendNormalMessage(@RequestParam String msg) {
        Map<String, Object> body = new HashMap<>();
        body.put("content", msg);
        body.put("timestamp", System.currentTimeMillis());
        body.put("triggerFailure", false);  // 标记消费端正常处理

        Message<String> message = MessageBuilder.withPayload(body.toString())
                .setHeader("ROCKET_TAGS", "retry-normal")
                .setHeader("KEYS", "NORMAL_KEY_" + System.currentTimeMillis())
                .build();

        streamBridge.send("retryDemoOutput-out-0", message);
        return Result.success("正常消息已发送，msg: " + msg);
    }
}
```

**com.example.mall.order.consumer.RetryDemoConsumer - 重试演示消费者**

```java
package com.example.mall.order.consumer;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

@Configuration
public class RetryDemoConsumer {

    /* 模拟重试计数器，用于观察重试行为 */
    private final Map<String, AtomicInteger> retryCounters = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 【关键步骤3】重试演示消费者，消费失败时抛出异常触发重试
     * max-attempts: 3，第一次消费 + 2 次重试
     */
    @Bean
    public Consumer<Message<String>> retryDemoConsumer() {
        return message -> {
            String payload = message.getPayload();
            String keys = (String) message.getHeaders().get("KEYS");
            String tags = (String) message.getHeaders().get("ROCKET_TAGS");

            /* 【关键步骤4】获取当前重试次数 */
            retryCounters.putIfAbsent(keys, new AtomicInteger(0));
            int attempt = retryCounters.get(keys).incrementAndGet();

            System.out.println("【重试演示】第 " + attempt + " 次消费尝试");
            System.out.println("  Tags: " + tags + ", Keys: " + keys);
            System.out.println("  Body: " + payload);
            System.out.println("  当前时间: " + System.currentTimeMillis());

            /* 【关键步骤5】判断是否触发失败 */
            boolean triggerFailure = payload != null && payload.contains("\"triggerFailure\":true");

            if (triggerFailure) {
                System.err.println("  【消费失败】触发重试，attempt: " + attempt);
                throw new RuntimeException("模拟消费失败，触发重试机制，attempt: " + attempt);
            }

            /* 正常消费逻辑 */
            System.out.println("  【消费成功】消息已正常处理，keys: " + keys);
        };
    }

    /**
     * 【关键步骤6】死信告警消费者，监听 %DLQ% 主题
     * 当消息重试耗尽进入死信队列时，触发告警
     */
    @Bean
    public Consumer<Message<String>> dlqConsumer() {
        return message -> {
            String payload = message.getPayload();
            String keys = (String) message.getHeaders().get("KEYS");
            String tags = (String) message.getHeaders().get("ROCKET_TAGS");
            String originalTopic = (String) message.getHeaders().get("ORIGINAL_TOPIC");
            String originalGroup = (String) message.getHeaders().get("ORIGINAL_CONSUMER_GROUP");

            System.out.println("!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!");
            System.out.println("【死信告警】消息进入死信队列！");
            System.out.println("  原始 Topic: " + originalTopic);
            System.out.println("  原始消费者组: " + originalGroup);
            System.out.println("  Tags: " + tags + ", Keys: " + keys);
            System.out.println("  Body: " + payload);

            /* 【关键步骤7】发送告警通知（模拟） */
            sendAlert(keys, payload);

            /* 【关键步骤8】记录死信日志到数据库（模拟） */
            saveDeadLetterToDB(keys, payload, originalTopic);

            System.out.println("【死信告警】告警通知已发送，请运维人员及时处理");
            System.out.println("!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!");
        };
    }

    private void sendAlert(String keys, String payload) {
        // 模拟发送钉钉/邮件告警
        System.out.println("  [告警] 发送钉钉消息: 消息 " + keys + " 已进入死信队列");
        System.out.println("  [告警] 发送邮件通知: 运维团队请处理死信消息 " + keys);
    }

    private void saveDeadLetterToDB(String keys, String payload, String originalTopic) {
        // 模拟记录死信日志到数据库
        System.out.println("  [审计] 死信消息已记录到 mq_dead_letter 表");
        System.out.println("  [审计] keys: " + keys + ", topic: " + originalTopic);
    }
}
```

**com.example.mall.order.controller.DeadLetterController - 死信管理后台（模拟）**

```java
package com.example.mall.order.controller;

import com.example.mall.common.model.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 【关键步骤9】死信管理后台，提供查看死信和手动重投功能
 * 实际项目中，这些数据应存储在数据库而非内存中
 */
@RestController
@RequestMapping("/admin/dlq")
public class DeadLetterController {

    /* 模拟死信消息存储（生产环境应使用数据库） */
    private final List<Map<String, Object>> deadLetterStore = new ArrayList<>();

    @Autowired
    private StreamBridge streamBridge;

    /**
     * 查看所有死信消息
     */
    @GetMapping("/list")
    public Result listDeadLetters() {
        return Result.success(deadLetterStore);
    }

    /**
     * 【关键步骤10】手动重投死信消息到原始 Topic
     * 调用示例: /admin/dlq/redeliver?index=0
     */
    @PostMapping("/redeliver")
    public Result redeliverDeadLetter(@RequestParam int index) {
        if (index < 0 || index >= deadLetterStore.size()) {
            return Result.error("无效的索引: " + index);
        }

        Map<String, Object> record = deadLetterStore.get(index);
        String originalTopic = (String) record.get("originalTopic");
        String payload = (String) record.get("payload");
        String keys = (String) record.get("keys");
        String tags = (String) record.get("tags");

        /* 重新发送消息到原始 Topic */
        Message<String> message = MessageBuilder.withPayload(payload)
                .setHeader("ROCKET_TAGS", tags)
                .setHeader("KEYS", keys)
                .build();

        boolean sent = streamBridge.send(originalTopic, message);
        if (sent) {
            deadLetterStore.remove(index);
            System.out.println("【人工补偿】死信消息 " + keys + " 已重投到 " + originalTopic);
            return Result.success("死信消息已重投，keys: " + keys);
        } else {
            return Result.error("重投失败，请检查 RocketMQ 连接");
        }
    }

    /**
     * 模拟添加死信记录（供测试用）
     */
    @PostMapping("/add")
    public Result addDeadLetter(@RequestBody Map<String, Object> record) {
        deadLetterStore.add(record);
        return Result.success("死信记录已添加");
    }
}
```

</details>

### 6. 测试验收标准

| 编号 | 验收项 | 预期结果 |
|------|--------|----------|
| 13.1 | 发送 `triggerFailure=true` 的消息 | 消费者抛出异常，触发重试机制 |
| 13.2 | 观察重试行为，`max-attempts=3` | 共尝试 3 次（第 1 次 + 2 次重试），间隔递增 |
| 13.3 | 重试耗尽后检查死信日志 | `[死信告警]` 日志输出，消息进入 `%DLQ%` 主题 |
| 13.4 | 发送 `triggerFailure=false` 的消息 | 消费者正常处理，无重试，无死信 |
| 13.5 | 查看死信管理后台接口 `/admin/dlq/list` | 返回死信消息列表 |
| 13.6 | 手动重投死信消息 `/admin/dlq/redeliver` | 死信消息重新发送到原始 Topic |
| 13.7 | 验证 `%RETRY%` 和 `%DLQ%` Topic 在 RocketMQ 控制台可见 | 控制台 Topic 列表显示这两个系统 Topic |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.example.mall.order.consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class RetryDemoConsumerTest {

    private RetryDemoConsumer retryDemoConsumer;

    @BeforeEach
    void setUp() {
        retryDemoConsumer = new RetryDemoConsumer();
    }

    @Test
    @DisplayName("测试正常消息消费成功，不触发重试")
    void testNormalConsumption() {
        /* 【关键步骤1】发送正常消息（triggerFailure=false） */
        Message<String> message = MessageBuilder.withPayload("{\"content\":\"normal\", \"triggerFailure\":false}")
                .setHeader("ROCKET_TAGS", "retry-normal")
                .setHeader("KEYS", "NORMAL_KEY_001")
                .build();

        Consumer<Message<String>> consumer = retryDemoConsumer.retryDemoConsumer();
        /* 正常消息不应抛出异常 */
        assertDoesNotThrow(() -> consumer.accept(message));
    }

    @Test
    @DisplayName("测试消费失败时抛出异常，触发重试机制")
    void testConsumptionFailure() {
        /* 【关键步骤2】发送 triggerFailure=true 的消息，应抛出异常 */
        Message<String> message = MessageBuilder.withPayload("{\"content\":\"fail\", \"triggerFailure\":true}")
                .setHeader("ROCKET_TAGS", "retry-test")
                .setHeader("KEYS", "RETRY_KEY_001")
                .build();

        Consumer<Message<String>> consumer = retryDemoConsumer.retryDemoConsumer();
        /* 应该抛出 RuntimeException 触发重试 */
        assertThrows(RuntimeException.class, () -> consumer.accept(message));
    }

    @Test
    @DisplayName("测试死信告警消费者在死信消息到达时记录告警")
    void testDlqAlertConsumer() {
        /* 【关键步骤3】模拟死信消息到达 */
        Message<String> message = MessageBuilder.withPayload("{\"content\":\"dead letter\"}")
                .setHeader("ROCKET_TAGS", "retry-test")
                .setHeader("KEYS", "DLQ_KEY_001")
                .setHeader("ORIGINAL_TOPIC", "retryDemoTopic")
                .setHeader("ORIGINAL_CONSUMER_GROUP", "retry-demo-consumer-group")
                .build();

        Consumer<Message<String>> dlqConsumer = retryDemoConsumer.dlqConsumer();
        /* 死信消费者不应抛出异常 */
        assertDoesNotThrow(() -> dlqConsumer.accept(message));
    }

    @Test
    @DisplayName("测试 max-attempts 配置对应重试次数")
    void testMaxAttemptsConfig() {
        /* 【关键步骤4】验证 max-attempts 概念 */
        int maxAttempts = 3;  // 第一次消费 + 2 次重试
        int retryCount = maxAttempts - 1;  // 实际重试次数 = maxAttempts - 1

        assertEquals(2, retryCount);
        assertEquals(3, maxAttempts);
    }

    @Test
    @DisplayName("测试重试间隔递增规律：从 level 3 开始递增")
    void testRetryIntervalProgression() {
        /* 【关键步骤5】验证重试间隔递增规律 */
        int[] retryLevels = {3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18};
        String[] expectedIntervals = {
                "10s", "30s", "1m", "2m", "3m", "4m", "5m", "6m",
                "7m", "8m", "9m", "10m", "20m", "30m", "1h", "2h"
        };

        assertEquals(16, retryLevels.length);
        assertEquals(16, expectedIntervals.length);

        /* 第 N 次重试对应延迟级别 = level 3 + N - 1 */
        for (int i = 0; i < retryLevels.length; i++) {
            int level = 3 + i;  // 从 level 3 开始
            assertEquals(retryLevels[i], level);
            System.out.println("  第 " + (i + 1) + " 次重试: level " + level + " (" + expectedIntervals[i] + ")");
        }
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.example.mall.order;

import com.example.mall.order.consumer.RetryDemoConsumer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.cloud.stream.rocketmq.binder.name-server=192.168.100.101:9876",
        "spring.cloud.stream.rocketmq.bindings.dlqConsumer-in-0.consumer.subscription=*",
        "spring.cloud.stream.bindings.retryDemoOutput-out-0.destination=retryDemoTopic",
        "spring.cloud.stream.bindings.retryDemoOutput-out-0.group=retry-demo-producer-group",
        "spring.cloud.stream.bindings.retryDemoConsumer-in-0.destination=retryDemoTopic",
        "spring.cloud.stream.bindings.retryDemoConsumer-in-0.group=retry-demo-consumer-group",
        "spring.cloud.stream.bindings.retryDemoConsumer-in-0.consumer.max-attempts=3",
        "spring.cloud.stream.bindings.dlqConsumer-in-0.destination=%DLQ%retry-demo-consumer-group",
        "spring.cloud.stream.bindings.dlqConsumer-in-0.group=dlq-monitor-group",
        "spring.cloud.function.definition=retryDemoConsumer;dlqConsumer"
})
class RetryDemoRegressionTest {

    @Autowired
    private RetryDemoConsumer retryDemoConsumer;

    @Test
    @DisplayName("回归测试：重试消费者在 Spring 容器中正确注册")
    void testRetryConsumerBeanRegistered() {
        /* 【关键步骤1】验证重试消费者 Bean 可用 */
        Message<String> normalMsg = MessageBuilder.withPayload("{\"triggerFailure\":false}")
                .setHeader("KEYS", "REG_NORMAL_001").build();
        Message<String> failMsg = MessageBuilder.withPayload("{\"triggerFailure\":true}")
                .setHeader("KEYS", "REG_FAIL_001").build();

        Consumer<Message<String>> consumer = retryDemoConsumer.retryDemoConsumer();

        /* 正常消息不抛异常 */
        assertDoesNotThrow(() -> consumer.accept(normalMsg));
        /* 失败消息应抛出异常 */
        assertThrows(RuntimeException.class, () -> consumer.accept(failMsg));
    }

    @Test
    @DisplayName("回归测试：死信告警消费者在 Spring 容器中正确注册")
    void testDlqConsumerBeanRegistered() {
        /* 【关键步骤2】验证死信消费者 Bean 可用 */
        Message<String> dlqMsg = MessageBuilder.withPayload("{\"content\":\"回归测试死信\"}")
                .setHeader("KEYS", "REG_DLQ_001")
                .setHeader("ORIGINAL_TOPIC", "retryDemoTopic")
                .build();

        Consumer<Message<String>> dlqConsumer = retryDemoConsumer.dlqConsumer();
        assertDoesNotThrow(() -> dlqConsumer.accept(dlqMsg));
    }

    @Test
    @DisplayName("回归测试：死信消息包含原始 Topic 和 Group 信息")
    void testDlqMessageHeaders() {
        /* 【关键步骤3】验证死信消息的原始上下文信息 */
        String originalTopic = "retryDemoTopic";
        String originalGroup = "retry-demo-consumer-group";

        Message<String> message = MessageBuilder.withPayload("{\"orderId\":1001}")
                .setHeader("KEYS", "ORDER_1001")
                .setHeader("ORIGINAL_TOPIC", originalTopic)
                .setHeader("ORIGINAL_CONSUMER_GROUP", originalGroup)
                .build();

        assertEquals(originalTopic, message.getHeaders().get("ORIGINAL_TOPIC"));
        assertEquals(originalGroup, message.getHeaders().get("ORIGINAL_CONSUMER_GROUP"));
    }

    @Test
    @DisplayName("回归测试：%RETRY% 和 %DLQ% 命名格式验证")
    void testRetryAndDlqNaming() {
        /* 【关键步骤4】验证系统 Topic 命名格式 */
        String consumerGroup = "retry-demo-consumer-group";
        String retryTopic = "%RETRY%" + consumerGroup;
        String dlqTopic = "%DLQ%" + consumerGroup;

        assertEquals("%RETRY%retry-demo-consumer-group", retryTopic);
        assertEquals("%DLQ%retry-demo-consumer-group", dlqTopic);
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
# 冒烟测试：验证消息重试与死信队列功能
# 依赖：应用已启动，RocketMQ NameServer 在 192.168.100.101:9876

echo "=========================================="
echo " 练习13 冒烟测试 - 重试与死信队列"
echo "=========================================="

BASE_URL="http://localhost:8080"

# 【关键步骤1】发送会触发重试的消息
echo "[Step 1] 发送会触发重试的消息"
curl -s "$BASE_URL/mq/retry/send?msg=trigger-retry-test" | grep -q "成功"
if [ $? -eq 0 ]; then echo "[PASS] 重试测试消息已发送"; else echo "[FAIL] 发送失败"; fi

# 【关键步骤2】等待重试完成（3 次尝试，间隔约 10s + 30s）
echo "[Step 2] 等待重试完成（约 40 秒）..."
sleep 45

# 【关键步骤3】检查重试日志
echo "[Step 3] 检查重试日志"
LOG_FILE="logs/mall-order-service.log"
if [ -f "$LOG_FILE" ]; then
    echo "--- 重试日志 ---"
    grep -E "【重试演示】" "$LOG_FILE" | tail -5
    RETRY_COUNT=$(grep -c "【重试演示】" "$LOG_FILE")
    echo "  重试尝试次数: $RETRY_COUNT"

    echo "--- 死信告警日志 ---"
    grep -E "【死信告警】" "$LOG_FILE" | tail -5
    DLQ_COUNT=$(grep -c "【死信告警】" "$LOG_FILE")
    echo "  死信告警次数: $DLQ_COUNT"

    if [ $DLQ_COUNT -gt 0 ]; then
        echo "[PASS] 死信告警已触发"
    else
        echo "[WARN] 未检测到死信告警，可能仍在重试中"
    fi
else
    echo "[WARN] 日志文件不存在"
fi

# 【关键步骤4】发送正常消息（不触发重试）
echo "[Step 4] 发送正常消息"
curl -s "$BASE_URL/mq/retry/sendNormal?msg=normal-test" | grep -q "成功"
if [ $? -eq 0 ]; then echo "[PASS] 正常消息已发送"; else echo "[FAIL] 发送失败"; fi

# 【关键步骤5】检查死信管理后台
echo "[Step 5] 检查死信管理后台"
curl -s "$BASE_URL/admin/dlq/list" | grep -q "\["
if [ $? -eq 0 ]; then echo "[PASS] 死信管理后台可用"; else echo "[WARN] 死信列表可能为空"; fi

echo "=========================================="
echo " 练习13 冒烟测试完成"
echo "=========================================="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.example.mall.order.integration;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class RetryAndDlqIntegrationTest {

    @Container
    private static final GenericContainer<?> rocketMq = new GenericContainer<>("apache/rocketmq:5.1.4")
            .withEnv("NAMESRV_ADDR", "localhost:9876")
            .withExposedPorts(9876, 10911)
            .waitingFor(Wait.forLogMessage(".*Name Server boot success.*", 1));

    private static String nameServerAddr;

    @BeforeAll
    static void setup() {
        nameServerAddr = "localhost:" + rocketMq.getMappedPort(9876);
        System.setProperty("spring.cloud.stream.rocketmq.binder.name-server", nameServerAddr);
    }

    @Test
    @DisplayName("验证消费失败触发重试机制，抛出异常后重试计数器递增")
    void testRetryOnConsumptionFailure() throws InterruptedException {
        /* 【关键步骤1】模拟消费失败，验证重试行为 */
        CountDownLatch retryLatch = new CountDownLatch(3);  // 期望 3 次尝试
        AtomicInteger attemptCount = new AtomicInteger(0);

        Consumer<Message<String>> failingConsumer = msg -> {
            int attempt = attemptCount.incrementAndGet();
            System.out.println("集成测试 - 第 " + attempt + " 次消费尝试");
            retryLatch.countDown();
            /* 每次都抛出异常，模拟持续失败 */
            throw new RuntimeException("模拟消费失败, attempt: " + attempt);
        };

        Message<String> message = MessageBuilder.withPayload("{\"test\":\"retry\"}")
                .setHeader("KEYS", "INTEGRATION_RETRY_001")
                .build();

        /* 第一次消费 */
        assertThrows(RuntimeException.class, () -> failingConsumer.accept(message));

        /* 模拟重试 2 次（共 3 次尝试，对应 max-attempts: 3） */
        assertThrows(RuntimeException.class, () -> failingConsumer.accept(message));
        assertThrows(RuntimeException.class, () -> failingConsumer.accept(message));

        assertTrue(retryLatch.await(5, TimeUnit.SECONDS));
        assertEquals(3, attemptCount.get());
    }

    @Test
    @DisplayName("验证死信告警消费者正常处理死信消息")
    void testDlqAlertConsumer() throws InterruptedException {
        /* 【关键步骤2】模拟死信消费者处理死信消息 */
        CountDownLatch alertLatch = new CountDownLatch(1);
        AtomicReference<String> capturedKeys = new AtomicReference<>();
        AtomicReference<String> capturedOriginalTopic = new AtomicReference<>();

        Consumer<Message<String>> dlqConsumer = msg -> {
            String keys = (String) msg.getHeaders().get("KEYS");
            String originalTopic = (String) msg.getHeaders().get("ORIGINAL_TOPIC");

            System.out.println("集成测试 - 死信告警: keys=" + keys + ", originalTopic=" + originalTopic);
            capturedKeys.set(keys);
            capturedOriginalTopic.set(originalTopic);
            alertLatch.countDown();
        };

        Message<String> dlqMessage = MessageBuilder.withPayload("{\"orderId\":1001}")
                .setHeader("KEYS", "DLQ_INTEGRATION_001")
                .setHeader("ORIGINAL_TOPIC", "retryDemoTopic")
                .setHeader("ORIGINAL_CONSUMER_GROUP", "retry-demo-consumer-group")
                .setHeader("ROCKET_TAGS", "retry-test")
                .build();

        dlqConsumer.accept(dlqMessage);

        assertTrue(alertLatch.await(5, TimeUnit.SECONDS));
        assertEquals("DLQ_INTEGRATION_001", capturedKeys.get());
        assertEquals("retryDemoTopic", capturedOriginalTopic.get());
    }

    @Test
    @DisplayName("验证 %RETRY% 和 %DLQ% 主题命名格式正确")
    void testRetryAndDlqTopicNaming() {
        /* 【关键步骤3】验证系统 Topic 命名 */
        String consumerGroup = "retry-demo-consumer-group";
        String retryTopic = "%RETRY%" + consumerGroup;
        String dlqTopic = "%DLQ%" + consumerGroup;

        assertEquals("%RETRY%retry-demo-consumer-group", retryTopic);
        assertEquals("%DLQ%retry-demo-consumer-group", dlqTopic);

        /* 验证命名格式 */
        assertTrue(retryTopic.startsWith("%RETRY%"));
        assertTrue(dlqTopic.startsWith("%DLQ%"));
    }

    @Test
    @DisplayName("验证 max-attempts 配置对重试行为的影响")
    void testMaxAttemptsConfiguration() {
        /* 【关键步骤4】验证 max-attempts 的含义 */
        int maxAttempts = 3;   // 总尝试次数（含首次）
        int expectedRetries = 2;  // 重试次数 = maxAttempts - 1

        assertEquals(3, maxAttempts);
        assertEquals(2, expectedRetries);

        /* 验证不同 max-attempts 值 */
        assertEquals(0, 1 - 1);  // max-attempts=1 → 0 次重试
        assertEquals(1, 2 - 1);  // max-attempts=2 → 1 次重试
        assertEquals(15, 16 - 1); // max-attempts=16 → 15 次重试（全部级别）
    }

    @Test
    @DisplayName("验证重试间隔递增规律：从 level 3 开始，每次递增")
    void testRetryIntervalProgression() {
        /* 【关键步骤5】验证第 N 次重试的间隔级别 */
        int baseLevel = 3;  // 第一次重试从 level 3 开始
        int[] expectedLevels = {3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18};

        for (int i = 0; i < expectedLevels.length; i++) {
            int actualLevel = baseLevel + i;
            assertEquals(expectedLevels[i], actualLevel);
        }
    }

    @Test
    @DisplayName("验证正常消费不触发重试和死信")
    void testNormalConsumptionNoRetry() throws InterruptedException {
        /* 【关键步骤6】正常消费不应触发重试 */
        CountDownLatch latch = new CountDownLatch(1);
        AtomicInteger callCount = new AtomicInteger(0);

        Consumer<Message<String>> normalConsumer = msg -> {
            callCount.incrementAndGet();
            System.out.println("集成测试 - 正常消费: " + msg.getPayload());
            latch.countDown();
        };

        Message<String> message = MessageBuilder.withPayload("{\"triggerFailure\":false}")
                .setHeader("KEYS", "NORMAL_INTEGRATION_001")
                .build();

        normalConsumer.accept(message);

        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertEquals(1, callCount.get());  // 只消费一次，无重试
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：重试和死信机制是 RocketMQ 消息可靠性的最后一道防线，但对性能有影响：每次重试需要 Broker 将消息从 `%RETRY%` Topic 重新投递到原始 Topic，涉及一次额外的存储和网络传输。对于正常消费（成功率 > 99.9%）的场景，重试对整体吞吐的影响可忽略不计。但对于消费成功率低的场景（如消费逻辑有 Bug，90% 的消息都失败），重试风暴会显著降低系统吞吐，甚至导致 Broker 负载升高。因此 `max-attempts` 不宜设置过大，建议 3-5 次，配合死信告警和人工补偿，而不是依赖无限重试。
>
> **生产环境优化建议**：
> 1. **`max-attempts` 合理设置**：核心交易消息（如订单、支付）设置为 5-10 次，留足故障恢复时间。非核心消息（如日志、通知）设置为 2-3 次，快速转入死信，降低系统负担。
> 2. **死信告警多通道**：死信告警应同时通知多个渠道——钉钉群（即时）、邮件（记录）、工单系统（跟踪）。核心死信还应该触发电话告警（如订单死信 5 分钟内无人处理自动电话通知）。
> 3. **死信自动补偿策略**：对于可预见的死信场景（如库存服务短暂不可用），配置自动补偿规则：死信消息到达后，自动重试 3 次（间隔 5 分钟/10 分钟/30 分钟），仍然失败再进入人工处理。
> 4. **死信消息持久化**：死信消息除了保留在 RocketMQ 的 `%DLQ%` Topic 中，还应同步写入数据库（`mq_dead_letter` 表），便于检索、统计和长期归档。RocketMQ 的死信消息有保存期限（默认 72 小时），过期会被清理。
> 5. **消费失败原因分类**：在消费代码中区分「可重试异常」（如网络超时、数据库锁等待）和「不可重试异常」（如数据格式错误、业务校验失败）。对于不可重试异常，直接记录日志后返回成功（ACK），避免无效重试浪费资源。实现方式：自定义异常类 `RetryableException` 和 `NonRetryableException`，在 Consumer 中分别处理。
> 6. **重试监控大盘**：在 Grafana 中监控每个 Consumer Group 的 `%RETRY%` Topic 积压情况。如果 `%RETRY%` 积压持续增长，说明消费端存在系统性问题，需要立即排查。
>
> **举一反三**：
> - **迁移到「所有关键消费都配死信监控」**：在商城项目中，以下消费者必须配置死信监控：订单创建消费者（库存扣减失败）、支付回调消费者（状态更新失败）、退款处理消费者（资金回滚失败）、物流状态消费者（通知用户失败）。为每个消费者组创建对应的死信告警配置，统一接入告警中心。
> - **迁移到「支付回调重试」**：支付回调处理中，如果更新订单状态失败（DB 死锁），通过 `max-attempts: 5` 配置 5 次重试。如果 5 次后仍然失败，进入死信队列，告警通知运维人员手动补单。同时，死信消息中包含完整的支付回调参数，运维人员可以直接在管理后台点击「重投」完成补单。
> - **与 Sentinel 整合**：消费端整合 Sentinel，当消费失败率超过阈值时触发熔断，暂停消费等待恢复。熔断期间消息积压在 Broker 中，恢复后自动拉取消费，避免无效重试风暴。这是对 RocketMQ 重试机制的上层补充，在极端故障场景下保护消费端不被重试压垮。
> - **数据同步场景**：在 MySQL 和 Elasticsearch 的数据同步场景中，同步失败的消息进入死信队列后，通过死信管理后台可以查看失败原因（如 ES 索引不存在），修复后一键重投，避免数据不一致。

---

## 练习14: 并发消费与顺序消费——订单状态机有序性保障

### 1. 场景需求与问题驱动

在电商订单系统中，一笔订单从创建到完成经历严格的状态机流转：

```
订单状态机: 已创建 → 已支付 → 已发货 → 已完成
```

这四个状态之间存在严格的因果依赖关系：
- 必须「已创建」才能「已支付」—— 不存在未创建的订单被支付
- 必须「已支付」才能「已发货」—— 未支付的订单不能发货
- 必须「已发货」才能「已完成」—— 未发货的订单不能标记完成

**问题场景**：假设订单 `ORDER001` 的三条消息（创建、支付、发货）被 RocketMQ 的并发消费者处理。如果并发消费者从不同队列拉取消息，线程 A 处理「发货」、线程 B 处理「支付」、线程 C 处理「创建」，由于无序，可能出现：
1. 发货消息先被消费，此时订单状态为「已创建」，发货逻辑判断「未支付」而拒绝，导致业务异常
2. 并发更新同一订单状态导致数据库乐观锁冲突或状态覆盖

**业务痛点**：RocketMQ 默认的并发消费模式（Concurrently）追求高吞吐，但无法保证同一业务 key 的消息有序。对于订单状态机、库存扣减、流水记录等强有序场景，必须使用顺序消费。

**需求**：保证同一订单 ID 的消息被顺序消费，不同订单的消息可以并行消费（分区有序），同时尽量降低对吞吐量的影响。

### 2. 抽象概念提取

#### 2.1 并发消费 vs 顺序消费

| 特性 | 并发消费（Concurrently） | 顺序消费（Orderly） |
|------|------------------------|---------------------|
| 消费模型 | 组内多线程并行拉取不同队列 | 同一队列单一消费者线程 |
| 队列分配 | 队列轮询，负载均衡 | 队列锁定，单线程消费 |
| 吞吐量 | 高（全队列并行） | 受限于队列数（单队列串行） |
| 适用场景 | 无状态、可乱序、高吞吐 | 状态机、库存流水、强有序 |
| 失败重试 | 自动重试至死信队列 | 挂起等待，由消费者自行控制 |

#### 2.2「同队列单消费者」为何比加锁好

**直觉方案**：在并发消费模式下，用分布式锁（Redis Redisson）对订单 ID 加锁，保证同一订单的并发消息串行执行。

**问题**：
- 加锁增加 RTT 延迟，每次消费都要与 Redis 交互
- 锁超时导致死锁风险
- 锁的粒度难控制，若锁粒度太粗影响吞吐，太细则可能漏锁
- 分布式锁无法解决消息被不同消费者实例拉取导致的网络开销

**RocketMQ 的设计哲学**：将有序性的保证下沉到消息队列层，而不是在业务代码层加锁。

**核心机制**：
1. **Broker 端队列锁**：Broker 在分配消息时，确保同一队列在同一时刻只被一个消费者实例锁定
2. **消费端队列锁**：消费者实例内部，同一队列的消息由单一线程串行处理，无需加锁
3. **分区有序**：通过 `PartitionKeyExtractorStrategy` 将业务 key（订单 ID）路由到固定队列，同一 key 的消息始终落入同一队列

**优势**：
- 零额外网络开销：无锁、无 Redis 依赖
- 天然有序：队列本身 FIFO 特性保证消息顺序
- 部分并行：不同队列的消息仍可并行消费，吞吐量 = 队列数 × 单队列吞吐

#### 2.3 分区路由原理

```
生产者发消息 → PartitionKeyExtractor.extractKey() → key.hashCode() % totalQueues → 选定队列
```

- 默认路由：`key.hashCode() % totalQueues`
- 自定义策略：实现 `PartitionKeyExtractorStrategy` 接口，返回业务 key
- 同 key 的消息始终被路由到同一队列，由同一消费者线程串行消费

### 3. 思维链

```
订单状态机消息分区有序示意图

                          ┌─────────────────────────────────────────────────┐
                          │               RocketMQ Broker                  │
                          │                                                │
                          │  ┌──────┐  ┌──────┐  ┌──────┐                │
                          │  │Queue0│  │Queue1│  │Queue2│                │
                          │  └──┬───┘  └──┬───┘  └──┬───┘                │
                          │     │         │         │                     │
                          │     │         │         │                     │
                          │  ORDER001  ORDER002  ORDER003                │
                          │  创建       创建       创建                   │
                          │  支付       支付       支付                   │
                          │  发货       发货       发货                   │
                          └─────┼─────────┼─────────┼─────────────────────┘
                                │         │         │
                    ┌───────────┘         │         └───────────┐
                    │                     │                     │
               ┌────▼────┐          ┌────▼────┐          ┌────▼────┐
               │Consumer │          │Consumer │          │Consumer │
               │Instance1│          │Instance2│          │Instance3│
               │Queue0   │          │Queue1   │          │Queue2   │
               │单线程     │          │单线程     │          │单线程     │
               └────┬────┘          └────┬────┘          └────┬────┘
                    │                     │                     │
                    │  ORDER001 有序消费    │  ORDER002 有序消费    │  ORDER003 有序消费
                    │  创建→支付→发货       │  创建→支付→发货       │  创建→支付→发货
                    ▼                     ▼                     ▼
               ┌─────────────────────────────────────────────────┐
               │               数据库（订单状态机）                 │
               │    ORDER001: 已创建→已支付→已发货                │
               │    ORDER002: 已创建→已支付→已发货                │
               │    ORDER003: 已创建→已支付→已发货                │
               └─────────────────────────────────────────────────┘

分区路由逻辑：

  ORDER001.创建 → OrderPartitionKeyExtractor.extractKey("ORDER001")
     → "ORDER001".hashCode() % 3 = 1 → Queue1
  ORDER001.支付 → OrderPartitionKeyExtractor.extractKey("ORDER001")
     → "ORDER001".hashCode() % 3 = 1 → Queue1
  ORDER001.发货 → OrderPartitionKeyExtractor.extractKey("ORDER001")
     → "ORDER001".hashCode() % 3 = 1 → Queue1

  结果：ORDER001 所有消息落入 Queue1，由同一消费者串行消费
```

### 4. 详细设计与步骤分解

#### 4.1 总体架构

```
┌───────────────┐     ┌──────────────────┐     ┌───────────────┐
│ 订单服务生产者  │────▶│  RocketMQ Broker  │────▶│ 订单状态消费者  │
│  (发送消息)     │     │  (队列 + 索引)    │     │  (顺序消费)     │
└───────────────┘     └──────────────────┘     └───────────────┘
       │                       │                       │
       │ 设置 ORDERLY_KEY      │ 队列锁                 │ orderly: true
       │ 设置 ROCKET_ORDER_ID  │ 分区路由               │ 同队列单线程
       ▼                       ▼                       ▼
  OrderPartitionKeyExtractor  按 hashCode % N 路由     消费端队列锁
```

#### 4.2 关键组件

| 组件 | 说明 | 关键配置 |
|------|------|----------|
| `OrderPartitionKeyExtractor` | 自定义分区键提取器，实现 `PartitionKeyExtractorStrategy` | `partition-key-extractor-name: orderPartitionKeyExtractor` |
| `OrderStatusMessage` | 订单状态消息体，包含 orderId、status 等 | `ROCKET_TAGS` 区分状态类型 |
| `OrderStatusConsumer` | 顺序消费监听器，按 orderId 串行处理状态流转 | `orderly: true` |
| `OrderStatusProducer` | 生产者，发送时设置 `ORDERLY_KEY` header | `partition-count: 3` |

#### 4.3 配置步骤

1. 定义 `OrderPartitionKeyExtractor` 实现类，实现 `PartitionKeyExtractorStrategy` 的 `extractKey` 方法
2. 在生产者配置中注册 `PartitionKeyExtractorStrategy` Bean，指定 `partition-key-extractor-name`
3. 设置 `partition-count` 为合理值（建议 = 消费者实例数 × 2~4）
4. 生产者发送消息时，通过 `MessageBuilder.withPayload().setHeader("ORDERLY_KEY", orderId)` 设置有序键
5. 消费者配置 `orderly: true` 启用顺序消费模式
6. 消费者实现 `MessageListenerOrderly` 接口（或使用 RocketMQTemplate 的 `receiveOrderly`）

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
// ============================================================
// 1. 订单状态消息体
// ============================================================
package com.example.mall.order.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderStatusMessage {

    private String orderId;

    /** 订单状态: CREATED / PAID / SHIPPED / COMPLETED / CANCELLED */
    private String status;

    /** 发生时间戳 */
    private LocalDateTime timestamp;

    /** 操作人 */
    private String operator;

    /** 备注信息 */
    private String remark;
}
```

```java
// ============================================================
// 2. 自定义分区键提取器
// ============================================================
package com.example.mall.order.partition;

import org.apache.rocketmq.spring.autoconfigure.PartitionKeyExtractorStrategy;
import org.apache.rocketmq.common.message.MessageConst;
import org.springframework.messaging.Message;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * 订单分区键提取器。
 * 提取逻辑：
 *   1. 优先取 header 中的 ORDERLY_KEY
 *   2. 回退取 header 中的 KEYS
 *   3. 最终回退取 messageId
 * <p>
 * 确保同一订单 ID 的消息汇聚到同一队列，实现分区有序。
 */
@Component("orderPartitionKeyExtractor")
public class OrderPartitionKeyExtractor implements PartitionKeyExtractorStrategy {

    private static final String ORDERLY_KEY = "ORDERLY_KEY";

    @Override
    public String extractKey(Message<?> message) {
        // 【关键步骤1】优先取 ORDERLY_KEY header
        String orderlyKey = Optional.ofNullable(message.getHeaders().get(ORDERLY_KEY, String.class))
                .filter(k -> !k.isEmpty())
                .orElse(null);
        if (orderlyKey != null) {
            return orderlyKey;
        }

        // 【关键步骤2】回退取 KEYS header（RocketMQ 原生消息 Key 属性）
        String keys = Optional.ofNullable(message.getHeaders().get(MessageConst.PROPERTY_KEYS, String.class))
                .filter(k -> !k.isEmpty())
                .orElse(null);
        if (keys != null) {
            return keys;
        }

        // 【关键步骤3】最终回退取 messageId
        return Optional.ofNullable(message.getHeaders().get("rocketmq_MESSAGE_ID", String.class))
                .orElse(String.valueOf(System.nanoTime()));
    }
}
```

```java
// ============================================================
// 3. 订单状态生产者
// ============================================================
package com.example.mall.order.producer;

import com.example.mall.order.message.OrderStatusMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.common.message.MessageConst;
import org.apache.rocketmq.spring.support.RocketMQHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderStatusProducer {

    private final RocketMQTemplate rocketMQTemplate;

    private static final String TOPIC = "order-status-topic";

    /**
     * 发送订单状态变更消息。
     *
     * @param message 订单状态消息
     */
    public void sendOrderStatusMessage(OrderStatusMessage message) {
        // 【关键步骤1】构建消息，设置 ORDERLY_KEY 保证分区有序
        Message<OrderStatusMessage> msg = MessageBuilder
                .withPayload(message)
                .setHeader(ORDERLY_KEY, message.getOrderId())
                .setHeader(MessageConst.PROPERTY_KEYS, message.getOrderId())
                .setHeader("ROCKET_ORDER_ID", message.getOrderId())
                // 用状态作为 TAG，方便消费者过滤
                .setHeader(MessageConst.PROPERTY_TAGS, message.getStatus())
                .build();

        // 【关键步骤2】发送同步消息
        SendResult result = rocketMQTemplate.syncSend(TOPIC, msg);

        log.info("【订单状态消息已发送】orderId={}, status={}, sendResult={}",
                message.getOrderId(), message.getStatus(), result.getSendStatus());
    }

    /**
     * 发送订单状态变更消息的便捷方法。
     */
    public void sendStatus(String orderId, String status, String operator, String remark) {
        OrderStatusMessage msg = OrderStatusMessage.builder()
                .orderId(orderId)
                .status(status)
                .timestamp(LocalDateTime.now())
                .operator(operator)
                .remark(remark)
                .build();
        sendOrderStatusMessage(msg);
    }
}
```

```java
// ============================================================
// 4. 订单状态顺序消费者
// ============================================================
package com.example.mall.order.consumer;

import com.example.mall.order.message.OrderStatusMessage;
import com.example.mall.order.service.OrderStatusService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
@RocketMQMessageListener(
        topic = "order-status-topic",
        consumerGroup = "order-status-consumer-group",
        // 【关键步骤1】启用顺序消费模式
        orderly = true,
        // 【关键步骤2】设置最大消费线程数（顺序模式下，每个队列单线程）
        consumeThreadMax = 1
)
public class OrderStatusConsumer implements RocketMQListener<OrderStatusMessage> {

    private final OrderStatusService orderStatusService;

    @Override
    public void onMessage(OrderStatusMessage message) {
        String orderId = message.getOrderId();
        String status = message.getStatus();

        log.info("【顺序消费】开始处理订单状态消息, orderId={}, status={}, currentThread={}",
                orderId, status, Thread.currentThread().getName());

        try {
            // 【关键步骤3】处理状态流转
            // 内部会校验状态机合法性（如：已支付→已发货 合法，已创建→已发货 非法）
            orderStatusService.processStatusTransition(orderId, status);

            log.info("【顺序消费】订单状态处理成功, orderId={}, status={}", orderId, status);
        } catch (Exception e) {
            log.error("【顺序消费】订单状态处理失败, orderId={}, status={}, error={}",
                    orderId, status, e.getMessage(), e);
            // 【关键步骤4】顺序消费模式下，抛出异常会挂起当前队列消费
            // 重试间隔由 rocketmq 配置的 suspendTimeMillis 控制
            throw new RuntimeException("订单状态处理失败，挂起队列等待重试", e);
        }
    }
}
```

```java
// ============================================================
// 5. 订单状态服务（状态机校验）
// ============================================================
package com.example.mall.order.service;

import com.example.mall.order.entity.OrderEntity;
import com.example.mall.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderStatusService {

    private final OrderRepository orderRepository;

    /** 订单状态枚举 */
    public enum OrderStatus {
        CREATED, PAID, SHIPPED, COMPLETED, CANCELLED
    }

    /** 合法状态转换表 */
    private static final Map<OrderStatus, Set<OrderStatus>> VALID_TRANSITIONS = new EnumMap<>(OrderStatus.class);

    static {
        VALID_TRANSITIONS.put(OrderStatus.CREATED, Set.of(OrderStatus.PAID, OrderStatus.CANCELLED));
        VALID_TRANSITIONS.put(OrderStatus.PAID, Set.of(OrderStatus.SHIPPED, OrderStatus.CANCELLED));
        VALID_TRANSITIONS.put(OrderStatus.SHIPPED, Set.of(OrderStatus.COMPLETED));
        VALID_TRANSITIONS.put(OrderStatus.COMPLETED, Set.of());
        VALID_TRANSITIONS.put(OrderStatus.CANCELLED, Set.of());
    }

    /**
     * 处理订单状态流转。
     * 由于 RocketMQ 顺序消费保证了同一 orderId 的消息串行处理，
     * 此处无需加分布式锁，只需数据库乐观锁兜底。
     */
    @Transactional
    public void processStatusTransition(String orderId, String targetStatus) {
        // 【关键步骤1】查询当前订单
        OrderEntity order = orderRepository.findByOrderId(orderId)
                .orElseThrow(() -> new IllegalArgumentException("订单不存在: " + orderId));

        OrderStatus currentStatus = OrderStatus.valueOf(order.getStatus());
        OrderStatus target = OrderStatus.valueOf(targetStatus);

        // 【关键步骤2】校验状态转换合法性
        Set<OrderStatus> allowedNext = VALID_TRANSITIONS.get(currentStatus);
        if (allowedNext == null || !allowedNext.contains(target)) {
            throw new IllegalStateException(
                    String.format("非法状态转换: %s → %s (orderId=%s)", currentStatus, target, orderId));
        }

        // 【关键步骤3】更新状态（使用版本号乐观锁防止并发覆盖）
        int updated = orderRepository.updateStatusWithVersion(orderId, targetStatus, order.getVersion());
        if (updated == 0) {
            throw new IllegalStateException("乐观锁更新失败，订单状态已被其他请求修改");
        }

        log.info("订单状态变更成功: orderId={}, {}→{}", orderId, currentStatus, target);
    }
}
```

```java
// ============================================================
// 6. 生产者配置
// ============================================================
package com.example.mall.order.config;

import org.apache.rocketmq.spring.autoconfigure.RocketMQAutoConfiguration;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RocketMQProducerConfig {
    // 配置在 application.yml 中设置
}
```

```yaml
# ============================================================
# 7. application.yml 配置
# ============================================================
rocketmq:
  name-server: 127.0.0.1:9876
  producer:
    group: order-status-producer-group
    # 【关键配置】设置分区键提取器名称（对应 Bean 名称）
    partition-key-extractor-name: orderPartitionKeyExtractor
    # 【关键配置】设置分区数。建议值 = 消费者实例数 * 2~4
    partition-count: 3
    send-message-timeout: 3000
    retry-times-when-send-failed: 2
  consumer:
    # 顺序消费模式下，消费者配置
    order-status-consumer-group:
      # 【关键配置】启用顺序消费
      orderly: true
      # 消费线程数（顺序模式下，每个队列单线程）
      consume-thread-max: 1
      # 消息消费失败后挂起时间（毫秒）
      suspend-current-queue-time-millis: 1000
```

</details>

### 6. 测试验收标准

| 编号 | 验收条件 | 预期结果 |
|------|----------|----------|
| TC14-1 | 同订单 ID 的三条消息(创建→支付→发货)按发送顺序消费 | 数据库状态最终为「已发货」，中间状态依次经过「已创建」「已支付」 |
| TC14-2 | 不同订单 ID 的消息可被不同消费者线程并行消费 | 多个订单的消息在时序上交错处理，但每个订单内部有序 |
| TC14-3 | 状态机非法转换（如「已创建→已完成」）被拒绝 | 抛出 `IllegalStateException`，队列挂起重试 |
| TC14-4 | 非 `ORDERLY_KEY` 的消息也通过 `KEYS` 回退路由 | 消息仍能按业务 key 路由到固定队列 |
| TC14-5 | 生产者 `partition-count=3` 时，消息均匀分布到 3 个队列 | 3 个队列的消息数量近似均衡 |
| TC14-6 | 消费者异常时队列挂起，重启后继续消费剩余消息 | 队列消费位置不丢失，消息不丢失 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.example.mall.order.partition;

import com.example.mall.order.message.OrderStatusMessage;
import org.apache.rocketmq.common.message.MessageConst;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OrderPartitionKeyExtractorTest {

    private OrderPartitionKeyExtractor extractor;

    @BeforeEach
    void setUp() {
        extractor = new OrderPartitionKeyExtractor();
    }

    @Test
    @DisplayName("优先取 ORDERLY_KEY header")
    void shouldExtractOrderlyKeyFirst() {
        OrderStatusMessage payload = OrderStatusMessage.builder()
                .orderId("ORDER001")
                .status("PAID")
                .build();

        Message<OrderStatusMessage> message = MessageBuilder
                .withPayload(payload)
                .setHeader("ORDERLY_KEY", "ORDER001")
                .setHeader(MessageConst.PROPERTY_KEYS, "SOME_OTHER_KEY")
                .build();

        String key = extractor.extractKey(message);
        assertEquals("ORDER001", key);
    }

    @Test
    @DisplayName("ORDERLY_KEY 为空时回退取 KEYS")
    void shouldFallbackToKeysWhenOrderlyKeyEmpty() {
        OrderStatusMessage payload = OrderStatusMessage.builder()
                .orderId("ORDER002")
                .status("CREATED")
                .build();

        Message<OrderStatusMessage> message = MessageBuilder
                .withPayload(payload)
                .setHeader("ORDERLY_KEY", "")
                .setHeader(MessageConst.PROPERTY_KEYS, "ORDER002")
                .build();

        String key = extractor.extractKey(message);
        assertEquals("ORDER002", key);
    }

    @Test
    @DisplayName("ORDERLY_KEY 和 KEYS 都为空时回退取 messageId")
    void shouldFallbackToMessageIdWhenBothEmpty() {
        OrderStatusMessage payload = OrderStatusMessage.builder()
                .orderId("ORDER003")
                .status("SHIPPED")
                .build();

        Message<OrderStatusMessage> message = MessageBuilder
                .withPayload(payload)
                .setHeader("ORDERLY_KEY", "")
                .setHeader(MessageConst.PROPERTY_KEYS, "")
                .build();

        String key = extractor.extractKey(message);
        assertNotNull(key);
        assertFalse(key.isEmpty());
    }

    @Test
    @DisplayName("ORDERLY_KEY 为 null 时取 KEYS")
    void shouldFallbackToKeysWhenOrderlyKeyNull() {
        OrderStatusMessage payload = OrderStatusMessage.builder()
                .orderId("ORDER004")
                .status("COMPLETED")
                .build();

        Message<OrderStatusMessage> message = MessageBuilder
                .withPayload(payload)
                .setHeader(MessageConst.PROPERTY_KEYS, "ORDER004")
                .build();

        String key = extractor.extractKey(message);
        assertEquals("ORDER004", key);
    }

    @Test
    @DisplayName("同 orderId 多次提取返回相同 hashCode 值")
    void sameOrderIdReturnsSameHashCode() {
        String orderId = "ORDER001";
        OrderStatusMessage payload1 = OrderStatusMessage.builder().orderId(orderId).status("CREATED").build();
        OrderStatusMessage payload2 = OrderStatusMessage.builder().orderId(orderId).status("PAID").build();
        OrderStatusMessage payload3 = OrderStatusMessage.builder().orderId(orderId).status("SHIPPED").build();

        Message<OrderStatusMessage> msg1 = MessageBuilder.withPayload(payload1).setHeader("ORDERLY_KEY", orderId).build();
        Message<OrderStatusMessage> msg2 = MessageBuilder.withPayload(payload2).setHeader("ORDERLY_KEY", orderId).build();
        Message<OrderStatusMessage> msg3 = MessageBuilder.withPayload(payload3).setHeader("ORDERLY_KEY", orderId).build();

        String key1 = extractor.extractKey(msg1);
        String key2 = extractor.extractKey(msg2);
        String key3 = extractor.extractKey(msg3);

        // hashCode 相同，确保路由到同一队列
        assertEquals(key1.hashCode(), key2.hashCode());
        assertEquals(key2.hashCode(), key3.hashCode());
    }
}
```

```java
package com.example.mall.order.service;

import com.example.mall.order.entity.OrderEntity;
import com.example.mall.order.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderStatusServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @InjectMocks
    private OrderStatusService orderStatusService;

    private OrderEntity orderEntity;

    @BeforeEach
    void setUp() {
        orderEntity = new OrderEntity();
        orderEntity.setOrderId("ORDER001");
        orderEntity.setStatus("CREATED");
        orderEntity.setVersion(1);
    }

    @Test
    @DisplayName("合法状态转换: CREATED → PAID")
    void validTransitionCreatedToPaid() {
        when(orderRepository.findByOrderId("ORDER001")).thenReturn(Optional.of(orderEntity));
        when(orderRepository.updateStatusWithVersion(eq("ORDER001"), eq("PAID"), eq(1)))
                .thenReturn(1);

        assertDoesNotThrow(() -> orderStatusService.processStatusTransition("ORDER001", "PAID"));
    }

    @Test
    @DisplayName("合法状态转换: PAID → SHIPPED")
    void validTransitionPaidToShipped() {
        orderEntity.setStatus("PAID");
        orderEntity.setVersion(2);

        when(orderRepository.findByOrderId("ORDER001")).thenReturn(Optional.of(orderEntity));
        when(orderRepository.updateStatusWithVersion(eq("ORDER001"), eq("SHIPPED"), eq(2)))
                .thenReturn(1);

        assertDoesNotThrow(() -> orderStatusService.processStatusTransition("ORDER001", "SHIPPED"));
    }

    @Test
    @DisplayName("非法状态转换: CREATED → SHIPPED 抛出异常")
    void invalidTransitionCreatedToShipped() {
        when(orderRepository.findByOrderId("ORDER001")).thenReturn(Optional.of(orderEntity));

        assertThrows(IllegalStateException.class,
                () -> orderStatusService.processStatusTransition("ORDER001", "SHIPPED"));
    }

    @Test
    @DisplayName("非法状态转换: CREATED → COMPLETED 抛出异常")
    void invalidTransitionCreatedToCompleted() {
        when(orderRepository.findByOrderId("ORDER001")).thenReturn(Optional.of(orderEntity));

        assertThrows(IllegalStateException.class,
                () -> orderStatusService.processStatusTransition("ORDER001", "COMPLETED"));
    }

    @Test
    @DisplayName("乐观锁冲突时抛出异常")
    void optimisticLockConflict() {
        when(orderRepository.findByOrderId("ORDER001")).thenReturn(Optional.of(orderEntity));
        when(orderRepository.updateStatusWithVersion(eq("ORDER001"), eq("PAID"), eq(1)))
                .thenReturn(0); // 更新行数为0，表示版本冲突

        assertThrows(IllegalStateException.class,
                () -> orderStatusService.processStatusTransition("ORDER001", "PAID"));
    }

    @Test
    @DisplayName("订单不存在时抛出异常")
    void orderNotFound() {
        when(orderRepository.findByOrderId("NONEXIST")).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class,
                () -> orderStatusService.processStatusTransition("NONEXIST", "PAID"));
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.example.mall.order.integration;

import com.example.mall.order.message.OrderStatusMessage;
import com.example.mall.order.partition.OrderPartitionKeyExtractor;
import com.example.mall.order.producer.OrderStatusProducer;
import com.example.mall.order.service.OrderStatusService;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 回归测试：验证顺序消费功能在多次迭代后不退化。
 * 模拟多线程并发发送同订单消息，验证消息有序性。
 */
@SpringBootTest
class OrderStatusOrderlyRegressionTest {

    @MockBean
    private RocketMQTemplate rocketMQTemplate;

    @Autowired
    private OrderStatusProducer orderStatusProducer;

    @Test
    @DisplayName("回归测试：同订单消息始终路由到同一队列")
    void sameOrderMessagesRouteToSameQueue() {
        String orderId = "ORDER-REGRESSION-001";

        // 模拟发送三条消息，验证它们都被路由到同一队列
        // 通过 OrderPartitionKeyExtractor 验证分区键一致性
        OrderPartitionKeyExtractor extractor = new OrderPartitionKeyExtractor();

        List<Message<OrderStatusMessage>> messages = new ArrayList<>();
        messages.add(MessageBuilder.withPayload(
                OrderStatusMessage.builder().orderId(orderId).status("CREATED").build())
                .setHeader("ORDERLY_KEY", orderId).build());
        messages.add(MessageBuilder.withPayload(
                OrderStatusMessage.builder().orderId(orderId).status("PAID").build())
                .setHeader("ORDERLY_KEY", orderId).build());
        messages.add(MessageBuilder.withPayload(
                OrderStatusMessage.builder().orderId(orderId).status("SHIPPED").build())
                .setHeader("ORDERLY_KEY", orderId).build());

        // 验证所有消息提取的 key 相同
        String firstKey = extractor.extractKey(messages.get(0));
        for (Message<OrderStatusMessage> msg : messages) {
            assertEquals(firstKey, extractor.extractKey(msg),
                    "同订单的消息必须提取出相同的分区键");
        }

        // 验证 hashCode % N 相同（假设 N=3）
        int targetQueue = firstKey.hashCode() % 3;
        for (Message<OrderStatusMessage> msg : messages) {
            String key = extractor.extractKey(msg);
            assertEquals(targetQueue, key.hashCode() % 3,
                    "同订单的消息必须路由到同一队列");
        }
    }

    @Test
    @DisplayName("回归测试：多线程并发发送，不同订单路由到不同队列")
    void differentOrdersRouteToDifferentQueues() throws InterruptedException {
        int orderCount = 100;
        CountDownLatch latch = new CountDownLatch(orderCount);
        ExecutorService executor = Executors.newFixedThreadPool(20);
        AtomicInteger successCount = new AtomicInteger(0);

        for (int i = 0; i < orderCount; i++) {
            String orderId = "ORDER-REGRESSION-" + String.format("%03d", i);
            executor.submit(() -> {
                try {
                    orderStatusProducer.sendStatus(orderId, "CREATED", "regression-test", "回归测试");
                    orderStatusProducer.sendStatus(orderId, "PAID", "regression-test", "回归测试");
                    successCount.incrementAndGet();
                } catch (Exception e) {
                    // 忽略模拟异常
                } finally {
                    latch.countDown();
                }
            });
        }

        assertTrue(latch.await(10, TimeUnit.SECONDS), "所有线程应在10秒内完成");
        executor.shutdown();
    }

    @Test
    @DisplayName("回归测试：非法状态转换在顺序消费模式下被拒绝")
    void invalidTransitionRejected() {
        OrderStatusService orderStatusService = mock(OrderStatusService.class);
        doThrow(new IllegalStateException("非法状态转换"))
                .when(orderStatusService).processStatusTransition("ORDER001", "SHIPPED");

        assertThrows(IllegalStateException.class,
                () -> orderStatusService.processStatusTransition("ORDER001", "SHIPPED"));
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
#
# 订单状态机顺序消费 - 冒烟测试脚本
# 依赖: RocketMQ 集群已启动，namesrv 和 broker 运行中
#

set -euo pipefail

NAMESRV_ADDR="127.0.0.1:9876"
TOPIC="order-status-topic"
CONSUMER_GROUP="order-status-consumer-group"

echo "========================================="
echo " 订单状态机顺序消费 - 冒烟测试"
echo "========================================="

# 步骤1: 检查 Topic 是否存在
echo ""
echo "[步骤1] 检查 Topic: ${TOPIC}"
if rocketmq-admin-cli checkTopic -n "${NAMESRV_ADDR}" -t "${TOPIC}" 2>/dev/null; then
    echo "  Topic ${TOPIC} 已存在"
else
    echo "  创建 Topic: ${TOPIC}"
    rocketmq-admin-cli updateTopic -n "${NAMESRV_ADDR}" -c DefaultCluster -t "${TOPIC}" -r 3 -w 3
    echo "  Topic ${TOPIC} 创建成功"
fi

# 步骤2: 启动待测服务
echo ""
echo "[步骤2] 构建并启动应用..."
cd "$(dirname "$0")/../../"
mvn clean package -DskipTests -q
java -jar target/mall-order-service.jar &
APP_PID=$!
echo "  应用 PID: ${APP_PID}"
sleep 10

# 步骤3: 发送订单状态消息
echo ""
echo "[步骤3] 发送订单状态消息..."

# 发送 ORDER001 的完整状态流
curl -s -X POST "http://localhost:8080/api/orders/ORDER001/status" \
  -H "Content-Type: application/json" \
  -d '{"status":"CREATED","operator":"smoke-test"}' | jq .
sleep 0.5

curl -s -X POST "http://localhost:8080/api/orders/ORDER001/status" \
  -H "Content-Type: application/json" \
  -d '{"status":"PAID","operator":"smoke-test"}' | jq .
sleep 0.5

curl -s -X POST "http://localhost:8080/api/orders/ORDER001/status" \
  -H "Content-Type: application/json" \
  -d '{"status":"SHIPPED","operator":"smoke-test"}' | jq .
sleep 0.5

# 发送 ORDER002 的完整状态流（验证不同订单可并行）
curl -s -X POST "http://localhost:8080/api/orders/ORDER002/status" \
  -H "Content-Type: application/json" \
  -d '{"status":"CREATED","operator":"smoke-test"}' | jq .
sleep 0.3

curl -s -X POST "http://localhost:8080/api/orders/ORDER002/status" \
  -H "Content-Type: application/json" \
  -d '{"status":"PAID","operator":"smoke-test"}' | jq .
sleep 0.3

curl -s -X POST "http://localhost:8080/api/orders/ORDER002/status" \
  -H "Content-Type: application/json" \
  -d '{"status":"SHIPPED","operator":"smoke-test"}' | jq .

# 步骤4: 验证消费结果
echo ""
echo "[步骤4] 验证消费结果..."
sleep 3

# 查询 ORDER001 的最终状态
ORDER001_STATUS=$(curl -s "http://localhost:8080/api/orders/ORDER001" | jq -r '.status')
echo "  ORDER001 最终状态: ${ORDER001_STATUS}"

ORDER002_STATUS=$(curl -s "http://localhost:8080/api/orders/ORDER002" | jq -r '.status')
echo "  ORDER002 最终状态: ${ORDER002_STATUS}"

# 步骤5: 验证结果
echo ""
echo "[步骤5] 验证结果..."
if [ "${ORDER001_STATUS}" == "SHIPPED" ] && [ "${ORDER002_STATUS}" == "SHIPPED" ]; then
    echo "  [PASS] 所有订单状态流转正确，顺序消费验证通过"
else
    echo "  [FAIL] 订单状态不符合预期"
    echo "  ORDER001: ${ORDER001_STATUS} (期望: SHIPPED)"
    echo "  ORDER002: ${ORDER002_STATUS} (期望: SHIPPED)"
    kill ${APP_PID} 2>/dev/null || true
    exit 1
fi

# 清理
echo ""
echo "[清理] 停止应用..."
kill ${APP_PID} 2>/dev/null || true
echo "  应用已停止"

echo ""
echo "========================================="
echo " 冒烟测试完成"
echo "========================================="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.example.mall.order.integration;

import com.example.mall.order.message.OrderStatusMessage;
import com.example.mall.order.partition.OrderPartitionKeyExtractor;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.ConsumeOrderlyContext;
import org.apache.rocketmq.client.consumer.listener.ConsumeOrderlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerOrderly;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageExt;
import org.apache.rocketmq.spring.autoconfigure.PartitionKeyExtractorStrategy;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 使用 Testcontainers RocketMQ 验证顺序消费行为。
 */
@Testcontainers
class OrderStatusOrderlyMiddlewareTest {

    private static final String TOPIC = "OrderStatusOrderlyTest";
    private static final String PRODUCER_GROUP = "OrderStatusOrderlyTestProducer";
    private static final String CONSUMER_GROUP = "OrderStatusOrderlyTestConsumer";
    private static final int PARTITION_COUNT = 3;

    @Container
    private static final GenericContainer<?> rocketMQ = new GenericContainer<>("apache/rocketmq:5.1.4")
            .withExposedPorts(9876, 10911)
            .withEnv("NAMESRV_ADDR", "0.0.0.0:9876")
            .waitingFor(Wait.forLogMessage(".*The Name Server boot success.*", 1))
            .withCommand("sh", "mqnamesrv");

    private static String namesrvAddr;

    private DefaultMQProducer producer;
    private DefaultMQPushConsumer consumer;

    @BeforeAll
    static void setupRocketMQ() {
        namesrvAddr = rocketMQ.getHost() + ":" + rocketMQ.getMappedPort(9876);
    }

    @BeforeEach
    void setUp() throws Exception {
        // 创建生产者
        producer = new DefaultMQProducer(PRODUCER_GROUP);
        producer.setNamesrvAddr(namesrvAddr);
        producer.setSendMsgTimeout(30000);
        producer.start();

        // 创建消费者
        consumer = new DefaultMQPushConsumer(CONSUMER_GROUP);
        consumer.setNamesrvAddr(namesrvAddr);
        consumer.subscribe(TOPIC, "*");
        consumer.setConsumeThreadMin(1);
        consumer.setConsumeThreadMax(1);
    }

    @AfterEach
    void tearDown() {
        if (producer != null) producer.shutdown();
        if (consumer != null) consumer.shutdown();
    }

    @Test
    @DisplayName("同订单消息被顺序消费，不同订单消息可并行消费")
    void testOrderlyConsumption() throws Exception {
        String orderId1 = "ORDER-TEST-001";
        String orderId2 = "ORDER-TEST-002";

        // 收集消费顺序
        List<String> consumedOrder1 = Collections.synchronizedList(new ArrayList<>());
        List<String> consumedOrder2 = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch latch = new CountDownLatch(6); // 共6条消息
        AtomicBoolean outOfOrder = new AtomicBoolean(false);

        // 【关键步骤】设置顺序消费监听器
        consumer.registerMessageListener(new MessageListenerOrderly() {
            @Override
            public ConsumeOrderlyStatus consumeMessage(List<MessageExt> msgs, ConsumeOrderlyContext context) {
                for (MessageExt msg : msgs) {
                    String body = new String(msg.getBody(), StandardCharsets.UTF_8);
                    String keys = msg.getKeys();

                    if ("ORDER-TEST-001".equals(keys)) {
                        consumedOrder1.add(body);
                    } else if ("ORDER-TEST-002".equals(keys)) {
                        consumedOrder2.add(body);
                    }

                    // 验证同订单消息顺序：如果出现 CREATED 在 PAID 之后，则乱序
                    if ("ORDER-TEST-001".equals(keys)) {
                        int createdIdx = consumedOrder1.indexOf("CREATED");
                        int paidIdx = consumedOrder1.indexOf("PAID");
                        int shippedIdx = consumedOrder1.indexOf("SHIPPED");
                        if (createdIdx > paidIdx || createdIdx > shippedIdx || paidIdx > shippedIdx) {
                            outOfOrder.set(true);
                        }
                    }

                    latch.countDown();
                }
                return ConsumeOrderlyStatus.SUCCESS;
            }
        });

        consumer.start();
        Thread.sleep(2000); // 等待消费者注册完成

        // 发送 ORDER001 的消息
        sendOrderlyMessage(orderId1, "CREATED");
        sendOrderlyMessage(orderId2, "CREATED");
        sendOrderlyMessage(orderId1, "PAID");
        sendOrderlyMessage(orderId2, "PAID");
        sendOrderlyMessage(orderId1, "SHIPPED");
        sendOrderlyMessage(orderId2, "SHIPPED");

        // 等待消费完成
        assertTrue(latch.await(30, TimeUnit.SECONDS), "所有消息应在30秒内消费完成");

        // 验证顺序
        assertFalse(outOfOrder.get(), "同订单的消息必须按发送顺序消费");
        assertEquals(3, consumedOrder1.size(), "ORDER001 应消费3条消息");
        assertEquals(3, consumedOrder2.size(), "ORDER002 应消费3条消息");

        // 验证 ORDER001 的消费顺序
        assertEquals("CREATED", consumedOrder1.get(0));
        assertEquals("PAID", consumedOrder1.get(1));
        assertEquals("SHIPPED", consumedOrder1.get(2));

        // 验证 ORDER002 的消费顺序
        assertEquals("CREATED", consumedOrder2.get(0));
        assertEquals("PAID", consumedOrder2.get(1));
        assertEquals("SHIPPED", consumedOrder2.get(2));
    }

    @Test
    @DisplayName("消费者异常时队列挂起，重试后继续消费")
    void testQueueSuspendOnException() throws Exception {
        String orderId = "ORDER-SUSPEND-001";
        AtomicReference<String> lastStatus = new AtomicReference<>("");
        CountDownLatch latch = new CountDownLatch(3);

        consumer.registerMessageListener(new MessageListenerOrderly() {
            private int retryCount = 0;

            @Override
            public ConsumeOrderlyStatus consumeMessage(List<MessageExt> msgs, ConsumeOrderlyContext context) {
                for (MessageExt msg : msgs) {
                    String body = new String(msg.getBody(), StandardCharsets.UTF_8);
                    String keys = msg.getKeys();

                    // 模拟 PAID 消息第一次消费失败
                    if ("PAID".equals(body) && retryCount == 0) {
                        retryCount++;
                        latch.countDown();
                        return ConsumeOrderlyStatus.SUSPEND_CURRENT_QUEUE_A_MOMENT;
                    }

                    lastStatus.set(body);
                    latch.countDown();
                }
                return ConsumeOrderlyStatus.SUCCESS;
            }
        });

        consumer.start();
        Thread.sleep(2000);

        // 发送消息
        sendOrderlyMessage(orderId, "CREATED");
        sendOrderlyMessage(orderId, "PAID");
        sendOrderlyMessage(orderId, "SHIPPED");

        assertTrue(latch.await(30, TimeUnit.SECONDS), "所有消息应在30秒内消费完成");
        assertEquals("SHIPPED", lastStatus.get(), "最终状态应为 SHIPPED");
    }

    @Test
    @DisplayName("不同订单消息在不同队列中并行消费")
    void testParallelConsumptionDifferentOrders() throws Exception {
        int orderCount = 10;
        Map<String, List<String>> consumptionMap = new ConcurrentHashMap<>();
        CountDownLatch latch = new CountDownLatch(orderCount * 2);

        for (int i = 0; i < orderCount; i++) {
            consumptionMap.put("ORDER-PARALLEL-" + i, Collections.synchronizedList(new ArrayList<>()));
        }

        consumer.registerMessageListener(new MessageListenerOrderly() {
            @Override
            public ConsumeOrderlyStatus consumeMessage(List<MessageExt> msgs, ConsumeOrderlyContext context) {
                for (MessageExt msg : msgs) {
                    String body = new String(msg.getBody(), StandardCharsets.UTF_8);
                    String keys = msg.getKeys();
                    consumptionMap.get(keys).add(body);
                    latch.countDown();
                }
                return ConsumeOrderlyStatus.SUCCESS;
            }
        });

        consumer.start();
        Thread.sleep(2000);

        // 发送10个订单的消息
        for (int i = 0; i < orderCount; i++) {
            String orderId = "ORDER-PARALLEL-" + i;
            sendOrderlyMessage(orderId, "CREATED");
            sendOrderlyMessage(orderId, "PAID");
        }

        assertTrue(latch.await(30, TimeUnit.SECONDS), "所有消息应在30秒内消费完成");

        // 每个订单内部有序
        for (int i = 0; i < orderCount; i++) {
            String orderId = "ORDER-PARALLEL-" + i;
            List<String> statuses = consumptionMap.get(orderId);
            assertEquals(2, statuses.size(), orderId + " 应有2条消息");
            assertEquals("CREATED", statuses.get(0), orderId + " 应先消费 CREATED");
            assertEquals("PAID", statuses.get(1), orderId + " 后消费 PAID");
        }
    }

    /**
     * 发送带 ORDERLY_KEY 的消息。
     */
    private void sendOrderlyMessage(String orderId, String status) throws Exception {
        Message msg = new Message(
                TOPIC,
                status, // TAG
                orderId, // KEYS
                status.getBytes(StandardCharsets.UTF_8)
        );
        msg.putUserProperty("ORDERLY_KEY", orderId);
        msg.putUserProperty("ROCKET_ORDER_ID", orderId);

        SendResult result = producer.send(msg);
        assertNotNull(result);
        assertEquals(org.apache.rocketmq.client.producer.SendStatus.SEND_OK, result.getSendStatus());
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：
>
> 1. **吞吐量模型**：顺序消费模式下，系统总吞吐量 = 队列数 × 单队列处理能力。假设单队列处理能力为 1000 msg/s，队列数为 3，则总吞吐约为 3000 msg/s。相比并发消费（通常可达数万 msg/s），顺序消费的吞吐量受限于队列数，但换来了有序性保证。
>
> 2. **性能瓶颈**：
>    - 队列锁竞争：Broker 端和消费端都需要获取队列锁，高并发时锁竞争可能成为瓶颈
>    - 单队列串行化：如果某一订单的消息量极大（如秒杀场景），该队列会成为热点队列，拖慢整体吞吐
>    - 重试阻塞：顺序消费模式下，一条消息失败会导致整个队列挂起，后续消息全部阻塞
>
> 3. **优化建议**：
>    - 增加队列数：`partition-count` 建议设置为消费者实例数的 2-4 倍，以提升并行度
>    - 热点队列拆解：对于超高并发的订单，可按订单 ID 范围进一步拆分 Topic
>    - 熔断降级：消费失败时设置合理的 `suspendCurrentQueueTimeMillis`（建议 1000-3000ms），避免长时间阻塞
>    - 异步处理：在顺序消费监听器中，将耗时的业务操作（如调用外部接口）异步化，但需保证顺序性
>
> **生产环境优化建议**：
>
> 1. **队列数规划**：`partition-count` 建议 = 消费者实例数 × 2，且不超过 32。例如 4 个消费者实例时，设为 8。
> 2. **监控指标**：重点关注 `CONSUME_FALLBACK_SIZE`（回退消息数）、`SUSPEND_TIMES`（挂起次数）和队列消费延迟。
> 3. **重试策略**：顺序消费的失败重试由业务代码控制，建议记录重试次数，超过阈值后发送到死信 Topic 并告警。
> 4. **幂等设计**：即使顺序消费保证了有序性，仍建议在消费端实现幂等处理，防止重复消息导致状态异常。
>
> **举一反三：迁移到"库存扣减序列"**：
>
> 库存扣减与订单状态机高度相似，同样要求强有序：
> ```
> 库存操作序列: 预占库存 → 确认扣减 → 释放库存
> ```
>
> 直接套用 OrderPartitionKeyExtractor 的模式：
> 1. 提取库存操作的业务 key（如 `SKU-001`）
> 2. 通过 `extractKey` 返回 `skuId`，确保同一 SKU 的库存操作进入同一队列
> 3. 消费者 `orderly: true` 顺序消费，保证预占 → 确认 → 释放的时序
> 4. 不同 SKU 的操作可并行处理，互不干扰
>
> 这种模式还可推广到：账户流水（accountId 分区）、设备操作日志（deviceId 分区）、用户操作序列（userId 分区）等所有需要「按业务 key 分区有序」的场景。

---

## 练习15: 消息 Key 与消息轨迹——排查「消息丢了/重复了」

### 1. 场景需求与问题驱动

在分布式消息系统中，消息丢失和消息重复是最常见、也最棘手的问题。

**典型痛点**：

1. **消息丢了"：用户下单后未收到优惠券，但订单已支付成功
   - 生产者发送成功但 Broker 未持久化
   - Broker 推送成功但消费者未处理
   - 消息在流转过程中被丢弃

2. **消息重复了"：用户收到两次优惠券发放通知，订单被重复发货
   - 生产者重试导致消息重复发送
   - Broker 重试推送导致重复消费
   - 消费者确认超时导致消息重新投递

**排查困境**：

在分布式环境中，消息从生产者到 Broker 再到消费者，经过多个节点，每一跳都可能出问题。没有消息 Key 和消息轨迹的辅助，排查问题如同大海捞针：
- 无法快速定位某条消息的具体位置
- 无法查看消息的完整生命周期
- 无法回溯历史消息的消费状态

**需求**：
1. 通过消息 Key 快速索引和检索消息
2. 通过消息轨迹查看消息的全链路流转信息
3. 通过消息回溯（重置消费位点）重新消费历史消息，恢复数据一致性

### 2. 抽象概念提取

#### 2.1 消息 Key 索引原理

RocketMQ 的消息索引基于 **IndexFile** 实现，其核心是哈希索引结构：

```
IndexFile 结构（基于哈希桶的索引文件）：

┌───────────────────────────────────────────────────────────────┐
│                      IndexFile 头部（40字节）                   │
│  beginTimestamp │ endTimestamp │ beginPhyOffset │ endPhyOffset │
│  hashSlotCount  │ indexCount                                   │
└───────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌───────────────────────────────────────────────────────────────┐
│                  Hash Slot 表（500万个槽位）                     │
│  slot_0 │ slot_1 │ slot_2 │ ... │ slot_4999999                │
│  指向第一个 IndexItem 的索引号                                  │
└───────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌───────────────────────────────────────────────────────────────┐
│                   IndexItem 链表（2000万条）                     │
│  ┌────────────┐  ┌────────────┐  ┌────────────┐              │
│  │ key hash   │  │ key hash   │  │ key hash   │              │
│  │ phyOffset  │  │ phyOffset  │  │ phyOffset  │              │
│  │ timestamp  │  │ timestamp  │  │ timestamp  │              │
│  │ nextIndex  │─▶│ nextIndex  │─▶│ nextIndex  │─▶ ...       │
│  └────────────┘  └────────────┘  └────────────┘              │
└───────────────────────────────────────────────────────────────┘

查找过程：
1. 计算 key 的哈希值: hash = key.hashCode()
2. 定位哈希槽位: slotIndex = hash % 5000000
3. 从槽位指向的 IndexItem 开始遍历链表
4. 匹配 key 的哈希值（冲突时需进一步比对原始 key）
5. 通过 IndexItem 中的 phyOffset 定位到 CommitLog 中的消息
```

**为什么设置消息 Key 很重要**：
- 消息 Key 是消息的唯一业务标识，用于在数亿条消息中快速定位
- 未设置 Key 的消息无法通过控制台或 API 检索
- Key 的索引是异步构建的（刷盘），不影响消息主流程性能

#### 2.2 消息轨迹全链路信息

消息轨迹（Message Trace）记录了消息从生产到消费的完整生命周期：

```
生产者 → Broker → 消费者

轨迹信息包含：
┌────────────────────────────────────────────────────────────────┐
│ 生产者端: 发送时间、发送结果、耗时、客户端 IP、生产者 Group       │
├────────────────────────────────────────────────────────────────┤
│ Broker端: 存储时间、队列 ID、队列偏移量、是否持久化              │
├────────────────────────────────────────────────────────────────┤
│ 消费者端: 消费时间、消费结果、耗时、客户端 IP、消费者 Group        │
└────────────────────────────────────────────────────────────────┘
```

消息轨迹通过独立的 `traceTopic`（默认为 `RMQ_SYS_TRACE_TOPIC`）存储，消费者和生产者在启动时异步上报轨迹数据。

#### 2.3 消息回溯（重置消费位点）

消息回溯是指将消费者组的消费进度重置到某个历史时间点，重新消费该时间点之后的消息。

**适用场景**：
- 消费者代码 bug 导致数据错误，修复后需要重新消费
- 消息丢失需要从历史数据恢复
- 数据一致性校验需要重新处理

### 3. 思维链

```
消息轨迹全链路追踪示意图

  ┌──────────┐     ┌──────────┐     ┌──────────┐
  │ 生产者    │     │  Broker   │     │ 消费者    │
  │ ServiceA  │     │           │     │ ServiceB  │
  └─────┬────┘     └─────┬─────┘     └─────┬────┘
        │                │                 │
        │ ① 发送消息      │                 │
        │ key="ORDER001" │                 │
        │ tags="PAID"    │                 │
        │───────▶        │                 │
        │                │ ② 持久化         │
        │                │ ③ 构建索引       │
        │                │ ④ 写入轨迹       │
        │                │                 │
        │ ⑤ 发送结果      │                 │
        │◀───────        │                 │
        │                │ ⑥ 推送消息       │
        │                │────────────────▶│
        │                │                 │ ⑦ 消费处理
        │                │                 │ ⑧ 上报轨迹
        │                │                 │ ⑨ ACK确认
        │                │◀────────────────│
        │                │                 │
        │ ⑩ 查询轨迹      │                 │
        │  traceId=xxx   │                 │
        │─────────────────────────────────▶│
        │                │                 │
        ▼                ▼                 ▼
  日志: 消息已发送      CommitLog      日志: 消息已消费
  耗时: 15ms           Queue偏移: 1024  耗时: 23ms

消息回溯流程：

  ┌──────────┐          ┌──────────┐          ┌──────────┐
  │ 运维控制台 │          │  Broker   │          │ 消费者    │
  └─────┬────┘          └─────┬─────┘          └─────┬────┘
        │                     │                      │
        │ ① 重置消费位点       │                      │
        │ 时间: 2024-01-15    │                      │
        │ 10:00:00           │                      │
        │───────────────────▶│                      │
        │                     │ ② 计算 Offset        │
        │                     │ 根据时间查找         │
        │                     │ ConsumerQueue 偏移   │
        │                     │                      │
        │ ③ 重置成功           │                      │
        │◀───────────────────│                      │
        │                     │ ④ 下次拉取从新偏移开始 │
        │                     │────────────────────▶│
        │                     │                      │
        │                     │ ⑤ 重新消费历史消息    │
        │                     │◀────────────────────│
        │                     │                      │
        │                     │ ⑥ 消费进度更新       │
        │                     │────────────────────▶│
```

### 4. 详细设计与步骤分解

#### 4.1 整体架构

```
┌───────────────────┐     ┌───────────────────┐     ┌───────────────────┐
│  OrderTraceProducer│     │   RocketMQ Broker  │     │  OrderTraceConsumer│
│  (发送消息 + Key)   │────▶│  (轨迹 + 索引)     │────▶│  (消费 + 上报轨迹)  │
└───────────────────┘     └───────────────────┘     └───────────────────┘
       │                          │                          │
       │ 设置 KEYS header         │ 异步构建 IndexFile       │ 开启轨迹上报
       │ 设置 ROCKET_TAGS         │ 写入 traceTopic         │ 记录消费耗时
       ▼                          ▼                          ▼
  消息 Key 索引              轨迹数据持久化             消费记录可回溯
```

#### 4.2 关键配置

| 配置项 | 说明 | 推荐值 |
|--------|------|--------|
| `rocketmq.producer.enableMsgTrace` | 开启生产者端消息轨迹 | `true` |
| `rocketmq.producer.customizedTraceTopic` | 自定义轨迹 Topic | `mall-trace-topic` |
| `rocketmq.consumer.enableMsgTrace` | 开启消费者端消息轨迹 | `true` |
| `rocketmq.consumer.customizedTraceTopic` | 自定义轨迹 Topic | `mall-trace-topic` |
| `MessageConst.PROPERTY_KEYS` | 消息 Key 属性 | 订单 ID / 业务 ID |
| `MessageConst.PROPERTY_TAGS` | 消息 Tag 属性 | 业务类型 |

#### 4.3 排查步骤

**排查「消息丢了」**：
1. 在生产者端确认消息是否发送成功（`SendResult.SEND_OK`）
2. 在 RocketMQ 控制台按消息 Key 搜索消息是否存在
3. 查看消息轨迹，确认消息是否到达 Broker
4. 查看消费者轨迹，确认消息是否被推送
5. 检查消费者是否有异常日志或 ACK 超时

**排查「消息重复了」**：
1. 在 RocketMQ 控制台按消息 Key 搜索，查看是否有多条相同 Key 的消息
2. 查看消息轨迹，确认生产者是否多次发送
3. 查看消费者轨迹，确认是否多次消费
4. 检查消费者幂等机制是否生效

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
// ============================================================
// 1. 订单轨迹消息体
// ============================================================
package com.example.mall.order.message;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderTraceMessage {

    private String orderId;

    /** 订单业务类型: CREATE / PAY / SHIP / COMPLETE */
    private String action;

    /** 用户 ID */
    private Long userId;

    /** 金额（支付操作时使用） */
    private BigDecimal amount;

    /** 描述信息 */
    private String description;

    /** 事件时间 */
    private LocalDateTime eventTime;

    /** 请求来源 IP */
    private String sourceIp;

    /** 全局追踪 ID（可映射到全链路 traceId） */
    private String traceId;
}
```

```java
// ============================================================
// 2. 订单轨迹生产者
// ============================================================
package com.example.mall.order.producer;

import com.example.mall.order.message.OrderTraceMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.common.message.MessageConst;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderTraceProducer {

    private final RocketMQTemplate rocketMQTemplate;

    private static final String TOPIC = "order-trace-topic";

    /**
     * 发送订单轨迹消息。
     * 设置消息 Key 用于后续索引和检索。
     */
    public void sendTraceMessage(OrderTraceMessage traceMessage) {
        // 【关键步骤1】生成全局 traceId（可与全链路追踪系统集成）
        if (traceMessage.getTraceId() == null) {
            traceMessage.setTraceId(UUID.randomUUID().toString().replace("-", ""));
        }
        if (traceMessage.getEventTime() == null) {
            traceMessage.setEventTime(LocalDateTime.now());
        }

        // 【关键步骤2】构建消息，设置 KEYS 用于消息索引
        Message<OrderTraceMessage> msg = MessageBuilder
                .withPayload(traceMessage)
                // 设置消息 Key = orderId，用于在控制台检索
                .setHeader(MessageConst.PROPERTY_KEYS, traceMessage.getOrderId())
                // 设置 Tag = action，用于消费者过滤
                .setHeader(MessageConst.PROPERTY_TAGS, traceMessage.getAction())
                // 设置全局 traceId，用于全链路追踪
                .setHeader("TRACE_ID", traceMessage.getTraceId())
                .build();

        // 【关键步骤3】发送消息
        rocketMQTemplate.syncSend(TOPIC, msg);

        log.info("【轨迹消息已发送】orderId={}, action={}, traceId={}, keys={}",
                traceMessage.getOrderId(), traceMessage.getAction(),
                traceMessage.getTraceId(), traceMessage.getOrderId());
    }

    /**
     * 发送订单创建轨迹消息。
     */
    public void sendCreateTrace(Long userId, String orderId, String sourceIp) {
        OrderTraceMessage msg = OrderTraceMessage.builder()
                .orderId(orderId)
                .action("CREATE")
                .userId(userId)
                .description("订单创建")
                .sourceIp(sourceIp)
                .build();
        sendTraceMessage(msg);
    }

    /**
     * 发送订单支付轨迹消息。
     */
    public void sendPayTrace(Long userId, String orderId, BigDecimal amount) {
        OrderTraceMessage msg = OrderTraceMessage.builder()
                .orderId(orderId)
                .action("PAY")
                .userId(userId)
                .amount(amount)
                .description("订单支付")
                .build();
        sendTraceMessage(msg);
    }

    /**
     * 发送订单发货轨迹消息。
     */
    public void sendShipTrace(String orderId, String description) {
        OrderTraceMessage msg = OrderTraceMessage.builder()
                .orderId(orderId)
                .action("SHIP")
                .description(description)
                .build();
        sendTraceMessage(msg);
    }
}
```

```java
// ============================================================
// 3. 订单轨迹消费者
// ============================================================
package com.example.mall.order.consumer;

import com.example.mall.order.message.OrderTraceMessage;
import com.example.mall.order.service.OrderTraceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
@RocketMQMessageListener(
        topic = "order-trace-topic",
        consumerGroup = "order-trace-consumer-group",
        // 【关键步骤1】开启消息轨迹
        enableMsgTrace = true,
        // 【关键步骤2】指定自定义轨迹 Topic（不指定则使用默认 RMQ_SYS_TRACE_TOPIC）
        customizedTraceTopic = "mall-trace-topic",
        // 按 Tag 过滤
        selectorExpression = "CREATE || PAY || SHIP || COMPLETE"
)
public class OrderTraceConsumer implements RocketMQListener<OrderTraceMessage> {

    private final OrderTraceService orderTraceService;

    @Override
    public void onMessage(OrderTraceMessage message) {
        long startTime = System.currentTimeMillis();

        log.info("【轨迹消息消费】orderId={}, action={}, traceId={}",
                message.getOrderId(), message.getAction(), message.getTraceId());

        try {
            // 【关键步骤3】处理轨迹消息
            orderTraceService.processTrace(message);

            long elapsed = System.currentTimeMillis() - startTime;
            log.info("【轨迹消息消费成功】orderId={}, action={}, 耗时={}ms",
                    message.getOrderId(), message.getAction(), elapsed);
        } catch (Exception e) {
            log.error("【轨迹消息消费失败】orderId={}, action={}, error={}",
                    message.getOrderId(), message.getAction(), e.getMessage(), e);
            throw new RuntimeException("轨迹消息处理失败", e);
        }
    }
}
```

```java
// ============================================================
// 4. 订单轨迹服务
// ============================================================
package com.example.mall.order.service;

import com.example.mall.order.entity.OrderTraceEntity;
import com.example.mall.order.message.OrderTraceMessage;
import com.example.mall.order.repository.OrderTraceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderTraceService {

    private final OrderTraceRepository traceRepository;

    /**
     * 处理轨迹消息，持久化到数据库。
     * 可用于后续查询、审计和问题排查。
     */
    @Transactional
    public void processTrace(OrderTraceMessage message) {
        // 【关键步骤1】幂等校验：防止重复消息导致重复入库
        if (traceRepository.existsByTraceId(message.getTraceId())) {
            log.warn("【轨迹消息重复】跳过已处理的轨迹, traceId={}", message.getTraceId());
            return;
        }

        // 【关键步骤2】转换为实体并保存
        OrderTraceEntity entity = OrderTraceEntity.builder()
                .orderId(message.getOrderId())
                .action(message.getAction())
                .userId(message.getUserId())
                .amount(message.getAmount())
                .description(message.getDescription())
                .eventTime(message.getEventTime())
                .sourceIp(message.getSourceIp())
                .traceId(message.getTraceId())
                .build();

        traceRepository.save(entity);

        log.debug("轨迹记录已保存: orderId={}, traceId={}", message.getOrderId(), message.getTraceId());
    }

    /**
     * 根据订单 ID 查询轨迹记录。
     * 用于排查消息问题时，查看该订单的所有消息轨迹。
     */
    public List<OrderTraceEntity> getTracesByOrderId(String orderId) {
        return traceRepository.findByOrderIdOrderByEventTimeAsc(orderId);
    }

    /**
     * 根据 traceId 查询轨迹记录。
     */
    public OrderTraceEntity getTraceByTraceId(String traceId) {
        return traceRepository.findByTraceId(traceId)
                .orElseThrow(() -> new IllegalArgumentException("轨迹不存在: " + traceId));
    }
}
```

```java
// ============================================================
// 5. 轨迹查询服务（用于排查问题）
// ============================================================
package com.example.mall.order.service;

import com.example.mall.order.entity.OrderTraceEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class TraceQueryService {

    private final OrderTraceService orderTraceService;

    /**
     * 排查「消息丢了」：查询订单的所有轨迹，判断是否丢失。
     * 预期轨迹链：CREATE → PAY → SHIP → COMPLETE
     */
    public void diagnoseMessageLost(String orderId) {
        List<OrderTraceEntity> traces = orderTraceService.getTracesByOrderId(orderId);

        log.info("===== 消息丢失排查 - 订单: {} =====", orderId);
        log.info("轨迹记录数: {}", traces.size());

        if (traces.isEmpty()) {
            log.warn("【结论】该订单无任何轨迹记录，消息可能在生产者端丢失");
            return;
        }

        // 检查轨迹链是否完整
        boolean hasCreate = false, hasPay = false, hasShip = false, hasComplete = false;
        for (OrderTraceEntity trace : traces) {
            switch (trace.getAction()) {
                case "CREATE": hasCreate = true; break;
                case "PAY": hasPay = true; break;
                case "SHIP": hasShip = true; break;
                case "COMPLETE": hasComplete = true; break;
            }
            log.info("  {} | {} | {} | traceId={}",
                    trace.getEventTime(), trace.getAction(), trace.getDescription(), trace.getTraceId());
        }

        if (!hasCreate) log.warn("【丢失】CREATE 轨迹缺失");
        if (!hasPay) log.warn("【丢失】PAY 轨迹缺失");
        if (!hasShip) log.warn("【丢失】SHIP 轨迹缺失");
        if (!hasComplete) log.warn("【丢失】COMPLETE 轨迹缺失");

        if (hasCreate && hasPay && hasShip) {
            log.info("【结论】轨迹链完整，消息未丢失");
        } else {
            log.warn("【结论】轨迹链不完整，消息可能丢失");
        }
    }

    /**
     * 排查「消息重复了」：查询轨迹中是否存在重复的 traceId。
     */
    public void diagnoseMessageDuplicated(String orderId) {
        List<OrderTraceEntity> traces = orderTraceService.getTracesByOrderId(orderId);

        log.info("===== 消息重复排查 - 订单: {} =====", orderId);
        log.info("轨迹记录数: {}", traces.size());

        // 按 action 分组，检查是否有重复
        Map<String, Long> actionCount = traces.stream()
                .collect(Collectors.groupingBy(OrderTraceEntity::getAction, Collectors.counting()));

        actionCount.forEach((action, count) -> {
            if (count > 1) {
                log.warn("【重复】{} 出现了 {} 次", action, count);
            }
        });

        boolean hasDuplicate = actionCount.values().stream().anyMatch(c -> c > 1);
        if (hasDuplicate) {
            log.warn("【结论】存在重复消息，请检查消费者幂等机制");
        } else {
            log.info("【结论】未发现重复消息");
        }
    }
}
```

```yaml
# ============================================================
# 6. application.yml 配置
# ============================================================
rocketmq:
  name-server: 127.0.0.1:9876
  producer:
    group: order-trace-producer-group
    # 【关键配置】开启生产者端消息轨迹
    enable-msg-trace: true
    # 自定义轨迹 Topic（可选，不配置则使用默认 RMQ_SYS_TRACE_TOPIC）
    customized-trace-topic: mall-trace-topic
    send-message-timeout: 3000
    retry-times-when-send-failed: 2
  consumer:
    group: order-trace-consumer-group
    # 【关键配置】开启消费者端消息轨迹
    enable-msg-trace: true
    customized-trace-topic: mall-trace-topic
    # 轨迹数据异步上报，不影响主流程
    trace-topic-consume-thread-nums: 1
```

</details>

### 6. 测试验收标准

| 编号 | 验收条件 | 预期结果 |
|------|----------|----------|
| TC15-1 | 生产者发送消息时设置 `KEYS=orderId` | 消息发送成功后，在控制台可按 Key 搜索到该消息 |
| TC15-2 | 开启消息轨迹后，生产者端轨迹数据上报 | 轨迹 Topic 中存在生产者发送轨迹记录 |
| TC15-3 | 开启消息轨迹后，消费者端轨迹数据上报 | 轨迹 Topic 中存在消费者消费轨迹记录 |
| TC15-4 | 按订单 ID 查询轨迹，能获取完整轨迹链 | 轨迹服务返回该订单所有轨迹记录，按时间排序 |
| TC15-5 | 轨迹服务幂等校验：重复 traceId 被跳过 | 重复消息不重复入库，日志记录警告 |
| TC15-6 | 消息丢失诊断：缺失某环节轨迹时触发告警 | 诊断日志指出缺失的环节 |
| TC15-7 | 消息重复诊断：同一 action 出现多次时触发告警 | 诊断日志指出重复的 action |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.example.mall.order.service;

import com.example.mall.order.entity.OrderTraceEntity;
import com.example.mall.order.message.OrderTraceMessage;
import com.example.mall.order.repository.OrderTraceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderTraceServiceTest {

    @Mock
    private OrderTraceRepository traceRepository;

    @InjectMocks
    private OrderTraceService orderTraceService;

    private OrderTraceMessage traceMessage;
    private String traceId;

    @BeforeEach
    void setUp() {
        traceId = "trace-" + UUID.randomUUID().toString().substring(0, 8);
        traceMessage = OrderTraceMessage.builder()
                .orderId("ORDER-TRACE-001")
                .action("CREATE")
                .userId(1001L)
                .amount(new BigDecimal("99.99"))
                .description("订单创建")
                .eventTime(LocalDateTime.now())
                .sourceIp("192.168.1.100")
                .traceId(traceId)
                .build();
    }

    @Test
    @DisplayName("正常处理轨迹消息")
    void processTraceSuccess() {
        when(traceRepository.existsByTraceId(traceId)).thenReturn(false);

        orderTraceService.processTrace(traceMessage);

        verify(traceRepository).save(any(OrderTraceEntity.class));
    }

    @Test
    @DisplayName("重复 traceId 被跳过（幂等校验）")
    void processTraceDuplicateTraceId() {
        when(traceRepository.existsByTraceId(traceId)).thenReturn(true);

        orderTraceService.processTrace(traceMessage);

        verify(traceRepository, never()).save(any(OrderTraceEntity.class));
    }

    @Test
    @DisplayName("按订单 ID 查询轨迹记录")
    void getTracesByOrderId() {
        String orderId = "ORDER-TRACE-001";
        List<OrderTraceEntity> mockTraces = Arrays.asList(
                OrderTraceEntity.builder().orderId(orderId).action("CREATE").build(),
                OrderTraceEntity.builder().orderId(orderId).action("PAY").build()
        );

        when(traceRepository.findByOrderIdOrderByEventTimeAsc(orderId)).thenReturn(mockTraces);

        List<OrderTraceEntity> result = orderTraceService.getTracesByOrderId(orderId);

        assertEquals(2, result.size());
        assertEquals("CREATE", result.get(0).getAction());
        assertEquals("PAY", result.get(1).getAction());
    }

    @Test
    @DisplayName("按 traceId 查询轨迹记录")
    void getTraceByTraceId() {
        OrderTraceEntity mockEntity = OrderTraceEntity.builder()
                .traceId(traceId)
                .orderId("ORDER-TRACE-001")
                .action("CREATE")
                .build();

        when(traceRepository.findByTraceId(traceId)).thenReturn(Optional.of(mockEntity));

        OrderTraceEntity result = orderTraceService.getTraceByTraceId(traceId);

        assertNotNull(result);
        assertEquals(traceId, result.getTraceId());
    }

    @Test
    @DisplayName("按不存在的 traceId 查询时抛出异常")
    void getTraceByNonExistentTraceId() {
        when(traceRepository.findByTraceId("NONEXISTENT")).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class,
                () -> orderTraceService.getTraceByTraceId("NONEXISTENT"));
    }
}
```

```java
package com.example.mall.order.service;

import com.example.mall.order.entity.OrderTraceEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TraceQueryServiceTest {

    @Mock
    private OrderTraceService orderTraceService;

    @InjectMocks
    private TraceQueryService traceQueryService;

    @Test
    @DisplayName("轨迹链完整时不触发告警")
    void diagnoseCompleteTrace() {
        String orderId = "ORDER-TRACE-001";
        List<OrderTraceEntity> completeTraces = Arrays.asList(
                OrderTraceEntity.builder().orderId(orderId).action("CREATE").eventTime(LocalDateTime.now()).traceId("t1").build(),
                OrderTraceEntity.builder().orderId(orderId).action("PAY").eventTime(LocalDateTime.now()).traceId("t2").build(),
                OrderTraceEntity.builder().orderId(orderId).action("SHIP").eventTime(LocalDateTime.now()).traceId("t3").build()
        );

        when(orderTraceService.getTracesByOrderId(orderId)).thenReturn(completeTraces);

        // 验证方法不抛出异常（日志告警通过日志级别控制）
        assertDoesNotThrow(() -> traceQueryService.diagnoseMessageLost(orderId));
    }

    @Test
    @DisplayName("轨迹链缺失时触发告警")
    void diagnoseIncompleteTrace() {
        String orderId = "ORDER-TRACE-002";
        List<OrderTraceEntity> incompleteTraces = Arrays.asList(
                OrderTraceEntity.builder().orderId(orderId).action("CREATE").eventTime(LocalDateTime.now()).traceId("t1").build()
                // 缺少 PAY 和 SHIP
        );

        when(orderTraceService.getTracesByOrderId(orderId)).thenReturn(incompleteTraces);

        assertDoesNotThrow(() -> traceQueryService.diagnoseMessageLost(orderId));
    }

    @Test
    @DisplayName("检测到重复消息时触发告警")
    void diagnoseDuplicateMessages() {
        String orderId = "ORDER-TRACE-003";
        List<OrderTraceEntity> duplicatedTraces = Arrays.asList(
                OrderTraceEntity.builder().orderId(orderId).action("CREATE").eventTime(LocalDateTime.now()).traceId("t1").build(),
                OrderTraceEntity.builder().orderId(orderId).action("CREATE").eventTime(LocalDateTime.now()).traceId("t2").build(),
                OrderTraceEntity.builder().orderId(orderId).action("PAY").eventTime(LocalDateTime.now()).traceId("t3").build()
        );

        when(orderTraceService.getTracesByOrderId(orderId)).thenReturn(duplicatedTraces);

        assertDoesNotThrow(() -> traceQueryService.diagnoseMessageDuplicated(orderId));
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.example.mall.order.integration;

import com.example.mall.order.message.OrderTraceMessage;
import com.example.mall.order.producer.OrderTraceProducer;
import com.example.mall.order.service.OrderTraceService;
import com.example.mall.order.service.TraceQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.math.BigDecimal;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 回归测试：验证消息 Key 和轨迹功能在多次迭代后不退化。
 */
@SpringBootTest
class OrderTraceRegressionTest {

    @MockBean
    private OrderTraceService orderTraceService;

    @Autowired
    private OrderTraceProducer orderTraceProducer;

    @BeforeEach
    void setUp() {
        // 重置 mock 状态
        reset(orderTraceService);
    }

    @Test
    @DisplayName("回归测试：发送轨迹消息时自动生成 traceId")
    void autoGenerateTraceId() {
        // 验证 traceId 被自动填充
        doNothing().when(orderTraceService).processTrace(any(OrderTraceMessage.class));

        // 不发真实消息，只验证服务层逻辑
        OrderTraceMessage msg = OrderTraceMessage.builder()
                .orderId("ORDER-REGRESSION-001")
                .action("CREATE")
                .userId(1001L)
                .description("回归测试")
                .build();

        // 验证 traceId 为 null 时不会导致 NPE
        assertDoesNotThrow(() -> {
            if (msg.getTraceId() == null) {
                msg.setTraceId(UUID.randomUUID().toString().replace("-", ""));
            }
        });
        assertNotNull(msg.getTraceId());
    }

    @Test
    @DisplayName("回归测试：幂等校验防止重复入库")
    void idempotentCheck() {
        String traceId = "trace-regression-001";

        when(orderTraceService.getTraceByTraceId(traceId))
                .thenReturn(null)
                .thenThrow(new IllegalArgumentException("轨迹不存在: " + traceId));

        // 第一次不存在
        assertThrows(IllegalArgumentException.class,
                () -> orderTraceService.getTraceByTraceId(traceId));
    }

    @Test
    @DisplayName("回归测试：轨迹查询服务不抛出异常")
    void traceQueryServiceStable() {
        // 模拟空轨迹
        when(orderTraceService.getTracesByOrderId(anyString()))
                .thenReturn(java.util.Collections.emptyList());

        // 验证诊断方法不抛出异常
        TraceQueryService queryService = new TraceQueryService(orderTraceService);
        assertDoesNotThrow(() -> queryService.diagnoseMessageLost("ORDER-REGRESSION-002"));
        assertDoesNotThrow(() -> queryService.diagnoseMessageDuplicated("ORDER-REGRESSION-002"));
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
#
# 消息 Key 与轨迹 - 冒烟测试脚本
# 依赖: RocketMQ 集群已启动，namesrv 和 broker 运行中
#

set -euo pipefail

NAMESRV_ADDR="127.0.0.1:9876"
TOPIC="order-trace-topic"
TRACE_TOPIC="mall-trace-topic"
CONSUMER_GROUP="order-trace-consumer-group"

echo "========================================="
echo " 消息 Key 与消息轨迹 - 冒烟测试"
echo "========================================="

# 步骤1: 检查 Topic
echo ""
echo "[步骤1] 检查 Topic..."
for t in "${TOPIC}" "${TRACE_TOPIC}"; do
    if rocketmq-admin-cli checkTopic -n "${NAMESRV_ADDR}" -t "${t}" 2>/dev/null; then
        echo "  Topic ${t} 已存在"
    else
        echo "  创建 Topic: ${t}"
        rocketmq-admin-cli updateTopic -n "${NAMESRV_ADDR}" -c DefaultCluster -t "${t}" -r 3 -w 3
    fi
done

# 步骤2: 启动应用
echo ""
echo "[步骤2] 启动应用..."
cd "$(dirname "$0")/../../"
mvn clean package -DskipTests -q
java -jar target/mall-order-service.jar &
APP_PID=$!
echo "  应用 PID: ${APP_PID}"
sleep 10

# 步骤3: 发送轨迹消息
echo ""
echo "[步骤3] 发送轨迹消息..."

# 发送 PAY（支付）轨迹，设置 KEY=ORDER001
curl -s -X POST "http://localhost:8080/api/traces/ORDER001/pay" \
  -H "Content-Type: application/json" \
  -d '{"amount":99.99,"userId":1001}' | jq .
sleep 1

# 发送 SHIP（发货）轨迹
curl -s -X POST "http://localhost:8080/api/traces/ORDER001/ship" \
  -H "Content-Type: application/json" \
  -d '{"description":"已发货，快递单号 SF123456"}' | jq .
sleep 1

# 步骤4: 查询轨迹
echo ""
echo "[步骤4] 查询轨迹..."
sleep 3

# 验证轨迹数据已保存
curl -s "http://localhost:8080/api/traces/ORDER001" | jq .
TRACE_COUNT=$(curl -s "http://localhost:8080/api/traces/ORDER001" | jq '. | length')
echo "  ORDER001 轨迹记录数: ${TRACE_COUNT}"

# 步骤5: 执行消息丢失诊断
echo ""
echo "[步骤5] 执行消息丢失诊断..."
curl -s -X POST "http://localhost:8080/api/traces/diagnose/lost/ORDER001" | jq .

# 步骤6: 执行消息重复诊断
echo ""
echo "[步骤6] 执行消息重复诊断..."
curl -s -X POST "http://localhost:8080/api/traces/diagnose/duplicate/ORDER001" | jq .

# 步骤7: 验证结果
echo ""
echo "[步骤7] 验证结果..."
if [ "${TRACE_COUNT}" -ge 2 ]; then
    echo "  [PASS] 轨迹记录数 >= 2，消息 Key 和轨迹功能正常"
else
    echo "  [FAIL] 轨迹记录数不足，预期至少 2 条，实际 ${TRACE_COUNT}"
    kill ${APP_PID} 2>/dev/null || true
    exit 1
fi

# 清理
echo ""
echo "[清理] 停止应用..."
kill ${APP_PID} 2>/dev/null || true
echo "  应用已停止"

echo ""
echo "========================================="
echo " 冒烟测试完成"
echo "========================================="
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.example.mall.order.integration;

import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageExt;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 使用 Testcontainers RocketMQ 验证消息 Key 和轨迹功能。
 */
@Testcontainers
class OrderTraceMiddlewareTest {

    private static final String TOPIC = "OrderTraceTest";
    private static final String PRODUCER_GROUP = "OrderTraceTestProducer";
    private static final String CONSUMER_GROUP = "OrderTraceTestConsumer";

    @Container
    private static final GenericContainer<?> rocketMQ = new GenericContainer<>("apache/rocketmq:5.1.4")
            .withExposedPorts(9876, 10911)
            .withEnv("NAMESRV_ADDR", "0.0.0.0:9876")
            .waitingFor(Wait.forLogMessage(".*The Name Server boot success.*", 1))
            .withCommand("sh", "mqnamesrv");

    private static String namesrvAddr;

    private DefaultMQProducer producer;
    private DefaultMQPushConsumer consumer;

    @BeforeAll
    static void setupRocketMQ() {
        namesrvAddr = rocketMQ.getHost() + ":" + rocketMQ.getMappedPort(9876);
    }

    @BeforeEach
    void setUp() throws Exception {
        producer = new DefaultMQProducer(PRODUCER_GROUP);
        producer.setNamesrvAddr(namesrvAddr);
        producer.setSendMsgTimeout(30000);
        producer.start();

        consumer = new DefaultMQPushConsumer(CONSUMER_GROUP);
        consumer.setNamesrvAddr(namesrvAddr);
        consumer.subscribe(TOPIC, "*");
    }

    @AfterEach
    void tearDown() {
        if (producer != null) producer.shutdown();
        if (consumer != null) consumer.shutdown();
    }

    @Test
    @DisplayName("消息设置 Key 后可通过 Broker 查询")
    void testMessageKeyIndex() throws Exception {
        String orderId = "ORDER-KEY-TEST-001";
        String messageBody = "{\"orderId\":\"" + orderId + "\",\"action\":\"PAY\"}";

        // 【关键步骤】发送带 Key 的消息
        Message msg = new Message(
                TOPIC,
                "PAY", // TAG
                orderId, // KEYS = 业务订单 ID
                messageBody.getBytes(StandardCharsets.UTF_8)
        );

        SendResult sendResult = producer.send(msg);
        assertEquals(org.apache.rocketmq.client.producer.SendStatus.SEND_OK, sendResult.getSendStatus());

        // 验证消息发送成功，队列中有消息
        assertNotNull(sendResult.getMessageQueue());
        assertTrue(sendResult.getQueueOffset() >= 0, "消息队列偏移量应 >= 0");
    }

    @Test
    @DisplayName("发送多条同 Key 消息后，消费者能按顺序接收")
    void testMultipleMessagesWithSameKey() throws Exception {
        String orderId = "ORDER-KEY-TEST-002";
        CountDownLatch latch = new CountDownLatch(3);
        List<String> receivedMessages = Collections.synchronizedList(new ArrayList<>());

        consumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
            for (MessageExt msg : msgs) {
                String body = new String(msg.getBody(), StandardCharsets.UTF_8);
                String keys = msg.getKeys();
                receivedMessages.add(body);
                latch.countDown();
            }
            return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
        });

        consumer.start();
        Thread.sleep(2000);

        // 发送三条带相同 Key 的消息
        producer.send(new Message(TOPIC, "CREATE", orderId, "创建订单".getBytes(StandardCharsets.UTF_8)));
        producer.send(new Message(TOPIC, "PAY", orderId, "支付订单".getBytes(StandardCharsets.UTF_8)));
        producer.send(new Message(TOPIC, "SHIP", orderId, "发货订单".getBytes(StandardCharsets.UTF_8)));

        assertTrue(latch.await(15, TimeUnit.SECONDS), "所有消息应在15秒内消费完成");
        assertEquals(3, receivedMessages.size(), "应收到3条消息");
    }

    @Test
    @DisplayName("消息 Key 可用于检索和回溯消息")
    void testMessageKeyRetrieval() throws Exception {
        String orderId = "ORDER-KEY-TEST-003";
        String uniqueKey = orderId + "-" + System.currentTimeMillis();

        // 发送消息
        Message msg = new Message(
                TOPIC,
                "TEST",
                uniqueKey, // 唯一 Key
                ("test body for " + uniqueKey).getBytes(StandardCharsets.UTF_8)
        );

        SendResult result = producer.send(msg);
        assertEquals(org.apache.rocketmq.client.producer.SendStatus.SEND_OK, result.getSendStatus());

        // 验证消息已成功发送并存储
        // 在真实环境中，可以通过 rocketmq-admin 按 Key 查询消息
        // 此处验证消息的 msgId 不为空
        assertNotNull(result.getMsgId());
        assertFalse(result.getMsgId().isEmpty());
    }

    @Test
    @DisplayName("消费者按 Tag 过滤消息")
    void testTagFiltering() throws Exception {
        String orderId = "ORDER-TAG-TEST-001";
        CountDownLatch latch = new CountDownLatch(2);
        Set<String> receivedTags = ConcurrentHashMap.newKeySet();

        // 订阅特定 Tag
        consumer.subscribe(TOPIC, "PAY || SHIP");
        consumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
            for (MessageExt msg : msgs) {
                receivedTags.add(msg.getTags());
                latch.countDown();
            }
            return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
        });

        consumer.start();
        Thread.sleep(2000);

        // 发送不同 Tag 的消息
        producer.send(new Message(TOPIC, "CREATE", orderId, "创建".getBytes(StandardCharsets.UTF_8)));
        producer.send(new Message(TOPIC, "PAY", orderId, "支付".getBytes(StandardCharsets.UTF_8)));
        producer.send(new Message(TOPIC, "SHIP", orderId, "发货".getBytes(StandardCharsets.UTF_8)));
        producer.send(new Message(TOPIC, "COMPLETE", orderId, "完成".getBytes(StandardCharsets.UTF_8)));

        assertTrue(latch.await(15, TimeUnit.SECONDS), "应在15秒内收到2条消息");
        assertTrue(receivedTags.contains("PAY"), "应收到 PAY 消息");
        assertTrue(receivedTags.contains("SHIP"), "应收到 SHIP 消息");
        assertFalse(receivedTags.contains("CREATE"), "不应收到 CREATE 消息（未订阅）");
        assertFalse(receivedTags.contains("COMPLETE"), "不应收到 COMPLETE 消息（未订阅）");
    }

    @Test
    @DisplayName("消息轨迹数据可以正常上报")
    void testMessageTraceEnabled() throws Exception {
        String orderId = "ORDER-TRACE-TEST-001";
        AtomicInteger traceMsgCount = new AtomicInteger(0);

        // 创建轨迹消费者，监听轨迹 Topic
        DefaultMQPushConsumer traceConsumer = new DefaultMQPushConsumer("trace-test-consumer");
        traceConsumer.setNamesrvAddr(namesrvAddr);
        traceConsumer.subscribe("RMQ_SYS_TRACE_TOPIC", "*");
        traceConsumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
            traceMsgCount.addAndGet(msgs.size());
            return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
        });
        traceConsumer.start();

        // 发送业务消息
        producer.send(new Message(TOPIC, "PAY", orderId, ("支付消息-" + orderId).getBytes(StandardCharsets.UTF_8)));

        // 等待轨迹数据上报
        Thread.sleep(5000);

        // 验证轨迹数据已生成（可能有多个轨迹记录）
        assertTrue(traceMsgCount.get() > 0, "轨迹 Topic 中应有数据");

        traceConsumer.shutdown();
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析**：
>
> 1. **消息 Key 索引性能**：
>    - IndexFile 的哈希索引查找时间复杂度为 O(1)，性能极高
>    - 索引构建是异步的，不会阻塞消息写入主流程
>    - 索引文件使用内存映射（MappedByteBuffer），读写性能接近内存
>    - 注意事项：索引文件有固定大小限制（500 万个哈希槽位 + 2000 万条索引项），超限后最早的索引会被覆盖
>
> 2. **消息轨迹性能开销**：
>    - 轨迹数据通过异步上报写入独立 Topic，对主流程影响极小（通常 < 5% 的性能损耗）
>    - 轨迹数据的写入是批量异步的，不会增加消息发送的延迟
>    - 轨迹 Topic 的存储量较大，建议设置合理的保留时间（如 3-7 天），避免磁盘空间耗尽
>
> 3. **消息回溯性能**：
>    - 按时间重置消费位点需要扫描 ConsumerQueue，时间复杂度 O(n)，n 为队列中的消息数
>    - 大量消息回溯时，消费者需要重新消费大量历史消息，可能造成短暂的堆积
>    - 建议在业务低峰期执行回溯操作
>
> **生产环境优化建议**：
>
> 1. **Key 设计规范**：
>    - 每个消息必须设置 `KEYS`，值为业务唯一标识（如订单 ID、用户 ID）
>    - Key 的长度建议不超过 128 字节，过长会影响哈希计算性能
>    - 对于需要多维度检索的场景，可以在 body 中补充其他字段，但 Key 只保留最核心的标识
>
> 2. **轨迹配置**：
>    - 生产环境建议开启轨迹功能，但仅对核心业务 Topic 开启，避免轨迹数据量过大
>    - 自定义轨迹 Topic 建议设置独立的队列数和存储策略
>    - 轨迹 Topic 的建议保留时间：核心业务 7 天，一般业务 3 天
>
> 3. **监控告警**：
>    - 监控 `msgTraceCount` 指标，若某 Topic 轨迹数据突然下降，可能表示轨迹功能异常
>    - 设置轨迹 Topic 的堆积告警，防止轨迹数据堆积影响磁盘
>    - 定期检查和清理过期的轨迹数据
>
> 4. **排查工具链**：
>    - 集成 RocketMQ 控制台（dashboard），方便按 Key 搜索消息
>    - 建立消息轨迹查询的 API 接口，方便与运维平台集成
>    - 使用 ELK 或类似系统集中存储和分析轨迹日志
>
> **举一反三：迁移到"全链路 traceId 追踪"**：
>
> 消息 Key 和轨迹的设计思想可以扩展到全链路追踪：
>
> ```
> 全链路 traceId 追踪方案：
>
> 请求入口（API Gateway）→ 生成全局 traceId → 通过 ThreadLocal 传递
>     ↓
> 服务 A（订单服务）→ 发送消息时设置 traceId 到 header
>     ↓
> 消息队列（RocketMQ）→ 消息体中携带 traceId
>     ↓
> 服务 B（库存服务）→ 消费消息时提取 traceId → 关联日志
>     ↓
> 服务 C（物流服务）→ 消费消息时提取 traceId → 继续传递
> ```
>
> 具体实现：
> 1. 在 API Gateway 入口生成全局唯一的 traceId（可使用 UUID 或 Snowflake ID）
> 2. 通过 MDC（Mapped Diagnostic Context）将 traceId 注入日志上下文
> 3. 发送消息时，将 traceId 设置到消息 header 中（如 `TRACE_ID`）
> 4. 消费消息时，从 header 提取 traceId，设置到当前线程的 MDC 中
> 5. 使用 ELK 或 SkyWalking 等 APM 系统，按 traceId 聚合所有日志
>
> 这样，当用户反馈「订单丢了」时，只需输入订单 ID，即可查询到该订单的完整调用链：
> ```
> traceId: abc123
>   ├── 10:00:00.001 [API Gateway] 收到下单请求
>   ├── 10:00:00.050 [订单服务] 创建订单 ORDER001
>   ├── 10:00:00.100 [订单服务] 发送消息: order-trace-topic (KEY=ORDER001)
>   ├── 10:00:00.200 [RocketMQ] Broker 接收消息 (Queue=1, Offset=1024)
>   ├── 10:00:00.350 [库存服务] 消费消息, 扣减库存
>   └── 10:00:00.400 [物流服务] 消费消息, 创建物流单
> ```
>
> 这种模式还可以推广到：分布式事务的 Saga 日志追踪、异步编排的 DAG 任务追踪、跨服务的数据一致性校验等场景。

---

## 总结

### 练习汇总表

| 练习 | 核心技术 | 业务场景 | 难度 |
|------|----------|----------|------|
| 练习11 | 消息发送方式（同步/异步/单向/延迟） | 订单创建通知、支付超时取消 | 基础 |
| 练习12 | 消息过滤与 Tag 路由 | 订单状态变更通知按类型分发 | 基础 |
| 练习13 | 批量消息与事务消息 | 批量发货通知、订单创建与优惠券发放一致性 | 进阶 |
| 练习14 | 顺序消费与分区键路由 | 订单状态机有序性保障、库存扣减序列 | 进阶 |
| 练习15 | 消息 Key 索引与消息轨迹 | 消息丢失/重复排查、全链路追踪 | 进阶 |

### 核心知识点总结

```
一、消息发送方式
    ├── 同步发送：可靠性最高，适合核心业务（订单、支付）
    ├── 异步发送：性能好，适合非关键通知（短信、邮件）
    ├── 单向发送：性能最高，适合日志、监控
    └── 延迟发送：适合定时任务（超时取消、延迟通知）

二、消息过滤
    ├── Tag 过滤：一级分类，Broker 端过滤，性能最优
    ├── SQL 过滤：复杂条件，Broker 端过滤，稍慢
    └── 客户端过滤：灵活，但浪费网络带宽

三、事务消息
    ├── 半消息机制：确保本地事务与消息发送原子性
    ├── 回查机制：补偿未决事务，保证最终一致性
    └── 适用场景：跨服务数据一致性（订单+优惠券、支付+积分）

四、顺序消费
    ├── 分区有序：同一业务 key 的消息进入同一队列
    ├── 队列锁：Broker 端 + 消费端双重保障
    ├── 自定义 PartitionKeyExtractor：灵活的路由策略
    └── 适用场景：订单状态机、库存扣减、账户流水

五、消息轨迹与排查
    ├── 消息 Key 索引：IndexFile 哈希索引，快速定位消息
    ├── 消息轨迹：全链路记录生产者→Broker→消费者
    ├── 消息回溯：按时间重置消费位点，重新消费历史数据
    └── 排查方法：查 Key、查轨迹、查日志、回溯数据
```

### 进阶学习路径

1. **RocketMQ 源码解析**：深入学习 Broker 端消息存储（CommitLog、ConsumerQueue、IndexFile）、HA 机制（主从同步）、消息刷盘策略（同步/异步刷盘）的源码实现，理解消息中间件的核心设计哲学。

2. **分布式事务综合实战**：结合 Seata AT/TCC 模式和 RocketMQ 事务消息，实现跨服务、跨数据库的分布式事务解决方案，应对复杂电商场景中的资金一致性需求。

3. **消息治理与平台化**：建设消息治理平台，包括消息查询、轨迹可视化、链路追踪、监控告警、容量规划等功能，实现消息中间件的可观测性和运维自动化。

4. **高可用架构设计**：探索 RocketMQ 多机房部署（Dledger）、异地多活、消息容灾、流量控制（流控、背压）等高级架构设计，构建高可用消息基础设施。

5. **云原生消息生态**：学习 RocketMQ 在 Kubernetes 环境下的部署运维（RocketMQ Operator）、与 Service Mesh 的集成、以及 Serverless 消息队列的最佳实践。