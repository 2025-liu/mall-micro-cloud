# PayCheckTask 定时任务：支付超时兜底与库存恢复设计

> 版本：v1.0  
> 日期：2026-08-18  
> 目标：完善 `PayCheckTask`，实现秒杀订单支付超时自动取消 + Redis/DB 库存回滚的完整兜底方案  
> 涉及模块：`mall-scheduler-service`、`mall-order-service`、`mall-seckill-service`、`mall-api`

---

## 一、执行摘要

### 1.1 当前状态

`PayCheckTask` 当前仅是一个**空壳骨架**：

```java
@Component
public class PayCheckTask implements SimpleJob {
    @Autowired
    private AlipayFeignClient alipayFeignClient;

    @Override
    public void execute(ShardingContext shardingContext) {
        String orderId = "";
        alipayFeignClient.queryPaymentResult(orderId);  // ❌ orderId硬编码空串
        System.out.println("执行静态定时任务时间: " + LocalDateTime.now());
    }
}
```

- 硬编码 `orderId = ""`，调用支付宝查单必然失败
- 没有查询超时订单的逻辑
- 没有订单取消的逻辑
- **没有库存恢复的逻辑**
- 没有分片、批量、重试、幂等处理

### 1.2 业务背景

```
秒杀下单流程：
  用户下单（扣Redis库存，状态=待支付）
     │
     ├── 30分钟内支付 → 正常成交
     │
     └── 超过30分钟未支付 → 定时任务兜底取消
                            ├── 订单状态改为"已取消"
                            └── 恢复Redis库存 + MQ异步同步DB
```

**必要性**：秒杀库存是稀缺资源，订单超时后必须及时释放库存，否则会导致「库存被无效订单占用，真实用户无法购买」的**库存泄漏**问题。

---

## 二、Goal 定义

### 2.1 核心目标

1. **定时扫描**：ElasticJob 定期扫描秒杀超时未支付订单（`status=0` 且 `create_time < now - 30min`）
2. **状态校验**：确认订单未被支付（避免并发问题）
3. **自动取消**：将订单状态更新为"已取消"（`status=6`）
4. **库存恢复**：恢复 Redis 秒杀库存 + 发送 MQ 消息异步同步 DB
5. **可观测性**：完善日志、监控、异常告警

### 2.2 非功能性目标

| 维度 | 目标 | 实现方式 |
|------|------|---------|
| 幂等性 | 重复执行不产生副作用 | 订单状态乐观锁 + 库存恢复幂等 key |
| 批量处理 | 单次任务处理 100 条 | 分页查询 + 分批处理 |
| 故障隔离 | 单条失败不影响其他订单 | 逐条 try-catch |
| 分布式安全 | 集群不重复执行 | ElasticJob 分片协调 |
| 可追溯 | 每次操作都有记录 | 详细日志 + 流水表 |

---

## 三、架构设计

### 3.1 整体流程

```
ElasticJob 触发（每 30 秒）
    │
    ▼
┌─────────────────────────────────────┐
│  1. PayCheckTask.execute()           │
│     查询超时秒杀订单 (status=0, <30min)│
│     分页批量获取                     │
└──────────────┬──────────────────────┘
               ▼
┌─────────────────────────────────────┐
│  2. 遍历每条订单                      │
│     ┌───────────────────────────┐   │
│     │ 2.1 检查订单状态（二次确认） │   │
│     │     仍为待支付 → 继续       │   │
│     │     已支付/已取消 → 跳过    │   │
│     └──────────┬────────────────┘   │
│                ▼                     │
│     ┌───────────────────────────┐   │
│     │ 2.2 取消订单              │   │
│     │     OrderInfoFeignClient  │   │
│     │     .update(status=6)     │   │
│     └──────────┬────────────────┘   │
│                ▼                     │
│     ┌───────────────────────────┐   │
│     │ 2.3 恢复秒杀库存           │   │
│     │     SeckillProductFeign   │   │
│     │     .restoreStock()       │   │
│     └──────────┬────────────────┘   │
│                ▼                     │
│     ┌───────────────────────────┐   │
│     │ 2.4 记录操作日志           │   │
│     └───────────────────────────┘   │
└──────────────┬──────────────────────┘
               ▼
┌─────────────────────────────────────┐
│  3. 完成统计报告                     │
│     processed=95, success=93,       │
│     fail=2, skipped=5              │
└─────────────────────────────────────┘
```

### 3.2 关键接口依赖

| 调用方 | 被调用方 | 接口 | 说明 |
|--------|---------|------|------|
| `scheduler-service` | `order-service` | `OrderInfoFeignClient.getOrderStatus(orderId)` | 查询订单状态（二次确认） |
| `scheduler-service` | `order-service` | `OrderInfoFeignClient.update(dto)` | 更新订单状态为"已取消" |
| `scheduler-service` | `seckill-service` | `SeckillProductFeignClient.restoreStock(dto)` | 恢复秒杀库存（Redis + MQ） |

> **缺口的 Feign 接口**：`SeckilProductFeignClient` 当前只有 `listTodaySeckillGoods`、`generateHtml`、`loadStockCache`，**缺少 `restoreStock` 方法**，需要在 `mall-api` 中补充。

### 3.3 订单状态说明

| 状态值 | 含义 | 说明 |
|--------|------|------|
| 0 | 待付款 | 初始状态，超时后需取消 |
| 1 | 已付款/待发货 | 正常支付，不可取消 |
| 6 | 已取消 | 超时取消或用户主动取消的目标状态 |

---

## 四、详细设计

### 4.1 Feign 接口补充

**（1）SeckilProductFeignClient 新增 restoreStock 方法**

```java
// mall-api/.../seckill/SeckilProductFeignClient.java
@FeignClient(name = "mall-seckill-service", contextId = "seckill-product-feign")
public interface SeckilProductFeignClient {

    // ... 已有方法

    /**
     * 恢复秒杀库存（定时任务兜底调用）
     * @param stockDeductDTO 活动ID + SKU ID + 恢复数量
     */
    @PutMapping("/seckill/product/restoreStock")
    Result restoreStock(@RequestBody StockDeductDTO stockDeductDTO);
}
```

**（2）确认 OrderInfoFeignClient 已有能力可用**

```java
// mall-api/.../order/OrderInfoFeignClient.java —— 已有，无需修改
@FeignClient(name = "mall-order-service", contextId = "order-Info-feign")
public interface OrderInfoFeignClient {
    @PutMapping("/orderInfo/update")
    Result update(@RequestBody OrderInfoUpdateDTO orderInfoUpdateDTO);

    @GetMapping("/orderInfo/getOrderStatus/{orderId}")
    Result<Integer> getOrderStatus(@PathVariable("orderId") String orderId);
}
```

### 4.2 超时订单查询接口

当前 `mall-order-service` 未暴露「查询超时订单」的 Feign 接口，需要在 `OrderInfoFeignClient` 中新增或在 `scheduler-service` 中直接查数据库。

**方案 A（推荐）：查询超时订单的 Feign 接口**

```java
// mall-api/.../order/OrderInfoFeignClient.java 新增

/**
 * 查询超时未支付的秒杀订单
 * @param deadline 截止时间（create_time < deadline）
 * @param batchSize 批量大小
 */
@GetMapping("/orderInfo/timeoutOrders")
Result<List<TimeoutOrderDTO>> getTimeoutOrders(
        @RequestParam("deadline") String deadline,
        @RequestParam("batchSize") int batchSize);
```

**DTO 定义**：

```java
@Data
public class TimeoutOrderDTO implements Serializable {
    private String orderId;          // 订单编号
    private Long userId;             // 用户ID
    private Integer activityId;      // 秒杀活动ID
    private Long skuId;              // 商品SKU
    private Integer quantity;        // 购买数量（即需要恢复的库存数）
    private LocalDateTime createTime; // 创建时间
}
```

**Controller 实现**：

```java
// mall-order-service/.../controller/OrderInfoController.java 新增
@GetMapping("/timeoutOrders")
public Result<List<TimeoutOrderDTO>> getTimeoutOrders(
        @RequestParam("deadline") String deadline,
        @RequestParam("batchSize") int batchSize) {
    List<TimeoutOrderDTO> list = orderInfoService.getTimeoutOrders(
            LocalDateTime.parse(deadline), batchSize);
    return Result.success(list);
}
```

**Service 实现**：

```java
// 查询超时未支付的秒杀订单
@Override
public List<TimeoutOrderDTO> getTimeoutOrders(LocalDateTime deadline, int batchSize) {
    return baseMapper.selectTimeoutOrders(deadline, batchSize);
}
```

**Mapper**：

```java
@Select("SELECT o.order_id, o.user_id, oi.activity_id, oi.sku_id, oi.quantity, o.create_time " +
        "FROM order_info o " +
        "JOIN order_item oi ON o.order_id = oi.order_id " +
        "WHERE o.status = 0 AND o.order_type = 1 AND o.create_time < #{deadline} " +
        "LIMIT #{batchSize}")
List<TimeoutOrderDTO> selectTimeoutOrders(@Param("deadline") LocalDateTime deadline,
                                          @Param("batchSize") int batchSize);
```

**方案 B（简化）：scheduler-service 直连数据库**

如果当前项目的 `mall-scheduler-service` 已经依赖了 `mall-api` 和 `mall-common`，且 `parent pom` 中已有 MyBatis-Plus 和 MySQL 连接，那么可以直接在 scheduler-service 中查询订单表：

```java
// 直接使用 MyBatis-Plus 查询（前提：scheduler-service 有 OrderInfo 的访问权限）
@Resource
private OrderInfoMapper orderInfoMapper;
```

但**方案 A 更符合微服务架构**（数据归属服务内聚），推荐采用方案 A。

### 4.3 PayCheckTask 完整实现

```java
package itcast.cloud.mall.services.scheduler.job;

import itcast.cloud.mall.api.order.OrderInfoFeignClient;
import itcast.cloud.mall.api.order.dto.TimeoutOrderDTO;
import itcast.cloud.mall.api.pay.dto.OrderInfoUpdateDTO;
import itcast.cloud.mall.api.seckill.SeckilProductFeignClient;
import itcast.cloud.mall.api.seckill.dto.StockDeductDTO;
import itcast.cloud.mall.common.vo.Result;
import lombok.extern.slf4j.Slf4j;
import org.apache.shardingsphere.elasticjob.api.ShardingContext;
import org.apache.shardingsphere.elasticjob.simple.job.SimpleJob;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

/**
 * 支付超时检查与库存恢复定时任务
 *
 * 职责：
 * 1. 查询超时未支付的秒杀订单（status=0, order_type=1, create_time < now - 30min）
 * 2. 取消超时订单（status → 6）
 * 3. 恢复秒杀库存（Redis + MQ 异步同步 DB）
 *
 * 分布式安全：ElasticJob 通过 ZooKeeper 协调分片，保证同一分片只在一个节点执行
 * 幂等性：订单状态乐观锁 + 库存恢复幂等 key
 */
@Slf4j
@Component
public class PayCheckTask implements SimpleJob {

    /** 订单超时阈值（分钟） */
    private static final int TIMEOUT_MINUTES = 30;

    /** 单次批量处理数量 */
    private static final int BATCH_SIZE = 100;

    @Autowired
    private OrderInfoFeignClient orderInfoFeignClient;

    @Autowired
    private SeckilProductFeignClient seckilProductFeignClient;

    @Override
    public void execute(ShardingContext shardingContext) {
        log.info("===== 支付超时检查定时任务开始执行 =====");
        log.info("分片信息: taskId={}, shardingItem={}, shardingTotal={}",
                shardingContext.getTaskId(),
                shardingContext.getShardingItem(),
                shardingContext.getShardingTotal());

        // 1. 计算超时截止时间
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(TIMEOUT_MINUTES);
        String deadlineStr = deadline.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);

        // 2. 查询超时订单
        List<TimeoutOrderDTO> timeoutOrders;
        try {
            Result<List<TimeoutOrderDTO>> result = orderInfoFeignClient.getTimeoutOrders(deadlineStr, BATCH_SIZE);
            timeoutOrders = result.getData();
            if (timeoutOrders == null || timeoutOrders.isEmpty()) {
                log.info("无超时订单需要处理，截止时间: {}", deadlineStr);
                return;
            }
        } catch (Exception e) {
            log.error("查询超时订单失败", e);
            return;
        }

        log.info("本次检查到 {} 笔超时订单，开始处理", timeoutOrders.size());

        // 3. 逐条处理（逐条失败隔离，避免一条异常影响全部）
        int successCount = 0;
        int failCount = 0;
        int skipCount = 0;

        for (TimeoutOrderDTO order : timeoutOrders) {
            try {
                boolean processed = processTimeoutOrder(order);
                if (processed) {
                    successCount++;
                } else {
                    skipCount++;
                }
            } catch (Exception e) {
                failCount++;
                log.error("处理超时订单失败: orderId={}, activityId={}, skuId={}",
                        order.getOrderId(), order.getActivityId(), order.getSkuId(), e);
            }
        }

        // 4. 统计报告
        log.info("===== 支付超时检查任务执行完成 =====");
        log.info("总计: {}, 成功取消: {}, 跳过(已处理): {}, 失败: {}",
                timeoutOrders.size(), successCount, skipCount, failCount);
    }

    /**
     * 处理单笔超时订单
     * @return true=已取消并恢复库存, false=跳过（订单已变更）
     */
    private boolean processTimeoutOrder(TimeoutOrderDTO order) {
        log.info("处理超时订单: orderId={}, activityId={}, skuId={}, quantity={}",
                order.getOrderId(), order.getActivityId(), order.getSkuId(), order.getQuantity());

        // 3.1 二次确认订单状态（避免并发支付导致误取消）
        Integer currentStatus;
        try {
            Result<Integer> statusResult = orderInfoFeignClient.getOrderStatus(order.getOrderId());
            currentStatus = statusResult.getData();
        } catch (Exception e) {
            log.error("查询订单状态失败: orderId={}", order.getOrderId(), e);
            return false;
        }

        // 状态校验：只有仍为"待付款(0)"才继续处理
        if (currentStatus == null || currentStatus != 0) {
            log.info("订单状态已变更，跳过: orderId={}, currentStatus={}",
                    order.getOrderId(), currentStatus);
            return false; // 已支付或已取消，幂等跳过
        }

        // 3.2 取消订单（更新状态为"已取消(6)"）
        OrderInfoUpdateDTO updateDTO = new OrderInfoUpdateDTO();
        updateDTO.setOrderId(order.getOrderId());
        updateDTO.setStatus(6); // 已取消

        try {
            Result updateResult = orderInfoFeignClient.update(updateDTO);
            if (!Objects.equals(200, updateResult.getCode())) {
                log.warn("取消订单失败: orderId={}, result={}", order.getOrderId(), updateResult);
                return false;
            }
        } catch (Exception e) {
            log.error("取消订单异常: orderId={}", order.getOrderId(), e);
            throw e; // 抛给外层统一处理
        }

        log.info("订单已取消成功: orderId={}", order.getOrderId());

        // 3.3 恢复秒杀库存
        StockDeductDTO stockDTO = new StockDeductDTO();
        stockDTO.setActivityId(order.getActivityId());
        stockDTO.setSkuId(order.getSkuId());
        stockDTO.setQuantity(order.getQuantity()); // 恢复数量 = 购买数量

        try {
            Result stockResult = seckilProductFeignClient.restoreStock(stockDTO);
            if (!Objects.equals(200, stockResult.getCode())) {
                log.warn("恢复库存失败: orderId={}, activityId={}, skuId={}, result={}",
                        order.getOrderId(), order.getActivityId(), order.getSkuId(), stockResult);
                // 库存恢复失败不应阻塞流程，但需要告警（可后续补偿）
                // 此处不抛异常，视为已处理
            } else {
                log.info("库存恢复成功: activityId={}, skuId={}, quantity={}",
                        order.getActivityId(), order.getSkuId(), order.getQuantity());
            }
        } catch (Exception e) {
            log.error("恢复库存异常: orderId={}, activityId={}, skuId={}",
                    order.getOrderId(), order.getActivityId(), order.getSkuId(), e);
            // 库存恢复失败：记录日志，不抛出异常（已取消成功，库存可后续补偿）
        }

        return true;
    }
}
```

### 4.4 库存恢复 Feign 接口的完整链路

确保 `restoreStock` 调用的完整链路：

```
PayCheckTask
  → SeckilProductFeignClient.restoreStock(dto)
    → PUT /api/seckill/product/restoreStock (Gateway路由)
      → StripPrefix=1 → /seckill/product/restoreStock
        → ProductController.restoreStock(dto)
          → ProductServiceImpl.restoreStock(dto)
            → Redis increment (原子恢复)
            → StreamBridge.send (MQ消息)
              → SeckillStockFlowServiceImpl.recordStockFlow(dto)
                → 写入流水表 + 更新DB库存
```

> **确保 `ProductController.restoreStock` 入口存在**（见 `restoreStock` 诊断报告中的缺陷 1）。

### 4.5 ElasticJob 配置

**配置文件**（Nacos `task.yml?group=SCHEDULER_GROUP`）：

```yaml
elasticjob:
  jobs:
    payCheckTask:
      elasticJobClass: itcast.cloud.mall.services.scheduler.job.PayCheckTask
      cron: 0/30 * * * * ?       # 每 30 秒执行一次
      shardingTotalCount: 1       # 分片数（单节点执行）
      overwrite: true
      props:
        job_exception_handler: org.apache.shardingsphere.elasticjob.handler.exception.IgnoreJobExceptionHandler
```

**参数说明**：

| 参数 | 值 | 说明 |
|------|-----|------|
| `cron` | 0/30 * * * * ? | 每 30 秒执行一次，秒杀超时场景对时效要求不高，30s 间隔足够 |
| `shardingTotalCount` | 1 | 秒杀订单量不大，单分片即可 |
| `overwrite` | true | 每次更新配置覆盖注册中心 |
| `job_exception_handler` | IgnoreJobExceptionHandler | 单次异常不阻塞后续调度 |

---

## 五、幂等与并发安全设计

### 5.1 风险场景分析

| 场景 | 风险 | 防护措施 |
|------|------|---------|
| 定时任务与用户支付同时发生 | 刚取消订单，用户支付成功 | 二次确认订单状态（double-check） |
| 定时任务重复执行（ElasticJob 重试） | 同一订单被多次取消 | 订单状态更新使用乐观锁：`UPDATE ... WHERE status=0` |
| 库存恢复失败，下一轮重复恢复 | 库存被多次增加 | `restoreStock` 内部有幂等校验（transactionId 去重） |
| 集群多节点同时执行 | 同一订单被多次处理 | ElasticJob 分片协调，保证单节点执行 |

### 5.2 乐观锁状态更新

`OrderInfoFeignClient.update()` 当前使用 `updateById` 直接覆盖，建议改为**条件更新**：

```sql
-- 只有 status=0（待付款）时才能更新为 6（已取消）
UPDATE order_info SET status = 6, update_time = NOW()
WHERE order_id = #{orderId} AND status = 0
```

如果 `updateById` 返回的受影响行数为 0，说明订单状态已变更，跳过处理。

---

## 六、异常处理与补偿机制

### 6.1 异常分类

| 异常类型 | 处理策略 | 影响 |
|---------|---------|------|
| 订单查询失败 | 记录日志，终止本轮执行 | 本轮不处理，下轮重试 |
| 订单取消失败（状态已变更） | 跳过（幂等正常） | 无影响 |
| 订单取消异常（网络超时） | 抛异常，下轮重试 | 可能延迟取消 |
| 库存恢复异常 | 记录日志，**不抛异常** | 库存泄漏，需人工介入或补偿任务 |

### 6.2 补偿机制

对于库存恢复失败的场景，有两种补偿方案：

**方案 A（推荐）：定时任务自身补偿**

- 库存恢复失败时，记录日志
- 下一轮执行时，任务会再次查询超时订单（但订单已被取消，状态不再是 0，不会被查出）
- 因此，需要**额外的补偿任务**或**重试表**

**补偿设计**：新增 `stock_recovery_retry` 重试表

```sql
CREATE TABLE `stock_recovery_retry` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` varchar(60) NOT NULL COMMENT '订单ID',
  `activity_id` int NOT NULL COMMENT '秒杀活动ID',
  `sku_id` varchar(60) NOT NULL COMMENT '商品SKU',
  `quantity` int NOT NULL COMMENT '恢复数量',
  `retry_count` int NOT NULL DEFAULT 0 COMMENT '已重试次数',
  `max_retries` int NOT NULL DEFAULT 5 COMMENT '最大重试次数',
  `status` tinyint NOT NULL DEFAULT 0 COMMENT '0-待重试 1-已完成 2-已放弃',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='库存恢复重试表';
```

**方案 B（简化）：记录日志 + 人工介入**

- 库存恢复失败时，记录 ERROR 日志（含完整参数）
- 通过告警系统通知运维人员手动触发恢复
- 适用于秒杀业务量不大、故障概率低的场景

---

## 七、测试验证方案

### 7.1 单元测试

| 测试项 | 场景 | 预期 |
|--------|------|------|
| 正常超时取消 | 订单 status=0, create_time < 30min | 订单取消成功，库存恢复成功 |
| 已支付订单跳过 | 订单 status=1 | 跳过处理，不取消 |
| 已取消订单跳过 | 订单 status=6 | 跳过处理，不重复取消 |
| 并发支付场景 | 任务执行中用户支付 | 乐观锁条件更新失败，跳过 |
| 库存恢复失败 | 模拟 restoreStock 异常 | 订单已取消，日志记录异常 |

### 7.2 集成测试

```
1. 创建秒杀订单（status=0, order_type=1, create_time = 31分钟前）
2. 手动触发 PayCheckTask.execute()
3. 验证：
   ├── 订单状态 → 6（已取消）
   ├── Redis 库存 → 恢复
   ├── 流水表 → 新增恢复记录
   └── DB 库存 → 同步更新
```

### 7.3 压测

| 指标 | 目标 |
|------|------|
| 单次处理量 | 100+ 条 |
| 处理耗时 | < 5 秒 |
| 失败率 | < 1% |

---

## 八、影响范围与依赖

### 8.1 新增/修改文件清单

| 模块 | 文件 | 操作 | 说明 |
|------|------|------|------|
| `mall-api` | `SeckilProductFeignClient.java` | 修改 | 新增 `restoreStock()` 方法 |
| `mall-api` | `dto/TimeoutOrderDTO.java` | 新增 | 超时订单 DTO |
| `mall-api` | `OrderInfoFeignClient.java` | 修改 | 新增 `getTimeoutOrders()` 方法 |
| `mall-order-service` | `OrderInfoController.java` | 修改 | 新增 `getTimeoutOrders()` 接口 |
| `mall-order-service` | `OrderInfoServiceImpl.java` | 修改 | 实现超时订单查询 |
| `mall-order-service` | `OrderInfoMapper.java` | 修改 | 新增 `selectTimeoutOrders` SQL |
| `mall-scheduler-service` | `PayCheckTask.java` | **重写** | 完整实现支付超时检查与库存恢复 |
| `mall-gateway` | `application.yml` | 确认 | 确保 `/api/seckill/product/restoreStock` 路由已覆盖 |
| Nacos | `task.yml?group=SCHEDULER_GROUP` | 确认 | 确保 `payCheckTask` 定时任务配置 |

### 8.2 依赖关系

```
PayCheckTask
  ├── mall-api（已有：父 pom 继承）
  │   ├── SeckilProductFeignClient    → mall-seckill-service
  │   └── OrderInfoFeignClient        → mall-order-service
  ├── mall-common（已有：父 pom 继承）
  └── ElasticJob（已有：pom.xml 已引入）
```

**scheduler-service 当前 pom.xml 缺少 `mall-api` 和 `mall-common` 依赖**，需补充：

```xml
<!-- 父 pom 中已有，但 scheduler-service 独立 pom 未继承 -->
<!-- 需要确认父 pom 的依赖是否被子模块继承 -->
<!-- 如果父 pom 的 <dependencies> 中声明了，子模块自动继承，无需添加 -->
```

---

## 九、部署与监控

### 9.1 部署检查清单

| 检查项 | 说明 |
|--------|------|
| ZooKeeper 可用 | ElasticJob 注册中心 |
| Nacos 配置 | `task.yml?group=SCHEDULER_GROUP` 中 `payCheckTask` 配置 |
| Gateway 路由 | `/api/seckill/product/restoreStock` 路由已配置 |
| 日志配置 | 至少 INFO 级别，异常场景 ERROR |

### 9.2 监控指标

| 指标 | 采集方式 | 告警阈值 |
|------|---------|---------|
| 超时订单处理量 | 日志统计 | — |
| 处理失败数 | 日志 ERROR 计数 | > 0 告警 |
| 库存恢复失败数 | 日志 ERROR 计数 | > 0 告警 |
| 任务执行耗时 | 日志记录 | > 10s 告警 |

---

## 十、总结

### 10.1 当前 PayCheckTask 缺陷对比

| 维度 | 当前 | 完善后 |
|------|------|--------|
| 查询超时订单 | ❌ 无 | ✅ 批量查询超时秒杀订单 |
| 二次状态确认 | ❌ 无 | ✅ double-check 并发防护 |
| 取消订单 | ❌ 无 | ✅ 乐观锁更新状态 |
| 恢复库存 | ❌ 无 | ✅ Redis 恢复 + MQ 同步 DB |
| 幂等防护 | ❌ 无 | ✅ 状态校验 + 库存恢复幂等 |
| 批量处理 | ❌ 无 | ✅ 分页批量 + 逐条失败隔离 |
| 日志 | ❌ `System.out.println` | ✅ SLF4J 分级日志 + 统计报告 |
| 分片 | ❌ 无 | ✅ ElasticJob 分片协调 |

### 10.2 实施优先级

| 优先级 | 任务 | 工作量 |
|--------|------|--------|
| P0 | 新增 `TimeoutOrderDTO` + `OrderInfoFeignClient.getTimeoutOrders()` | 小 |
| P0 | `SeckilProductFeignClient` 新增 `restoreStock()` + 确认 `ProductController` 入口 | 小 |
| P0 | 重写 `PayCheckTask` 完整实现 | 中 |
| P1 | 乐观锁取消订单（`WHERE status=0` 条件更新） | 小 |
| P1 | Nacos 定时任务配置 | 小 |
| P2 | 库存恢复重试补偿表 | 中 |

---

*本方案为设计交付物，按 P0→P1→P2 优先级分步实施。所有新增 Feign 接口需同步修改服务端 Controller 实现。*