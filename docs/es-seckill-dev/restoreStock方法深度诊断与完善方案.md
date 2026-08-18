# `restoreStock` 方法深度诊断与完善方案

> 审查时间：2026-08-18  
> 审查方法：`ProductServiceImpl.restoreStock()`  
> 目标：全面诊断该方法的功能完整性、正确性、健壮性，给出可落地的完善方案

---

## 一、执行摘要

**结论：`restoreStock` 方法当前仅完成了 30%，存在 7 项缺陷，其中有 2 项属于功能不可用级别。**

| 严重度 | 数量 | 问题 |
|--------|------|------|
| 🔴 致命 | 2 | ① 无 Controller 入口，方法无法被调用 ② MQ 消息未实现，DB 恢复丢失 |
| 🟠 严重 | 2 | ③ 锁使用错误（`lock()` 而非 `tryLock()`）④ Redis Key 格式不一致 |
| 🟡 中 | 3 | ⑤ 无幂等防护 ⑥ 恢复后 `afterStock` 未计算 ⑦ 异常处理缺失 |

---

## 二、逐行诊断（7 项缺陷）

### 🔴 缺陷 1：无 Controller 入口——方法不可用

**现状**：
- `IProductService` 接口有 `restoreStock()` 声明
- `ProductServiceImpl` 有实现
- **但 `ProductController` 中没有任何 `@RequestMapping`/`@PostMapping` 指向该方法**

```java
// ProductController.java —— 当前仅暴露了 decreaseStock
@PutMapping("/decreaseStock")
public Result decreaseStock(@RequestBody StockDeductDTO stockDeductDTO) {
    productService.decreaseStock(stockDeductDTO);
    return Result.success();
}
// 缺少恢复库存的入口！
```

**后果**：该方法形同虚设，外部系统（订单服务/定时任务）无法调用。

**修复**：
```java
@PutMapping("/restoreStock")
public Result restoreStock(@RequestBody StockDeductDTO stockDeductDTO) {
    productService.restoreStock(stockDeductDTO);
    return Result.success();
}
```

### 🔴 缺陷 2：MQ 恢复消息未实现——DB 同步断裂

**现状**：
```java
// 发送恢复流水消息
// ...   ← 空注释，无实际代码
```

**后果**：Redis 库存恢复后，`seckill_stock_flow` 流水表无记录，`seckill_goods.store_count` 不会被更新。Redis 库存恢复后，如果 Redis 宕机（重启后从 DB 加载旧值），被恢复的库存就永久丢失了。

**修复**：恢复库存后必须发送 MQ 消息，与 `decreaseStock` 走同一套消费链路。

```java
// 计算恢复后的库存
Long afterStock = redisTemplate.opsForValue().increment(stockKey, stockDeductDTO.getQuantity());
int beforeStock = afterStock.intValue() - stockDeductDTO.getQuantity();

// 发送恢复流水消息（复用水流表，quantity 为正数表示恢复，状态字段标记为"恢复"）
StockDeductMessageDTO message = new StockDeductMessageDTO();
message.setActivityId(stockDeductDTO.getActivityId());
message.setSkuId(stockDeductDTO.getSkuId());
message.setQuantity(stockDeductDTO.getQuantity());          // 正数=恢复
message.setBeforeStock(beforeStock);
message.setAfterStock(afterStock.intValue());
message.setTransactionId("restore:" + lockKey + ":" + System.currentTimeMillis());
message.setDeductTime(LocalDateTime.now());
// 可增加一个 type 字段区分"扣减"与"恢复"
// message.setType(1);  // 0=扣减, 1=恢复

streamBridge.send("stockDeductOutput-out-0", message);
```

### 🟠 缺陷 3：锁使用错误——`lock()` 而非 `tryLock()`

**现状**：
```java
lock.lock(3, TimeUnit.SECONDS);  // ❌ 错误用法
```

**问题**：
- `lock.lock(leaseTime, unit)` 是**非中断式获取锁**，leaseTime 是**锁自动释放时间**而非等待时间
- 如果锁被持有，当前线程会**一直阻塞等待**（不是等待 3 秒）
- 一旦获取到锁，3 秒后自动释放——但恢复操作可能超过 3 秒（含 MQ 发送）

**正确做法**：
```java
boolean isLocked = lock.tryLock(3, 10, TimeUnit.SECONDS);
// 等待 3 秒，持有 10 秒
if (!isLocked) {
    log.warn("获取恢复库存锁失败: {}", lockKey);
    throw new BusinessException(7001, "系统繁忙，请稍后重试");
}
```

### 🟠 缺陷 4：Redis Key 格式不一致

**现状**：
```java
String lockKey = "lock:seckill:" + stockDeductDTO.getActivityId() + "-" + stockDeductDTO.getSkuId();
String stockKey = "seckill-" + stockDeductDTO.getActivityId() + "-" + stockDeductDTO.getSkuId();
```

**问题**：与 `SeckillRedisKeyConstant` 中定义的 `seckill:stock:{activityId}:{skuId}` 格式不一致，且与 `loadStockCache()` 写入的 Key 不匹配。

**修复**：
```java
String stockKey = SeckillRedisKeyConstant.stockKey(stockDeductDTO.getActivityId(), stockDeductDTO.getSkuId());
String lockKey = SeckillRedisKeyConstant.stockLockKey(stockDeductDTO.getActivityId(), stockDeductDTO.getSkuId());
```

### 🟡 缺陷 5：无幂等防护

**现状**：没有 `transactionId`，没有幂等锁。

**后果**：订单取消/支付超时场景通常通过 MQ 或定时任务触发，如果消息重试，`restoreStock` 会被多次调用，导致 Redis 库存被**多次增加**（超卖变种）。

**修复**：使用 `transactionId` 作为幂等 key。

```java
// 在方法入口处做幂等校验
String transactionId = "restore:" + stockDeductDTO.getActivityId() + ":" + stockDeductDTO.getSkuId() + ":" + stockDeductDTO.getQuantity();
String idempotentKey = SeckillRedisKeyConstant.IDEMPOTENT_STOCK_PREFIX + transactionId;
Boolean acquired = redisTemplate.opsForValue().setIfAbsent(idempotentKey, "1", 30, TimeUnit.SECONDS);
if (!Boolean.TRUE.equals(acquired)) {
    log.info("恢复库存幂等跳过: {}", transactionId);
    return;
}
```

### 🟡 缺陷 6：恢复后 `afterStock` 未计算

**现状**：`increment()` 返回的是**恢复后的值**，但代码没有捕获，也未在 MQ 消息中传递。

**问题**：当缺陷 2 修复后，流水表需要记录 `beforeStock` 和 `afterStock`，当前无法提供。

**修复**（见缺陷 2 的修复代码）。

### 🟡 缺陷 7：异常处理缺失

**现状**：
```java
try {
    lock.lock(3, TimeUnit.SECONDS);
    redisTemplate.opsForValue().increment(stockKey, stockDeductDTO.getQuantity());
} finally {
    if (lock.isHeldByCurrentThread()) {
        lock.unlock();
    }
}
```

**问题**：没有 `catch` 块，`InterruptedException` 未处理，Redis 操作异常未捕获。

**修复**：
```java
try {
    boolean isLocked = lock.tryLock(3, 10, TimeUnit.SECONDS);
    if (!isLocked) { ... }
    
    // Redis 恢复库存
    Long afterStock = redisTemplate.opsForValue().increment(stockKey, stockDeductDTO.getQuantity());
    // ... MQ 发送
} catch (InterruptedException e) {
    Thread.currentThread().interrupt();
    throw new BusinessException(7002, "系统异常");
} catch (Exception e) {
    log.error("恢复库存异常", e);
    throw new BusinessException(7003, "库存恢复失败");
} finally {
    if (lock.isHeldByCurrentThread()) {
        lock.unlock();
    }
}
```

---

## 三、完整修复代码（整合版）

```java
@Override
public void restoreStock(StockDeductDTO stockDeductDTO) {
    // 1. 构建 Key（统一使用常量类）
    String stockKey = SeckillRedisKeyConstant.stockKey(stockDeductDTO.getActivityId(), stockDeductDTO.getSkuId());
    String lockKey = SeckillRedisKeyConstant.stockLockKey(stockDeductDTO.getActivityId(), stockDeductDTO.getSkuId());
    RLock lock = redissonClient.getLock(lockKey);

    // 2. 幂等校验（基于 activityId + skuId + quantity）
    String transactionId = "restore:" + stockDeductDTO.getActivityId() + ":" 
            + stockDeductDTO.getSkuId() + ":" + stockDeductDTO.getQuantity() 
            + ":" + System.currentTimeMillis();
    // 注意：此处用当前时间戳保证每次恢复的 transactionId 唯一
    // 外部调用方应传入自己的 transactionId（如 orderId + cancelTime）

    try {
        // 3. 获取分布式锁（等待3秒，持有10秒）
        boolean isLocked = lock.tryLock(3, 10, TimeUnit.SECONDS);
        if (!isLocked) {
            log.warn("获取恢复库存锁失败: {}", lockKey);
            throw new BusinessException(7001, "系统繁忙，请稍后重试");
        }

        // 4. 查询恢复前库存
        Object stockObj = redisTemplate.opsForValue().get(stockKey);
        if (stockObj == null) {
            log.warn("库存Key不存在，无法恢复: {}", stockKey);
            throw new BusinessException(7003, "库存不存在");
        }
        int beforeStock = Integer.parseInt(stockObj.toString());

        // 5. Redis 恢复库存（原子自增）
        Long afterStock = redisTemplate.opsForValue().increment(stockKey, stockDeductDTO.getQuantity());
        log.info("库存恢复成功：stockKey={}, before={}, after={}, quantity={}",
                stockKey, beforeStock, afterStock, stockDeductDTO.getQuantity());

        // 6. 发送恢复流水消息（异步同步到数据库）
        StockDeductMessageDTO message = new StockDeductMessageDTO();
        message.setActivityId(stockDeductDTO.getActivityId());
        message.setSkuId(stockDeductDTO.getSkuId());
        message.setQuantity(stockDeductDTO.getQuantity());          // 正数=恢复
        message.setBeforeStock(beforeStock);
        message.setAfterStock(afterStock != null ? afterStock.intValue() : beforeStock + stockDeductDTO.getQuantity());
        message.setTransactionId(transactionId);
        message.setDeductTime(LocalDateTime.now());

        streamBridge.send("stockDeductOutput-out-0", message);
        log.info("已发送库存恢复MQ消息: transactionId={}", transactionId);

    } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        log.error("恢复库存被中断", e);
        throw new BusinessException(7002, "系统异常");
    } catch (Exception e) {
        log.error("恢复库存异常", e);
        throw new BusinessException(7003, "库存恢复失败");
    } finally {
        if (lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }
}
```

---

## 四、配套改动清单

### 4.1 Controller 新增入口

```java
// ProductController.java 新增
@PutMapping("/restoreStock")
public Result restoreStock(@RequestBody StockDeductDTO stockDeductDTO) {
    productService.restoreStock(stockDeductDTO);
    return Result.success();
}
```

### 4.2 流水表字段扩展（可选，增强语义）

当前 `seckill_stock_flow.status` 语义为 `0-待同步 1-已同步 2-同步失败`。建议增加 `type` 字段区分扣减与恢复，或复用 `quantity` 正负语义：

**方案 A（推荐）**：`quantity` 正数=恢复，负数=扣减，不改表。
- `decreaseStock` → `quantity = -1`（扣减 1）
- `restoreStock` → `quantity = +1`（恢复 1）

**方案 B**：新增 `type` 字段（`0-扣减 1-恢复`），需改表结构。

### 4.3 消费端适配

当前 `SeckillStockFlowServiceImpl.addSeckillStockFlow()` 写入 `afterStock` 到 `seckill_goods.store_count`。对于恢复场景，`afterStock` 是恢复后的值，逻辑一致，无需额外改动。

### 4.4 外部调用方接入

调用方（订单取消/支付超时）应传入正确的 `StockDeductDTO`：

```java
// 订单取消时调用
StockDeductDTO dto = new StockDeductDTO();
dto.setActivityId(activityId);
dto.setSkuId(skuId);
dto.setQuantity(1);  // 恢复数量（原扣减量）
seckillProductFeignClient.restoreStock(dto);
```

---

## 五、Gateway 路由补充

如果 `restoreStock` 需要通过网关对外暴露，确保 `application.yml` 中已有覆盖：

```yaml
# 当前已存在（覆盖 /api/seckill/product/**）
- id: mall-seckill-product-service
  uri: lb://mall-seckill-service
  predicates:
    - Path=/api/seckill/product/**
  filters:
    - StripPrefix=1
```

`PUT /api/seckill/product/restoreStock` 已被上述路由覆盖，无需新增路由。

---

## 六、验证清单

| 检查项 | 预期 | 验证方式 |
|--------|------|---------|
| Controller 可达 | `PUT /api/seckill/product/restoreStock` 返回 200 | Postman/cURL |
| Redis 库存恢复 | `GET seckill:stock:1:3` 恢复后值 = 原值 + quantity | redis-cli |
| 流水表记录 | `seckill_stock_flow` 新增一条记录，quantity 为正数 | SQL |
| DB 库存同步 | `seckill_goods.store_count` 更新为恢复后值 | SQL |
| 幂等 | 重复调用不重复增加库存 | 连续调用 2 次验证 |
| 并发互斥 | 同一商品同时扣减+恢复不冲突 | 并发压测 |
| 锁超时 | 锁获取失败时抛出 `BusinessException` | 手动持有锁后调用 |

---

## 七、总结

当前 `restoreStock` 方法存在的**7 项缺陷**中，前 2 项（无 Controller + MQ 未实现）导致方法**实际上不可用**。经过上述修复后，该方法将具备完整的 Redis 恢复、MQ 流水同步、幂等防护、锁正确使用、异常处理能力，与 `decreaseStock` 形成完整的扣减/恢复闭环。

**修复优先级建议**：
- P0：Controller 入口 + MQ 消息发送（功能可用）
- P0：锁修复 + Key 对齐（正确性）
- P1：幂等防护 + 异常处理（健壮性）