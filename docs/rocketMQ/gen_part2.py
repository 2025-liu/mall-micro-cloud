filepath = r"D:\code\codeClaudeCode\demo-practicalTrainingProject\mall-ai\mall-micro-cloud\docs\rocketMQ\01-RocketMQ选型与价值剖析.md"

content = r"""
### 4. 详细设计与步骤分解

**步骤一：定义事件模型**

创建一个通用的订单创建事件 `OrderCreatedEvent`，包含订单号、用户ID、商品列表、金额等关键信息。事件应序列化（implements Serializable），推荐使用 JSON 格式。

**步骤二：配置消息通道**

在 application.yml 中配置 RocketMQ 的 NameServer 地址、生产者分组、以及 Topic（order-event）。

**步骤三：改造订单服务**

将原有的同步调用改造为异步：
1. 保留订单校验 + 写入 DB 的同步逻辑（20ms）
2. 移除库存/优惠券/积分/通知的同步 Feign 调用
3. 替换为 StreamBridge.send("order-event", event) 发送消息
4. 注意：扣减库存属于核心操作，需要考虑如果消息发送失败，是否回滚订单（使用 RocketMQ 事务消息）

**步骤四：编写消费者**

分别为库存服务、营销服务、积分服务、通知服务编写 `@RocketMQMessageListener` 消费者，按各自 Topic 和 Tag 过滤消费。

**步骤五：关键决策点**

| 决策点 | 选项 | 推荐 |
|--------|------|------|
| 消息可靠性级别 | 同步双写 / 异步刷盘 | 生产环境用同步双写，保证不丢 |
| 重试策略 | 重试16次 / 自定义 | 重试16次，间隔递增 |
| 死信处理 | 丢弃 / 转入死信队列人工处理 | 转入死信队列 + 钉钉告警 |
| 消费幂等 | 数据库唯一键 / 分布式锁 | 用订单号+事件类型做唯一键 |

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
// ====================== 1. 事件模型 ======================
package com.example.mall.order.event;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 【关键步骤1】订单创建事件——整个异步化的核心消息体
 * 必须实现 Serializable 以便 RocketMQ 序列化传输
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderCreatedEvent implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 订单号 */
    private String orderSn;

    /** 用户ID */
    private Long userId;

    /** 商品条目 */
    private List<OrderItemEvent> items;

    /** 订单总金额 */
    private BigDecimal totalAmount;

    /** 下单时间 */
    private LocalDateTime createTime;

    /** 事件ID（用于幂等去重） */
    private String eventId;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class OrderItemEvent implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long skuId;
        private Integer quantity;
        private BigDecimal price;
    }
}

// ====================== 2. 订单服务（异步版本） ======================
package com.example.mall.order.service;

import com.example.mall.order.event.OrderCreatedEvent;
import com.example.mall.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StopWatch;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;
    private final StreamBridge streamBridge;

    /**
     * 【关键步骤2】异步化创建订单——用户感知仅 25ms
     * 使用 StreamBridge 发送消息到 RocketMQ，后续步骤异步完成
     */
    @Transactional(rollbackFor = Exception.class)
    public OrderResponse createOrderAsync(OrderCreateRequest request) {
        StopWatch stopWatch = new StopWatch("订单创建-异步模式");
        stopWatch.start("校验+写入订单");

        // 1. 校验参数
        if (request.getSkuId() == null || request.getQuantity() <= 0) {
            throw new IllegalArgumentException("参数错误");
        }

        // 2. 创建订单记录
        Order order = new Order();
        order.setOrderSn(generateOrderSn());
        order.setUserId(request.getUserId());
        order.setTotalAmount(request.getTotalAmount());
        order.setStatus(OrderStatus.CREATED);
        order.setCreateTime(LocalDateTime.now());
        orderRepository.save(order);

        stopWatch.stop();

        // 3. 构建事件并发送到 RocketMQ
        stopWatch.start("发送MQ消息");

        OrderCreatedEvent event = new OrderCreatedEvent();
        event.setOrderSn(order.getOrderSn());
        event.setUserId(request.getUserId());
        event.setItems(List.of(
            new OrderCreatedEvent.OrderItemEvent(request.getSkuId(), request.getQuantity(), request.getPrice())
        ));
        event.setTotalAmount(request.getTotalAmount());
        event.setCreateTime(order.getCreateTime());
        event.setEventId(UUID.randomUUID().toString());

        // 【关键步骤3】StreamBridge 发送——非阻塞，耗时约 5ms
        boolean sent = streamBridge.send("order-event-out-0", event);
        if (!sent) {
            log.error("订单创建事件发送失败, orderSn={}", order.getOrderSn());
            throw new RuntimeException("消息发送失败，订单已回滚");
        }

        stopWatch.stop();

        log.info("订单创建完成, orderSn={}, 耗时统计:\n{}",
            order.getOrderSn(), stopWatch.prettyPrint());

        return new OrderResponse(order.getOrderSn(), "订单创建成功");
    }

    private String generateOrderSn() {
        return "ORDER" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 6);
    }
}
```

</details>
"""

with open(filepath, 'a', encoding='utf-8') as f:
    f.write(content)

print("Part 2 (exercise 1 sections 4-5) appended")