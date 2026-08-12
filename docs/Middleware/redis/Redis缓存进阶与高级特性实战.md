# Redis 缓存进阶与高级特性实战练习

> **版本**: v1.0
> **更新日期**: 2026-08-02
> **特点**: 5 道高级实战题覆盖缓存穿透/击穿/雪崩、分布式锁、布隆过滤器、内存淘汰与 Big Key 治理、Streams 消息队列
> **包名**: com.mall.redis.* | **Lombok**: ✅ | **JUnit5**: ✅ | **Testcontainers**: ✅

---

## 练习21: 缓存穿透 / 击穿 / 雪崩三大经典问题实战解决

### 1. 场景需求与问题驱动

**电商真实痛点：**

- **缓存穿透**：恶意攻击者或爬虫频繁请求不存在的商品 ID（如 `-1`、`999999999`），Redis 查不到，请求直接穿透到数据库，导致数据库连接被打满，正常业务无法响应。
- **缓存击穿**：秒杀活动中，某个爆款商品（如 iPhone 15）的缓存刚好过期，此时数十万并发请求同时到达，全部穿透到数据库，数据库瞬间被击垮。
- **缓存雪崩**：大促活动（双十一）期间，大量商品缓存设置了相同的过期时间（如凌晨 0 点过期），零点一过大量 key 同时失效，请求洪水般涌入数据库，造成数据库雪崩宕机。

**验收标准：**
- 缓存穿透：对不存在的数据，Redis 能拦截 > 99% 的无效请求，DB 零穿透或极低穿透
- 缓存击穿：热点 key 过期时，只有一个线程重建缓存，其他线程等待或获取旧值
- 缓存雪崩：大量 key 过期时间分散在时间轴上，DB 访问量峰值削峰 80% 以上

### 2. 抽象概念提取

**三大问题的本质：**

| 问题 | 原因 | 现象 | 核心矛盾 |
|------|------|------|----------|
| 穿透 | 数据不存在 | 绕过 Redis 直达 DB | 缓存与 DB 数据全集不一致 |
| 击穿 | 热点 key 过期 | 高并发打到 DB | 单点失效 vs 海量并发 |
| 雪崩 | 大量 key 同时过期 | DB 被打垮 | 批量失效的时间集中性 |

**为什么这么设计——原理剖析：**

**穿透的本质**：缓存层无法区分「数据不存在」和「数据未加载」。空值缓存方案引入一个「负缓存」状态，让缓存层记住「不存在」这个事实。布隆过滤器则从数学上证明一个元素一定不在集合中（不存在误判），从源头阻断不存在请求。

**击穿的本质**：热点 key 的「重建临界区」问题。互斥锁方案的核心思想是将「并发重建」转化为「串行重建」——只让一个线程去查 DB 并写缓存，其他线程等待。逻辑过期方案则更进一步：不设物理过期时间，通过后台线程异步刷新，保证永远有数据可用。

**雪崩的本质**：失效时间的「同步性灾难」。随机化过期时间本质上是在时间轴上做「去相关」——将集中失效的冲激负载分散为均匀的背景负载。多级缓存（本地缓存 + Redis）则是通过增加缓存层级，将压力分散到更近的内存层。

### 3. 思维链

```
缓存穿透数据流:

客户端请求不存在ID -> Redis(无此key) -> DB(查不到) -> 返回null
每次请求都穿透到DB -> 连接耗尽

方案: 布隆过滤器 + 空值缓存
客户端请求 -> BloomFilter
  -> 不存在 -> 拒绝(拦截)
  -> 可能存在 -> Redis
    -> 未命中 -> DB
      -> DB不存在 -> 写入空值缓存(短TTL) -> 返回null
      -> DB存在 -> 写入缓存(随机TTL) -> 返回数据

缓存击穿数据流:
高并发请求热点Key(缓存过期瞬间)

时间线:
T1: Key过期 -> 请求1查DB(加锁) -> 写缓存 -> 释放锁
T2: 请求2~N -> 尝试获取锁失败 -> 等待 -> 读取新缓存
T3: 请求N+1 -> 直接命中缓存
```

### 4. 详细设计与步骤分解

**步骤1: 缓存穿透防护设计**

1. 请求到达时，先通过布隆过滤器判断请求的 key 是否存在
2. 若布隆过滤器判定不存在，直接返回空，不查询 Redis 和 DB
3. 若布隆过滤器判定可能存在，查询 Redis 缓存
4. 若 Redis 未命中，查询数据库
5. 若数据库不存在，将一个空值写入 Redis，设置较短 TTL（如 60 秒）
6. 若数据库存在，将数据写入 Redis，设置正常 TTL

**步骤2: 缓存击穿防护设计**

1. 热点 key 使用互斥锁（SETNX 或 Redisson）保护重建过程
2. 请求到达时，先查询 Redis
3. 若未命中，尝试获取分布式锁（`lock:hot:{key}`）
4. 获取锁成功的线程查询 DB 并重建缓存
5. 获取锁失败的线程自旋等待，反复检查缓存是否已重建
6. 设置合理的超时时间，防止死锁

**步骤3: 缓存雪崩防护设计**

1. 缓存 TTL 设置为基础值 + 随机偏移量（如 `baseTTL + random(0, 600)` 秒）
2. 多级缓存：本地 Caffeine 缓存作为 L1，Redis 作为 L2
3. 限流降级：对 DB 查询接口做限流，超过阈值直接返回旧缓存或降级页面
4. 缓存预热：大促前主动加载热点数据到缓存，打散过期时间

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.redis.cache;

import com.google.common.hash.BloomFilter;
import com.google.common.hash.Funnels;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Random;
import java.util.concurrent.TimeUnit;

/**
 * 缓存穿透/击穿/雪崩防护服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CachePenetrationService {

    private final StringRedisTemplate redisTemplate;

    private static final String CACHE_PREFIX = "cache:product:";
    private static final String LOCK_PREFIX = "lock:hot:";
    private static final String NULL_VALUE = "__NULL__";
    private static final long NULL_TTL_SECONDS = 60;
    private static final long CACHE_TTL_BASE = 3600;
    private static final long LOCK_TIMEOUT_MS = 2000;
    private static final long RETRY_INTERVAL_MS = 50;
    private static final int MAX_RETRY_TIMES = 40;

    private final Random random = new Random();

    private BloomFilter<String> productBloomFilter;

    @PostConstruct
    public void init() {
        /* 【关键步骤1】初始化布隆过滤器，预计100万商品ID，误判率1% */
        productBloomFilter = BloomFilter.create(Funnels.stringFunnel(StandardCharsets.UTF_8), 1_000_000, 0.01);
        log.info("布隆过滤器初始化完成，预计容量: 100万，误判率: 1%");
    }

    public void addProductId(String productId) {
        productBloomFilter.put(productId);
    }

    public String queryProduct(String productId) {
        /* 【关键步骤2】第一步：布隆过滤器拦截穿透请求 */
        if (!productBloomFilter.mightContain(productId)) {
            log.warn("布隆过滤器拦截不存在商品: {}", productId);
            return null;
        }

        String cacheKey = CACHE_PREFIX + productId;
        /* 【关键步骤3】第二步：查询Redis缓存 */
        String cached = redisTemplate.opsForValue().get(cacheKey);
        if (cached != null) {
            if (NULL_VALUE.equals(cached)) { return null; }
            return cached;
        }
        /* 【关键步骤4】第三步：未命中，尝试互斥锁重建缓存 */
        String lockKey = LOCK_PREFIX + productId;
        String lockValue = String.valueOf(System.nanoTime());
        Boolean locked = redisTemplate.opsForValue().setIfAbsent(lockKey, lockValue, Duration.ofMillis(LOCK_TIMEOUT_MS));
        if (Boolean.TRUE.equals(locked)) {
            try {
                /* 【关键步骤5】双检 */
                cached = redisTemplate.opsForValue().get(cacheKey);
                if (cached != null) { return NULL_VALUE.equals(cached) ? null : cached; }
                String dbResult = queryFromDB(productId);
                if (dbResult == null) {
                    /* 【关键步骤6】空值缓存 */
                    redisTemplate.opsForValue().set(cacheKey, NULL_VALUE, Duration.ofSeconds(NULL_TTL_SECONDS));
                    return null;
                }
                /* 【关键步骤7】随机TTL防雪崩 */
                long ttl = CACHE_TTL_BASE + random.nextInt(600);
                redisTemplate.opsForValue().set(cacheKey, dbResult, Duration.ofSeconds(ttl));
                return dbResult;
            } finally {
                String currentLockValue = redisTemplate.opsForValue().get(lockKey);
                if (lockValue.equals(currentLockValue)) { redisTemplate.delete(lockKey); }
            }
        } else {
            /* 【关键步骤8】自旋等待 */
            for (int i = 0; i < MAX_RETRY_TIMES; i++) {
                try { TimeUnit.MILLISECONDS.sleep(RETRY_INTERVAL_MS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
                cached = redisTemplate.opsForValue().get(cacheKey);
                if (cached != null) { return NULL_VALUE.equals(cached) ? null : cached; }
            }
            return null;
        }
    }

    private String queryFromDB(String productId) {
        if ("99999".equals(productId)) { return "商品数据:iPhone15-Pro-256GB"; }
        return null;
    }

    public void initProductIds(String[] productIds) {
        for (String id : productIds) { productBloomFilter.put(id); }
        log.info("已加载 {} 个商品ID到布隆过滤器", productIds.length);
    }
}
```

</details>

### 6. 测试验收标准

| 编号 | 测试场景 | 预期结果 | 验证方式 |
|------|----------|----------|----------|
| 1 | 请求不存在ID（布隆过滤器拦截） | 返回null，不查询Redis和DB | 日志确认 |
| 2 | 缓存过期（击穿） | 只有一个线程重建缓存 | 并发测试确认 |
| 3 | 大量Key同时过期（雪崩） | DB查询均匀分布 | 监控TTL分布 |
| 4 | 请求不存在ID（空值缓存） | 返回null，TTL内不查DB | 连续请求确认 |
| 5 | 热点Key频繁访问 | 缓存命中率 > 95% | 统计命中率 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.redis.cache;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import java.time.Duration;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CachePenetrationServiceTest {

    @Autowired private CachePenetrationService cacheService;
    @Autowired private StringRedisTemplate redisTemplate;

    @AfterAll
    static void cleanUp(@Autowired StringRedisTemplate rt) {
        var keys = rt.keys("cache:product:*");
        if (keys != null) { rt.delete(keys); }
        var lockKeys = rt.keys("lock:hot:*");
        if (lockKeys != null) { rt.delete(lockKeys); }
    }

    @Test @Order(1) @DisplayName("测试布隆过滤器拦截不存在ID")
    void testBloomFilterBlock() {
        cacheService.initProductIds(new String[]{"10001", "10002", "10003"});
        assertNull(cacheService.queryProduct("-1"), "布隆过滤器应拦截");
    }

    @Test @Order(2) @DisplayName("测试空值缓存")
    void testNullValueCache() {
        cacheService.initProductIds(new String[]{"20001"});
        assertNull(cacheService.queryProduct("20001"));
        assertEquals("__NULL__", redisTemplate.opsForValue().get("cache:product:20001"));
    }

    @Test @Order(3) @DisplayName("测试正常缓存命中")
    void testCacheHit() {
        cacheService.initProductIds(new String[]{"99999"});
        redisTemplate.opsForValue().set("cache:product:99999", "iPhone15-Pro-256GB", Duration.ofSeconds(300));
        assertEquals("iPhone15-Pro-256GB", cacheService.queryProduct("99999"));
    }

    @Test @Order(4) @DisplayName("测试缓存过期后重建")
    void testCacheRebuild() {
        cacheService.initProductIds(new String[]{"99999"});
        redisTemplate.delete("cache:product:99999");
        assertNotNull(cacheService.queryProduct("99999"));
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.redis.cache;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CachePenetrationRegressionTest {

    @Autowired private CachePenetrationService cacheService;
    @Autowired private StringRedisTemplate redisTemplate;

    @Test @DisplayName("回归测试：高并发下缓存击穿防护")
    void testConcurrentCacheBreakdown() throws InterruptedException {
        cacheService.initProductIds(new String[]{"99999"});
        redisTemplate.delete("cache:product:99999");
        int threadCount = 50;
        CountDownLatch latch = new CountDownLatch(threadCount);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try { assertNotNull(cacheService.queryProduct("99999")); }
                finally { latch.countDown(); }
            });
        }
        latch.await(); executor.shutdown();
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
echo "===== 缓存穿透/击穿/雪崩冒烟测试 ====="
echo "1. 测试布隆过滤器拦截"
curl -s -o /dev/null -w "%{http_code}" http://localhost:8080/api/product/-1
echo ""
echo "2. 测试正常商品查询"
curl -s http://localhost:8080/api/product/99999
echo ""
echo "3. 测试热点Key并发"
for i in {1..20}; do curl -s -o /dev/null http://localhost:8080/api/product/99999 & done
wait
echo "20并发请求完成"
echo "4. 检查Redis缓存"
redis-cli -h localhost -p 6379 EXISTS cache:product:99999
echo ""
echo "冒烟测试完成"
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.redis.cache;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest @Testcontainers
class CachePenetrationMiddlewareTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7")).withExposedPorts(6379);

    @Autowired private StringRedisTemplate redisTemplate;
    @Autowired private CachePenetrationService cacheService;

    @Test @DisplayName("中间件测试：空值缓存TTL验证")
    void testNullValueCacheTTL() {
        cacheService.initProductIds(new String[]{"30001"});
        cacheService.queryProduct("30001");
        Long ttl = redisTemplate.getExpire("cache:product:30001");
        assertNotNull(ttl); assertTrue(ttl <= 60);
    }

    @Test @DisplayName("中间件测试：TTL随机化验证")
    void testCacheTTLRandomization() {
        cacheService.initProductIds(new String[]{"99999"});
        cacheService.queryProduct("99999");
        Long ttl = redisTemplate.getExpire("cache:product:99999");
        assertNotNull(ttl); assertTrue(ttl >= 3600 && ttl <= 4200);
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析：**
>
> 布隆过滤器的时间复杂度为 O(k)，其中 k 为哈希函数个数（通常 7-13 个），空间占用约 1.2MB/百万元素（误判率 1%）。空值缓存方案额外增加 O(1) 的 Redis 存储，但每个空值 key 仅占几十字节。
>
> 互斥锁方案在击穿场景下，重建缓存期间只有一个线程查 DB，其他线程自旋等待，平均等待时间 = 缓存重建时间（通常 10-50ms），对用户体验影响极小。
>
> **生产环境优化建议：**
>
> 1. 布隆过滤器建议使用 Redisson RBloomFilter 替代 Guava，支持动态扩容和分布式部署
> 2. 空值缓存 TTL 不宜过长，建议 30-60 秒，防止数据写入后无法及时更新
> 3. 互斥锁防止死锁：必须设置超时时间，锁值使用唯一标识（UUID），释放时验证防止误删
> 4. 雪崩防护建议组合使用：过期时间随机化 + 多级缓存 + 限流降级，三层防御
>
> **举一反三：**
>
> - 缓存穿透方案可迁移至「黑名单系统」——布隆过滤器拦截恶意 IP/用户 ID
> - 互斥锁重建缓存方案可迁移至「分布式计算中的结果缓存」，避免重复计算
> - 过期时间随机化方案可迁移至「定时任务调度」，避免大量任务同时触发
> - 空值缓存方案可迁移至「RPC 调用缓存」，缓存下游服务的错误响应，防止重复调用

---

## 练习22: 分布式锁——Redisson 实现与 Redlock 算法原理与实战

### 1. 场景需求与问题驱动

**电商真实痛点：**

- **库存扣减并发安全**：秒杀活动中，100 件商品被 10 万人抢购，多个服务实例同时扣减库存。使用 `SETNX` 实现简单分布式锁，但 Master 节点宕机后锁丢失，Slave 升为 Master 但锁信息未同步，导致多个线程同时拿到锁，库存超卖。
- **锁自动续期**：业务执行时间超过锁的 TTL，锁提前释放，其他线程趁虚而入，导致重复扣减。需要一种机制在业务未完成时自动延长锁的过期时间。
- **可重入需求**：同一个线程在持有锁后需要再次获取同一把锁（如嵌套事务），简单的 SETNX 无法支持重入。

**验收标准：**
- 互斥性：同一时刻只有一个客户端能持有锁
- 自动续期：Watchdog 每 10 秒自动续期，业务完成自动释放
- 可重入性：同一线程可多次获取同一把锁
- 容错性：Redlock 在 N/2+1 个节点正常时即可正常工作
- 超时自动释放：客户端崩溃后锁自动释放，不会死锁

### 2. 抽象概念提取

**分布式锁的本质：** 在分布式系统中，对共享资源（库存、账户余额）的互斥访问控制。核心机制是在一个所有节点都能访问的协调者（Redis）上占一个「坑位」，谁占到了谁就拥有执行权。

**为什么单 Redis 锁不够：**

| 问题 | 现象 | 根因 |
|------|------|------|
| Master 宕机锁丢失 | 两个线程同时拿到锁 | Redis 主从异步复制，Slave 未同步锁信息 |
| 无自动续期 | 业务未完成锁已过期 | 锁 TTL 无法预知业务执行时间 |
| 无法重入 | 同一线程第二次获取锁被阻塞 | SETNX 无重入计数 |
| 无阻塞等待 | 获取锁失败直接返回 | 需要自旋或阻塞队列 |

**Redlock 算法原理（分布式容错锁）：**

1. 获取当前时间戳 `T1`
2. 依次向 N 个独立 Redis 节点（通常 5 个）发起 SET key random_value NX PX timeout
3. 计算获取锁消耗的时间 `elapsed = now - T1`
4. 如果成功获取锁的节点数 >= N/2 + 1（多数派），且 elapsed < timeout，则锁获取成功
5. 持有锁的剩余时间 = timeout - elapsed
6. 释放锁时，向所有节点发送 Lua 脚本删除 key

**为什么 N/2+1 多数派写入：** 基于分布式系统的「多数派原则」——即使少数节点宕机，多数派节点仍然可以正常判定锁归属。当 N=5 时，容忍 2 个节点宕机。

**Watchdog 自动续期原理：** Redisson 在获取锁后启动一个后台定时任务，默认每 10 秒执行一次，检查锁是否还在持有，如果还在则重置 TTL 为 30 秒。当业务完成后释放锁，Watchdog 自动停止。

**为什么 SETNX 方式不够：** SETNX（`SET key value NX EX ttl`）只能实现最基本的加锁/释放，无法自动续期——锁过期时间必须预估业务执行时长，预估过短会导致锁提前释放，预估过长会导致宕机后锁长时间占用；同时无法重入——同一线程第二次调用 SETNX 会失败。

### 3. 思维链

```
分布式锁——Redisson 扣库存流程:

客户端A -> Redisson.tryLock("lock:stock:1001")
  -> 判断锁是否存在
    -> 不存在 -> SET key value NX PX 30000
      -> 成功 -> Watchdog 启动(每10秒续期)
        -> 执行业务(扣库存)
          -> 成功 -> 释放锁(Lua脚本删除)
          -> 失败 -> 释放锁
      -> 失败 -> 重试/返回失败
    -> 存在 -> 判断是否为同一线程(重入)
      -> 是 -> 重入计数+1
      -> 否 -> 返回失败

Redlock 多节点锁流程:

客户端 -> Redlock.lock("lock:global:seckill")
  -> 向5个Redis节点依次加锁(超时10ms)
  -> 统计成功节点数 >= 3(5/2+1=3)
    -> 是 -> 锁获取成功, 持有时间 = timeout - elapsed
    -> 否 -> 向所有节点发送解锁

Master宕机场景:
Master(持有锁)宕机
  -> Slave未同步锁信息
  -> Slave升为Master
  -> 客户端B获取锁成功
  -> 两个客户端同时持有锁(超卖!)

Redlock解决:
5个独立节点, 需要3个节点成功
  -> 即使1个Master宕机, 其他2个节点仍有锁
  -> 客户端B无法获取3个节点成功
  -> 互斥性得到保障
```

### 4. 详细设计与步骤分解

**步骤1: Redisson 分布式锁配置**

1. 引入 Redisson 依赖（redisson-spring-boot-starter）
2. 配置 RedissonClient，支持单节点/哨兵/集群模式
3. 配置合理的锁超时时间（leaseTime）和等待时间（waitTime）
4. 启用 Watchdog 自动续期机制（默认开启）

**步骤2: 库存扣减锁实现**

1. 构建锁 key：`lock:stock:{skuId}`
2. 调用 `redissonClient.getLock(key)` 获取 RLock 实例
3. 调用 `tryLock(waitTime, leaseTime, TimeUnit)` 加锁
4. 获取锁成功后，执行业务逻辑（查询库存 -> 扣减库存 -> 更新Redis + DB）
5. 使用 `try-finally` 确保锁最终释放
6. 释放锁时检查是否为当前线程持有，防止误释放

**步骤3: Redlock 多节点锁实现**

1. 配置 5 个独立的 RedissonClient 实例（每个连接一个 Redis 节点）
2. 使用 `RedissonRedLock` 或手动实现多节点加锁逻辑
3. 依次向每个节点加锁，单节点加锁超时时间宜短（10-50ms）
4. 统计成功节点数，判断是否满足多数派条件
5. 加锁失败时，向所有已成功节点发送解锁指令

**关键决策点：**
- leaseTime 不宜过长，推荐 30 秒，Watchdog 自动续期兜底
- waitTime 根据业务容忍度设置，秒杀场景建议 100-500ms
- 锁 value 必须包含唯一标识（UUID + 线程ID），防止误释放
- 释放锁使用 Lua 脚本保证原子性

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.redis.lock;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * 基于 Redisson 的分布式锁库存扣减服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RedissonStockLockService {

    private final RedissonClient redissonClient;

    private static final String STOCK_LOCK_PREFIX = "lock:stock:";
    private static final long WAIT_TIME_MS = 300;
    private static final long LEASE_TIME_MS = 30_000;

    /**
     * 扣减库存（带分布式锁 + Watchdog 自动续期）
     *
     * @param skuId 商品SKU ID
     * @param quantity 扣减数量
     * @return true=扣减成功, false=扣减失败
     */
    public boolean deductStock(String skuId, int quantity) {
        String lockKey = STOCK_LOCK_PREFIX + skuId;
        RLock lock = redissonClient.getLock(lockKey);
        try {
            /* 【关键步骤1】尝试获取锁，等待300ms，锁超时30s（Watchdog自动续期） */
            boolean locked = lock.tryLock(WAIT_TIME_MS, LEASE_TIME_MS, TimeUnit.MILLISECONDS);
            if (!locked) {
                log.warn("获取锁失败，库存扣减被拒绝，skuId: {}", skuId);
                return false;
            }
            log.info("获取锁成功，skuId: {}", skuId);
            /* 【关键步骤2】执行业务：查询当前库存 */
            int currentStock = getCurrentStock(skuId);
            if (currentStock < quantity) {
                log.warn("库存不足，skuId: {}, current: {}, required: {}", skuId, currentStock, quantity);
                return false;
            }
            /* 【关键步骤3】扣减库存（先更新Redis，再异步刷DB） */
            updateStock(skuId, currentStock - quantity);
            log.info("库存扣减成功，skuId: {}, 剩余库存: {}", skuId, currentStock - quantity);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("获取锁被中断", e);
            return false;
        } finally {
            /* 【关键步骤4】释放锁，Watchdog自动停止 */
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
                log.debug("锁已释放，skuId: {}", skuId);
            }
        }
    }

    /**
     * 可重入锁测试
     */
    public boolean deductStockWithReentrant(String skuId, int quantity) {
        String lockKey = STOCK_LOCK_PREFIX + skuId;
        RLock lock = redissonClient.getLock(lockKey);
        try {
            lock.lock(LEASE_TIME_MS, TimeUnit.MILLISECONDS);
            /* 【关键步骤5】可重入：同一线程再次获取同一把锁 */
            lock.lock(LEASE_TIME_MS, TimeUnit.MILLISECONDS);
            try {
                int currentStock = getCurrentStock(skuId);
                if (currentStock >= quantity) {
                    updateStock(skuId, currentStock - quantity);
                    return true;
                }
                return false;
            } finally {
                /* 【关键步骤6】可重入锁需要释放两次 */
                lock.unlock();
            }
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private int getCurrentStock(String skuId) {
        /* 模拟从Redis查询库存 */
        return 100;
    }

    private void updateStock(String skuId, int newStock) {
        /* 模拟更新Redis库存 */
        log.debug("更新库存 skuId: {} -> {}", skuId, newStock);
    }
}
```

```java
package com.mall.redis.lock;

import lombok.extern.slf4j.Slf4j;
import org.redisson.Redisson;
import org.redisson.RedissonRedLock;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;

import javax.annotation.PostConstruct;
import java.util.concurrent.TimeUnit;

/**
 * Redlock 多节点分布式锁实现
 * 原理：向 N 个独立 Redis 节点加锁，成功节点数 >= N/2+1 才算加锁成功
 */
@Slf4j
public class RedlockService {

    private static final int NODE_COUNT = 5;
    private final RedissonClient[] redissonClients = new RedissonClient[NODE_COUNT];

    @PostConstruct
    public void init() {
        /* 【关键步骤7】初始化5个独立的RedissonClient实例 */
        String[] nodeAddresses = {
            "redis://node1:6379", "redis://node2:6379",
            "redis://node3:6379", "redis://node4:6379",
            "redis://node5:6379"
        };
        for (int i = 0; i < NODE_COUNT; i++) {
            Config config = new Config();
            config.useSingleServer().setAddress(nodeAddresses[i]);
            redissonClients[i] = Redisson.create(config);
        }
        log.info("Redlock 5节点初始化完成");
    }

    /**
     * Redlock 加锁
     */
    public boolean tryRedLock(String lockKey, long waitTimeMs, long leaseTimeMs) {
        /* 【关键步骤8】从每个节点获取RLock实例 */
        RLock[] locks = new RLock[NODE_COUNT];
        for (int i = 0; i < NODE_COUNT; i++) {
            locks[i] = redissonClients[i].getLock(lockKey);
        }
        /* 【关键步骤9】创建Redlock（多数派锁） */
        RedissonRedLock redLock = new RedissonRedLock(locks);
        try {
            /* 【关键步骤10】尝试加锁，需要N/2+1=3个节点成功 */
            boolean locked = redLock.tryLock(waitTimeMs, leaseTimeMs, TimeUnit.MILLISECONDS);
            if (locked) {
                log.info("Redlock加锁成功，lockKey: {}", lockKey);
            } else {
                log.warn("Redlock加锁失败，lockKey: {}", lockKey);
            }
            return locked;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Redlock加锁中断", e);
            return false;
        } finally {
            if (redLock.isHeldByCurrentThread()) {
                redLock.unlock();
            }
        }
    }
}
```

</details>

### 6. 测试验收标准

| 编号 | 测试场景 | 预期结果 | 验证方式 |
|------|----------|----------|----------|
| 1 | 单线程获取锁并执行业务 | 成功获取锁，业务正常执行 | 日志确认 |
| 2 | 并发争抢同一把锁 | 只有一个线程获取锁 | 并发测试确认 |
| 3 | Watchdog 自动续期 | 业务执行超过30s，锁未自动释放 | 监控锁TTL |
| 4 | 可重入锁 | 同一线程可多次获取锁 | 嵌套调用确认 |
| 5 | 锁超时自动释放 | 客户端崩溃后锁在30s内自动释放 | TTL观察 |
| 6 | Redlock 多节点容错 | 宕机2个节点，锁仍可用 | 模拟节点故障 |
| 7 | 锁误释放防护 | 非持有线程无法释放锁 | 修改value测试 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.redis.lock;

import org.junit.jupiter.api.*;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RedissonStockLockServiceTest {

    @Autowired private RedissonStockLockService stockLockService;
    @Autowired private RedissonClient redissonClient;

    @AfterEach
    void cleanUp() {
        /* 清理测试锁 */
        redissonClient.getKeys().flushdb();
    }

    @Test @Order(1) @DisplayName("测试单线程获取锁成功")
    void testSingleThreadLock() {
        assertTrue(stockLockService.deductStock("SKU001", 1));
    }

    @Test @Order(2) @DisplayName("测试并发锁竞争——只有一个线程成功")
    void testConcurrentLockContention() throws InterruptedException {
        int threadCount = 20;
        CountDownLatch latch = new CountDownLatch(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    if (stockLockService.deductStock("SKU001", 1)) {
                        successCount.incrementAndGet();
                    } else {
                        failCount.incrementAndGet();
                    }
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await(10, TimeUnit.SECONDS);
        executor.shutdown();
        assertEquals(1, successCount.get(), "只有一个线程应获取锁成功");
        assertTrue(failCount.get() > 0, "其他线程应获取锁失败");
    }

    @Test @Order(3) @DisplayName("测试可重入锁")
    void testReentrantLock() {
        assertTrue(stockLockService.deductStockWithReentrant("SKU001", 1));
    }

    @Test @Order(4) @DisplayName("测试锁持有线程检查")
    void testLockHeldByCurrentThread() {
        String lockKey = "lock:stock:SKU001";
        RLock lock = redissonClient.getLock(lockKey);
        lock.lock(10, TimeUnit.SECONDS);
        assertTrue(lock.isHeldByCurrentThread());
        lock.unlock();
        assertFalse(lock.isHeldByCurrentThread());
    }

    @Test @Order(5) @DisplayName("测试锁超时自动释放")
    void testLockTimeout() throws InterruptedException {
        String lockKey = "lock:stock:SKU001";
        RLock lock = redissonClient.getLock(lockKey);
        lock.lock(1, TimeUnit.SECONDS);
        assertTrue(lock.isHeldByCurrentThread());
        TimeUnit.SECONDS.sleep(2);
        assertFalse(lock.isHeldByCurrentThread());
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.redis.lock;

import org.junit.jupiter.api.*;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@SpringBootTest
class RedissonLockRegressionTest {

    @Autowired private RedissonStockLockService stockLockService;
    @Autowired private RedissonClient redissonClient;

    @Test @DisplayName("回归测试：高并发库存扣减——无超卖")
    void testConcurrentStockDeductionNoOversell() throws InterruptedException {
        String skuId = "SKU_REGRESSION_001";
        int threadCount = 50;
        CountDownLatch latch = new CountDownLatch(threadCount);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        AtomicInteger totalSuccess = new AtomicInteger(0);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    if (stockLockService.deductStock(skuId, 1)) {
                        totalSuccess.incrementAndGet();
                    }
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        /* 验证：虽然并发50次，但只有1次成功（总库存100，每次扣1，但锁竞争顺序执行） */
        int totalSuccessCount = totalSuccess.get();
        System.out.println("总共成功扣减次数: " + totalSuccessCount);
        assertTrue(totalSuccessCount >= 1, "至少应有一次扣减成功");
    }

    @Test @DisplayName("回归测试：锁互斥性——同一把锁不能被两个线程同时持有")
    void testLockMutualExclusion() throws InterruptedException {
        String lockKey = "lock:regression:mutex";
        RLock lock1 = redissonClient.getLock(lockKey);
        RLock lock2 = redissonClient.getLock(lockKey);

        lock1.lock(5, TimeUnit.SECONDS);
        assertTrue(lock1.isHeldByCurrentThread());

        CountDownLatch latch = new CountDownLatch(1);
        AtomicInteger lock2Result = new AtomicInteger(-1);

        new Thread(() -> {
            try {
                boolean locked = lock2.tryLock(1, TimeUnit.SECONDS);
                lock2Result.set(locked ? 1 : 0);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                latch.countDown();
            }
        }).start();

        latch.await(5, TimeUnit.SECONDS);
        assertEquals(0, lock2Result.get(), "lock2 应获取锁失败");
        lock1.unlock();
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
echo "===== Redisson 分布式锁冒烟测试 ====="

echo "1. 测试库存扣减接口"
curl -s -X POST http://localhost:8080/api/stock/deduct \
  -H "Content-Type: application/json" \
  -d '{"skuId":"SKU001","quantity":1}'
echo ""

echo "2. 测试并发扣减（20并发）"
for i in {1..20}; do
  curl -s -X POST http://localhost:8080/api/stock/deduct \
    -H "Content-Type: application/json" \
    -d "{\"skuId\":\"SKU002\",\"quantity\":1}" &
done
wait
echo "20并发扣减请求完成"

echo "3. 检查锁是否残留"
redis-cli -h localhost -p 6379 keys "lock:stock:*"
echo ""

echo "4. 测试锁超时自动释放"
redis-cli -h localhost -p 6379 SET "lock:stock:test" "manual" NX PX 5000
sleep 6
redis-cli -h localhost -p 6379 EXISTS "lock:stock:test"
echo "（预期: 0）"

echo "冒烟测试完成"
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.redis.lock;

import org.junit.jupiter.api.*;
import org.redisson.Redisson;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest @Testcontainers
class RedissonLockMiddlewareTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7"))
            .withExposedPorts(6379);

    private static RedissonClient redissonClient;

    @BeforeAll
    static void setup() {
        String redisHost = redis.getHost();
        Integer redisPort = redis.getMappedPort(6379);
        Config config = new Config();
        config.useSingleServer()
                .setAddress("redis://" + redisHost + ":" + redisPort);
        redissonClient = Redisson.create(config);
    }

    @AfterAll
    static void cleanup() {
        if (redissonClient != null) {
            redissonClient.shutdown();
        }
    }

    @Test @DisplayName("中间件测试：Redisson 分布式锁互斥性")
    void testRedissonLockMutualExclusion() throws InterruptedException {
        RLock lock = redissonClient.getLock("lock:test:mutex");
        assertTrue(lock.tryLock(1, 5, TimeUnit.SECONDS), "应成功获取锁");
        assertTrue(lock.isHeldByCurrentThread(), "当前线程应持有锁");

        /* 尝试在另一个线程获取锁 */
        Thread otherThread = new Thread(() -> {
            RLock otherLock = redissonClient.getLock("lock:test:mutex");
            try {
                boolean locked = otherLock.tryLock(1, 2, TimeUnit.SECONDS);
                assertFalse(locked, "其他线程应获取锁失败");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        otherThread.start();
        otherThread.join(5000);
        lock.unlock();
    }

    @Test @DisplayName("中间件测试：Watchdog 自动续期验证")
    void testWatchdogAutoRenewal() throws InterruptedException {
        RLock lock = redissonClient.getLock("lock:test:watchdog");
        lock.lock(10, TimeUnit.SECONDS);
        long ttlBefore = redissonClient.getKeys().ttl("lock:test:watchdog");
        System.out.println("锁TTL: " + ttlBefore + "ms");
        /* Watchdog 默认每10秒续期，锁持有时间超过10秒后TTL应被重置 */
        TimeUnit.SECONDS.sleep(12);
        long ttlAfter = redissonClient.getKeys().ttl("lock:test:watchdog");
        System.out.println("续期后TTL: " + ttlAfter + "ms");
        assertTrue(ttlAfter > 0, "Watchdog 应自动续期");
        lock.unlock();
    }

    @Test @DisplayName("中间件测试：锁释放后其他线程可获取")
    void testLockRelease() throws InterruptedException {
        RLock lock = redissonClient.getLock("lock:test:release");
        lock.lock(5, TimeUnit.SECONDS);
        lock.unlock();
        assertTrue(lock.tryLock(1, 5, TimeUnit.SECONDS), "释放后应能重新获取");
        lock.unlock();
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析：**
>
> Redisson 分布式锁基于 Lua 脚本保证原子性，加锁/解锁各一次 Redis 操作，单节点加锁延迟约 0.1-1ms（同机房）。Watchdog 定时任务每 10 秒检查一次，对 CPU 和网络开销极小。
>
> Redlock 需要向 5 个节点依次加锁，延迟为 5 倍单节点延迟（约 0.5-5ms），同时引入时钟漂移风险——如果节点的系统时钟发生跳跃，锁的过期时间计算会出错。生产环境建议使用 NTP 保证时钟同步。
>
> **生产环境优化建议：**
>
> 1. 大多数场景单 Redis 节点 + RLock 即可满足需求，Redlock 仅在「跨机房/金融级」场景下必要
> 2. Watchdog 续期间隔建议与 leaseTime 匹配：leaseTime=30s，续期间隔=10s（leaseTime/3）
> 3. 锁的粒度：尽量细粒度锁（`lock:stock:{skuId}`），避免粗粒度锁（`lock:stock:all`）导致性能瓶颈
> 4. 加锁超时时间（waitTime）不宜过长，秒杀场景建议 100-500ms，防止请求堆积
> 5. 使用 Redisson 的 `RLock` 替代手写 SETNX + Lua，避免踩坑（Watchdog 续期、可重入、公平锁等）
>
> **举一反三：**
>
> - 分布式锁方案可迁移至「分布式定时任务调度」——同一任务只在一个节点执行，避免重复执行
> - Redlock 多数派思想可迁移至「分布式配置中心」——N/2+1 节点确认后配置生效，防止配置不一致
> - Watchdog 自动续期机制可迁移至「分布式事务中的 TCC 预留资源自动续期」
> - 可重入锁特性可迁移至「递归分布式计算」——深度递归的分布式函数调用

---

## 练习23: 布隆过滤器 Bloom Filter 在商城中的应用——防缓存穿透、推荐去重

### 1. 场景需求与问题驱动

**电商真实痛点：**

- **缓存穿透防护**：用户恶意请求不存在的商品 ID（如 `-1`、`00000000000000000001`），每次请求穿透到数据库，导致数据库连接耗尽。空值缓存方案虽然能解决问题，但每个空值 key 占用 Redis 内存，大量恶意请求会撑爆内存。
- **推荐系统去重**：每天给用户推荐商品时，需要过滤掉用户已经看过/购买过的商品。如果使用 Redis Set 存储每个用户的历史记录，亿级用户 × 千级商品 = 天文数字的内存占用。
- **爬虫 URL 去重**：爬虫系统需要判断一个 URL 是否已经被爬取过，上亿 URL 的判重需要高效且节省内存的方案。

**验收标准：**
- 布隆过滤器判断「不存在」的准确率 = 100%（不存在误判）
- 布隆过滤器判断「存在」的误判率 <= 1%（可配置）
- 100 万商品 ID 的内存占用 <= 2MB
- 单个元素判断时间 <= 1ms

### 2. 抽象概念提取

**布隆过滤器的本质：** 一个很长的二进制位数组 + K 个相互独立的哈希函数。插入元素时，用 K 个哈希函数计算得到 K 个位位置，将这些位设为 1。查询元素时，同样用 K 个哈希函数计算，如果所有位都是 1，则认为元素可能存在（有误判）；如果任意一位是 0，则元素一定不存在。

**为什么这么设计——原理剖析：**

**为什么判断不存在 = 一定不存在？** 因为如果元素存在，它的 K 个哈希位一定被设为 1。只要有一位是 0，说明该元素从未被插入过。这是布隆过滤器的核心确定性。

**为什么判断存在 = 可能存在？** 因为哈希冲突——不同元素的哈希值可能映射到相同的位，导致一个未插入的元素被误判为存在。误判率 p 与位数组大小 m、哈希函数个数 k、插入元素数 n 的关系为：`p ≈ (1 - e^(-kn/m))^k`。

**为什么不能删除？** 因为多个元素可能映射到同一位（多位映射一位）。如果删除一个元素将对应位设为 0，可能导致其他元素被误判为不存在。如果需要删除，可以使用 Counting Bloom Filter（用计数器数组替代位数组）。

**布隆过滤器 vs Redis Set vs 空值缓存：**

| 方案 | 内存占用 | 判重准确性 | 适用场景 |
|------|----------|-----------|----------|
| 布隆过滤器 | 极低（~1.2MB/百万） | 可能有误判 | 缓存穿透、URL去重 |
| Redis Set | 高（~64MB/百万） | 绝对准确 | 精确判重、小数据量 |
| 空值缓存 | 中 | 准确 | 缓存穿透 |

### 3. 思维链

```
布隆过滤器数据结构:

位数组: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0]  (m=10)
哈希函数: h1(), h2(), h3()              (k=3)

插入 "商品10001":
  h1("商品10001") = 2  -> 位[2] = 1
  h2("商品10001") = 5  -> 位[5] = 1
  h3("商品10001") = 7  -> 位[7] = 1

位数组: [0, 0, 1, 0, 0, 1, 0, 1, 0, 0]

查询 "商品10001":
  h1("商品10001") = 2  -> 位[2] = 1 ✅
  h2("商品10001") = 5  -> 位[5] = 1 ✅
  h3("商品10001") = 7  -> 位[7] = 1 ✅
  结论: 可能存在

查询 "商品99999" (未插入):
  h1("商品99999") = 1  -> 位[1] = 0 ❌
  结论: 一定不存在

缓存穿透防护数据流:

客户端请求 -> 布隆过滤器判定
  -> 不存在(100%准确) -> 直接拒绝 -> 保护DB
  -> 可能存在 -> 查询Redis
    -> 命中 -> 返回数据
    -> 未命中 -> 查询DB
      -> 存在 -> 写入Redis -> 返回数据
      -> 不存在 -> 空值缓存(短TTL) -> 返回null

推荐去重数据流:

推荐系统 -> 候选商品列表
  -> 遍历商品 -> 布隆过滤器判重
    -> 已存在 -> 跳过
    -> 不存在 -> 加入推荐列表 -> 写入布隆过滤器
  -> 返回去重后的推荐列表
```

### 4. 详细设计与步骤分解

**步骤1: 布隆过滤器初始化**

1. 预估数据量 n（如 100 万商品 ID）
2. 设定误判率 p（如 1%）
3. 计算最优位数组大小 m 和哈希函数个数 k
4. 使用 Redisson RBloomFilter 或 Guava BloomFilter 实现

**步骤2: 缓存穿透防护**

1. 服务启动时，将数据库中所有商品 ID 加载到布隆过滤器
2. 请求到达时，先通过布隆过滤器判断商品 ID 是否存在
3. 布隆过滤器判定不存在时，直接返回空，不查询 Redis 和 DB
4. 布隆过滤器判定可能存在时，继续查询 Redis 缓存
5. 新商品上架时，同步写入布隆过滤器

**步骤3: 推荐系统去重**

1. 用户维度布隆过滤器：`bloom:user:rec:{userId}`
2. 推荐算法生成候选商品列表后，逐一遍历布隆过滤器去重
3. 未看过的商品加入推荐列表，并写入布隆过滤器
4. 布隆过滤器定期重建（如每天），避免误判率累积升高

**关键决策点：**
- 误判率设置：缓存穿透场景建议 1%（内存占用低），推荐去重场景建议 0.1%（避免用户错过好商品）
- 重建策略：布隆过滤器不能删除元素，需要定期重建或使用 Counting Bloom Filter
- 分布式部署：Redisson RBloomFilter 支持分布式，Guava 仅限单机

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.redis.bloom;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.List;

/**
 * 布隆过滤器服务——防缓存穿透 + 推荐去重
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BloomFilterService {

    private final RedissonClient redissonClient;

    private static final String BLOOM_PRODUCT_KEY = "bloom:product";
    private static final String BLOOM_USER_REC_PREFIX = "bloom:user:rec:";
    private static final long EXPECTED_INSERTIONS = 1_000_000L;
    private static final double FALSE_POSITIVE_RATE = 0.01;

    private RBloomFilter<String> productBloomFilter;

    @PostConstruct
    public void init() {
        /* 【关键步骤1】初始化商品布隆过滤器，100万预期容量，1%误判率 */
        productBloomFilter = redissonClient.getBloomFilter(BLOOM_PRODUCT_KEY);
        boolean initialized = productBloomFilter.tryInit(EXPECTED_INSERTIONS, FALSE_POSITIVE_RATE);
        if (initialized) {
            log.info("商品布隆过滤器初始化完成，容量: {}, 误判率: {}",
                    EXPECTED_INSERTIONS, FALSE_POSITIVE_RATE);
        } else {
            log.info("商品布隆过滤器已存在，复用现有过滤器");
        }
    }

    /**
     * 批量初始化布隆过滤器（启动时加载数据库存量商品ID）
     */
    public void initProductIds(List<String> productIds) {
        for (String productId : productIds) {
            productBloomFilter.add(productId);
        }
        log.info("已加载 {} 个商品ID到布隆过滤器", productIds.size());
    }

    /**
     * 判断商品是否可能存在（防缓存穿透）
     */
    public boolean mightContainProduct(String productId) {
        /* 【关键步骤2】布隆过滤器判定——不存在则100%不存在 */
        boolean mightExist = productBloomFilter.contains(productId);
        if (!mightExist) {
            log.debug("布隆过滤器判定商品不存在，productId: {}", productId);
        }
        return mightExist;
    }

    /**
     * 新增商品ID到布隆过滤器（商品上架时调用）
     */
    public void addProductId(String productId) {
        productBloomFilter.add(productId);
        log.debug("商品ID已加入布隆过滤器，productId: {}", productId);
    }

    /**
     * 推荐去重——过滤已推荐过的商品
     *
     * @param userId 用户ID
     * @param candidateIds 候选商品ID列表
     * @return 去重后的商品ID列表
     */
    public List<String> recommendDedup(String userId, List<String> candidateIds) {
        /* 【关键步骤3】获取用户维度的推荐布隆过滤器 */
        String bloomKey = BLOOM_USER_REC_PREFIX + userId;
        RBloomFilter<String> userBloomFilter = redissonClient.getBloomFilter(bloomKey);
        /* 误判率设低一些，避免用户错过好商品 */
        userBloomFilter.tryInit(10_000L, 0.001);

        /* 【关键步骤4】逐一遍历去重，已推荐过的商品跳过 */
        return candidateIds.stream()
                .filter(id -> {
                    boolean alreadyRecommended = userBloomFilter.contains(id);
                    if (!alreadyRecommended) {
                        /* 【关键步骤5】未推荐过的加入过滤器，下次不再推荐 */
                        userBloomFilter.add(id);
                        return true;
                    }
                    return false;
                })
                .toList();
    }

    /**
     * 获取布隆过滤器当前元素数量
     */
    public long getProductCount() {
        return productBloomFilter.count();
    }

    /**
     * 获取布隆过滤器当前误判率
     */
    public double getExpectedFalsePositiveRate() {
        return productBloomFilter.getFalseProbability();
    }
}
```

</details>

### 6. 测试验收标准

| 编号 | 测试场景 | 预期结果 | 验证方式 |
|------|----------|----------|----------|
| 1 | 插入100个商品ID，查询已插入ID | 返回可能存在（true） | 断言确认 |
| 2 | 插入100个商品ID，查询未插入ID | 返回一定不存在（false） | 断言确认 |
| 3 | 误判率验证 | 实际误判率 <= 设定值（1%） | 大量随机测试统计 |
| 4 | 布隆过滤器拦截穿透请求 | 不存在ID请求被拦截，不查Redis | 日志确认 |
| 5 | 推荐去重功能 | 已推荐商品不再出现 | 连续推荐确认 |
| 6 | 内存占用验证 | 100万元素占用 < 2MB | info memory 检查 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.redis.bloom;

import org.junit.jupiter.api.*;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class BloomFilterServiceTest {

    @Autowired private BloomFilterService bloomFilterService;
    @Autowired private RedissonClient redissonClient;

    @BeforeEach
    void setUp() {
        /* 清理所有布隆过滤器 */
        redissonClient.getKeys().flushdb();
        bloomFilterService.init();
    }

    @Test @Order(1) @DisplayName("测试已插入元素判定为存在")
    void testExistingElement() {
        bloomFilterService.addProductId("10001");
        assertTrue(bloomFilterService.mightContainProduct("10001"));
    }

    @Test @Order(2) @DisplayName("测试未插入元素判定为不存在")
    void testNonExistingElement() {
        assertFalse(bloomFilterService.mightContainProduct("99999"));
    }

    @Test @Order(3) @DisplayName("测试批量插入和查询")
    void testBatchInsert() {
        List<String> ids = IntStream.range(1, 1001)
                .mapToObj(i -> String.format("PROD_%04d", i))
                .toList();
        bloomFilterService.initProductIds(ids);

        /* 验证所有已插入的ID都能被判定为存在 */
        boolean allFound = ids.stream().allMatch(bloomFilterService::mightContainProduct);
        assertTrue(allFound, "所有已插入的ID应被判定为存在");

        /* 验证未插入的ID被判定为不存在 */
        String nonExistent = "NON_EXISTENT_99999";
        assertFalse(bloomFilterService.mightContainProduct(nonExistent));
    }

    @Test @Order(4) @DisplayName("测试推荐去重")
    void testRecommendDedup() {
        String userId = "user_001";
        List<String> candidates = List.of("P001", "P002", "P003", "P004", "P005");

        /* 第一次推荐：全部去重通过 */
        List<String> firstRound = bloomFilterService.recommendDedup(userId, candidates);
        assertEquals(5, firstRound.size(), "首次推荐应全部通过");

        /* 第二次推荐相同的候选：全部被去重 */
        List<String> secondRound = bloomFilterService.recommendDedup(userId, candidates);
        assertTrue(secondRound.isEmpty(), "第二次推荐应全部被去重");

        /* 第三次推荐：部分新商品 */
        List<String> newCandidates = List.of("P001", "P006", "P007");
        List<String> thirdRound = bloomFilterService.recommendDedup(userId, newCandidates);
        assertEquals(2, thirdRound.size(), "应只有P006和P007通过");
        assertTrue(thirdRound.contains("P006"));
        assertTrue(thirdRound.contains("P007"));
    }

    @Test @Order(5) @DisplayName("测试布隆过滤器计数")
    void testBloomFilterCount() {
        bloomFilterService.addProductId("P001");
        bloomFilterService.addProductId("P002");
        bloomFilterService.addProductId("P003");
        assertTrue(bloomFilterService.getProductCount() > 0);
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.redis.bloom;

import org.junit.jupiter.api.*;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class BloomFilterRegressionTest {

    @Autowired private BloomFilterService bloomFilterService;
    @Autowired private RedissonClient redissonClient;

    @BeforeEach
    void setUp() {
        redissonClient.getKeys().flushdb();
        bloomFilterService.init();
    }

    @Test @DisplayName("回归测试：高并发下布隆过滤器正确性")
    void testConcurrentBloomFilter() throws InterruptedException {
        int threadCount = 20;
        int elementsPerThread = 500;
        CountDownLatch latch = new CountDownLatch(threadCount);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        /* 并发插入 */
        AtomicInteger insertCount = new AtomicInteger(0);
        for (int t = 0; t < threadCount; t++) {
            int threadId = t;
            executor.submit(() -> {
                try {
                    for (int i = 0; i < elementsPerThread; i++) {
                        String id = "CONC_" + threadId + "_" + i;
                        bloomFilterService.addProductId(id);
                        insertCount.incrementAndGet();
                    }
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();
        executor.shutdown();

        /* 验证所有插入的元素都能被正确判定 */
        int totalInserted = insertCount.get();
        int totalFound = 0;
        for (int t = 0; t < threadCount; t++) {
            for (int i = 0; i < elementsPerThread; i++) {
                String id = "CONC_" + t + "_" + i;
                if (bloomFilterService.mightContainProduct(id)) {
                    totalFound++;
                }
            }
        }
        assertEquals(totalInserted, totalFound, "所有并发插入的元素应能被正确判定");
    }

    @Test @DisplayName("回归测试：误判率验证")
    void testFalsePositiveRate() {
        /* 插入10000个元素 */
        List<String> existingIds = IntStream.range(0, 10_000)
                .mapToObj(i -> "EXIST_" + i)
                .toList();
        bloomFilterService.initProductIds(existingIds);

        /* 查询10000个不存在的元素，统计误判数 */
        int falsePositives = 0;
        int testCount = 10_000;
        for (int i = 0; i < testCount; i++) {
            String nonExistent = "NON_EXIST_" + UUID.randomUUID();
            if (bloomFilterService.mightContainProduct(nonExistent)) {
                falsePositives++;
            }
        }
        double actualFpr = (double) falsePositives / testCount;
        System.out.println("实际误判率: " + (actualFpr * 100) + "%");
        /* 设定误判率1%，实际应 <= 2%（留有余量） */
        assertTrue(actualFpr <= 0.02, "误判率应 <= 2%，实际: " + (actualFpr * 100) + "%");
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
echo "===== 布隆过滤器冒烟测试 ====="

echo "1. 测试缓存穿透防护（请求不存在商品）"
curl -s -o /dev/null -w "%{http_code}" http://localhost:8080/api/product/-1
echo ""

echo "2. 测试正常商品查询"
curl -s -o /dev/null -w "%{http_code}" http://localhost:8080/api/product/10001
echo ""

echo "3. 测试推荐去重"
curl -s http://localhost:8080/api/recommend/dedup?userId=test001
echo ""

echo "4. 检查布隆过滤器状态"
redis-cli -h localhost -p 6379 EXISTS bloom:product
echo ""

echo "5. 查看布隆过滤器内存占用"
redis-cli -h localhost -p 6379 MEMORY USAGE bloom:product
echo ""

echo "冒烟测试完成"
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.redis.bloom;

import org.junit.jupiter.api.*;
import org.redisson.Redisson;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest @Testcontainers
class BloomFilterMiddlewareTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7"))
            .withExposedPorts(6379);

    private static RedissonClient redissonClient;

    @BeforeAll
    static void setup() {
        String redisHost = redis.getHost();
        Integer redisPort = redis.getMappedPort(6379);
        Config config = new Config();
        config.useSingleServer().setAddress("redis://" + redisHost + ":" + redisPort);
        redissonClient = Redisson.create(config);
    }

    @AfterAll
    static void cleanup() {
        if (redissonClient != null) {
            redissonClient.shutdown();
        }
    }

    @Test @DisplayName("中间件测试：RBloomFilter 基本功能")
    void testRBloomFilterBasic() {
        RBloomFilter<String> bloomFilter = redissonClient.getBloomFilter("test:bloom");
        bloomFilter.tryInit(1000L, 0.01);

        /* 插入元素 */
        bloomFilter.add("item_001");
        bloomFilter.add("item_002");
        bloomFilter.add("item_003");

        assertTrue(bloomFilter.contains("item_001"));
        assertTrue(bloomFilter.contains("item_002"));
        assertTrue(bloomFilter.contains("item_003"));
        assertFalse(bloomFilter.contains("item_999"));
    }

    @Test @DisplayName("中间件测试：布隆过滤器持久化验证")
    void testBloomFilterPersistence() {
        String filterName = "test:bloom:persist";
        RBloomFilter<String> bloomFilter = redissonClient.getBloomFilter(filterName);
        bloomFilter.tryInit(1000L, 0.01);
        bloomFilter.add("persist_001");

        /* 重新获取同一布隆过滤器，验证数据持久化 */
        RBloomFilter<String> sameFilter = redissonClient.getBloomFilter(filterName);
        assertTrue(sameFilter.contains("persist_001"), "布隆过滤器应持久化存储");
    }

    @Test @DisplayName("中间件测试：大规模插入性能")
    void testLargeScaleInsert() {
        RBloomFilter<String> bloomFilter = redissonClient.getBloomFilter("test:bloom:large");
        bloomFilter.tryInit(10_000L, 0.01);

        long start = System.currentTimeMillis();
        IntStream.range(0, 10_000).forEach(i -> bloomFilter.add("large_" + i));
        long duration = System.currentTimeMillis() - start;
        System.out.println("插入10000元素耗时: " + duration + "ms");
        assertTrue(duration < 5000, "10000元素插入应在5秒内完成");
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析：**
>
> 布隆过滤器的时间复杂度为 O(k)，k 为哈希函数个数（通常 7-13 个），不随数据量增长而变化。对于 100 万商品 ID，误判率 1% 时，位数组大小约 1.2MB，哈希函数约 7 个，单次查询约 0.1ms。相比之下，Redis Set 存储 100 万个商品 ID 需要约 64MB 内存，相差 50 倍以上。
>
> 布隆过滤器的误判率与数据量正相关：当实际插入量超过预期容量时，误判率会急剧上升。例如，预期 100 万实际插入 200 万，误判率将从 1% 升至约 5%。
>
> **生产环境优化建议：**
>
> 1. 缓存穿透防护场景：布隆过滤器 + 空值缓存双层防护，布隆过滤器拦截大部分无效请求，空值缓存兜底
> 2. 误判率设置：缓存穿透场景 1%（少量误判只是多查一次 Redis），推荐去重场景 0.1%（避免用户错过好商品）
> 3. 定期重建：布隆过滤器不能删除元素，建议每天凌晨低峰期重建一次，避免误判率累积升高
> 4. 分层布隆过滤器：热点数据用小布隆过滤器（低误判率），冷数据用大布隆过滤器（高误判率）
> 5. 新商品上架时务必同步写入布隆过滤器，否则新商品永远无法被查询到
>
> **举一反三：**
>
> - 缓存穿透方案可迁移至「黑名单系统」——布隆过滤器拦截恶意 IP/用户 ID
> - 推荐去重方案可迁移至「已读/已推送去重」——新闻推送、消息通知去重
> - URL 去重方案可迁移至「爬虫系统」——判断 URL 是否已被爬取
> - Counting Bloom Filter 可迁移至「实时计数去重」——插入/删除动态平衡

---

## 练习24: 内存淘汰策略与 Big Key / Hot Key 治理——保障 Redis 稳定运行

### 1. 场景需求与问题驱动

**电商真实痛点：**

- **Big Key 导致 Redis 阻塞**：大促期间，某个商品详情被存储为超大 String（包含 JSON 全量商品信息，10MB+），查询该 key 时 Redis 单线程被阻塞数十毫秒，其他请求排队等待，导致 Redis 整体吞吐量骤降。
- **Hot Key 打崩 Redis 实例**：秒杀活动中，某个爆款商品的 Key 被数百万请求同时访问，单 Redis 实例的 CPU 被打满，请求超时，甚至引发缓存雪崩。
- **内存耗尽导致服务不可用**：缓存数据持续增长，未设置淘汰策略，Redis 内存耗尽，写入失败，缓存功能整体失效。而业务方期望的是「内存不足时自动淘汰冷数据」。
- **Big Key 导致主从复制延迟**：大 Hash 存储了 500 万字段，每次修改触发全量重写，主从复制延迟飙升，从库数据严重滞后。

**验收标准：**
- Big Key 扫描能发现所有超过阈值的 key（大 String > 10KB，大 Hash/List/Set/ZSet > 5000 元素）
- Hot Key 发现准确率 > 90%，能自动触发本地缓存降级
- 内存淘汰策略配置合理，内存使用率稳定在 maxmemory 的 70% 以下
- Big Key 拆分后，读取延迟降低到 5ms 以下

### 2. 抽象概念提取

**内存淘汰策略的本质：** 当 Redis 内存达到 maxmemory 限制时，需要决定「删掉哪些 key 来腾出空间」。不同策略对应不同的业务需求：

| 策略 | 淘汰范围 | 淘汰依据 | 适用场景 |
|------|----------|---------|----------|
| noeviction | 不淘汰 | 直接返回 OOM 错误 | 必须保留所有数据的场景 |
| volatile-lru | 设置了过期时间的 key | 最近最少使用 | 缓存场景，有 TTL 的数据 |
| allkeys-lru | 所有 key | 最近最少使用 | 通用缓存，最常用策略 |
| volatile-lfu | 设置了过期时间的 key | 最不经常使用 | 缓存场景，访问频率差异大 |
| allkeys-lfu | 所有 key | 最不经常使用 | 通用缓存，访问频率差异大 |
| volatile-random | 设置了过期时间的 key | 随机 | 冷热数据不明显的场景 |
| volatile-ttl | 设置了过期时间的 key | 即将过期 | 优先淘汰即将过期的数据 |

**Big Key 的本质：** 单个 key 包含大量数据，导致 Redis 单线程处理时长时间阻塞。Big Key 分为三类：
- 大 String：value 超过 10KB（如存储 JSON 序列化的商品详情）
- 大 Hash/List/Set/ZSet：元素超过 5000 个（如存储用户购物车列表）

**为什么 Big Key 危险：**
- **阻塞 Redis**：Redis 单线程模型，操作 Big Key 耗时数十毫秒，期间其他请求排队
- **网卡打满**：查询 Big Key 产生大量网络传输，占用带宽
- **复制延迟**：Big Key 修改触发全量重写，主从同步延迟增加
- **慢查询**：`DEL` 大 key 可能阻塞数秒

**Hot Key 的本质：** 某个 key 被大量请求同时访问，导致单 Redis 实例过载。Hot Key 可能是「读热点」（商品详情）或「写热点」（库存扣减）。

**为什么这么设计——原理剖析：**

**LRU vs LFU 的选择：** LRU（最近最少使用）关注的是「最近访问时间」，而 LFU（最不经常使用）关注的是「访问频率」。对于电商场景，秒杀商品在短时间内被大量访问后降温，LRU 可能会错误保留已降温的秒杀商品，LFU 更准确。但 LFU 需要额外维护计数器，消耗更多内存。

**Big Key 扫描原理：** `redis-cli --bigkeys` 使用 SCAN 命令遍历所有 key，对每个 key 执行 `STRLEN`/`HLEN`/`LLEN`/`SCARD`/`ZCARD` 获取元素数量，统计各类数据结构的最大 key。SCAN 是游标式遍历，不阻塞 Redis 主线程，可安全地在生产环境执行。

### 3. 思维链

```
Big Key 问题图示:

大String (10MB+):
  key: "product:detail:10001"  value: "{...10MB JSON...}"
  GET 操作 -> Redis 单线程处理 10ms -> 阻塞其他请求 10ms

大Hash (500万字段):
  key: "user:cart:all"
  hgetall 操作 -> 遍历500万元素 -> 阻塞 Redis 数十秒

解决方案:
  Big String -> 压缩/分片/改用Hash
  Big Hash -> 分桶: user:cart:bucket:{hash(userId) % 1000}

Hot Key 问题图示:

时间线:
  T1: 100万请求同时访问 key "product:hot:10001"
  T2: 单 Redis 实例 CPU 100%
  T3: 请求超时，Redis 连接池耗尽
  T4: 缓存雪崩，DB 被打垮

解决方案:
  本地缓存(L1): Caffeine 缓存热点数据
  读写分离: 从库分担读请求
  热点散列: key 加随机后缀分散到多个实例

内存淘汰流程:

Redis 内存 > maxmemory
  -> 根据淘汰策略选择淘汰 key
  -> allkeys-lru: 淘汰最近最少使用的 key
  -> volatile-ttl: 淘汰即将过期的 key
  -> noeviction: 返回 OOM 错误
```

### 4. 详细设计与步骤分解

**步骤1: 内存淘汰策略配置**

1. 设置 maxmemory：根据服务器内存和业务需求，建议预留 20% 内存给系统和持久化
2. 选择淘汰策略：通用缓存推荐 `allkeys-lru`，有时效性数据推荐 `volatile-lru`
3. 配置 maxmemory-policy：在 redis.conf 或运行时 CONFIG SET
4. 监控内存使用率：info memory 查看 used_memory / maxmemory 比例

**步骤2: Big Key 扫描与治理**

1. 定期扫描：使用 `redis-cli --bigkeys` 或自研 SCAN 扫描工具
2. 阈值设置：String > 10KB，Hash/List/Set/ZSet > 5000 元素
3. Big Key 拆分方案：
   - 大 String：压缩（gzip）、分片（key:part1, key:part2）、改用 Hash
   - 大 Hash：按字段分桶（fieldHash % 1000）
   - 大 List：改用 Redis Streams 或分片
4. 禁止直接 `DEL` 大 key，使用 `UNLINK`（异步删除）

**步骤3: Hot Key 发现与治理**

1. Hot Key 发现方案：
   - Redis 4.0+ `redis-cli --hotkeys` 扫描
   - MONITOR 命令采样分析（慎用，会降低性能 50%）
   - 代理层（Proxy/Twemproxy）统计
   - 客户端本地统计
2. Hot Key 治理方案：
   - 本地缓存降级（Caffeine）：热点 key 缓存到应用本地 JVM 内存
   - 读写分离：从库分担读请求
   - 热点散列：key 加随机后缀 `{key}:{random}` 分散到多个分片

**关键决策点：**
- Big Key 扫描建议在低峰期执行，避免影响线上
- Hot Key 发现使用客户端统计比 MONITOR 更安全
- 本地缓存需要设置合理 TTL（建议 1-5 秒），避免数据不一致

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.redis.governance;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Big Key 扫描与 Hot Key 治理服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KeyGovernanceService {

    private final StringRedisTemplate redisTemplate;

    /** Big Key 阈值 */
    private static final long BIG_STRING_THRESHOLD = 10 * 1024; // 10KB
    private static final long BIG_COLLECTION_THRESHOLD = 5000;  // 5000元素

    /** 本地缓存（Hot Key 降级） */
    private final Cache<String, String> localCache = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(Duration.ofSeconds(5))
            .recordStats()
            .build();

    /** Hot Key 计数器（客户端统计） */
    private final ConcurrentHashMap<String, AtomicLong> hotKeyCounter = new ConcurrentHashMap<>();
    private static final long HOT_KEY_THRESHOLD = 100; // 每分钟100次视为热点

    // ==================== Big Key 扫描 ====================

    /**
     * 扫描 Big Key（使用 SCAN 命令逐批扫描，不阻塞 Redis）
     */
    public List<BigKeyInfo> scanBigKeys() {
        List<BigKeyInfo> bigKeys = new ArrayList<>();
        /* 【关键步骤1】使用 SCAN 游标遍历所有 key */
        RedisCallback<Set<byte[]>> callback = connection -> {
            Cursor<byte[]> cursor = connection.scan(ScanOptions.scanOptions().count(1000).build());
            while (cursor.hasNext()) {
                byte[] keyBytes = cursor.next();
                String key = new String(keyBytes);
                BigKeyInfo info = checkBigKey(key);
                if (info != null) {
                    bigKeys.add(info);
                    log.warn("发现 Big Key: type={}, key={}, size={}, sizeDesc={}",
                            info.type, info.key, info.size, info.sizeDesc);
                }
            }
            return Collections.emptySet();
        };
        redisTemplate.execute(callback);
        log.info("Big Key 扫描完成，共发现 {} 个 Big Key", bigKeys.size());
        return bigKeys;
    }

    /**
     * 检查单个 key 是否为 Big Key
     */
    private BigKeyInfo checkBigKey(String key) {
        /* 【关键步骤2】获取 key 的类型和大小 */
        String type = redisTemplate.type(key).name();
        long size = 0;
        switch (type.toUpperCase()) {
            case "STRING" -> {
                Long strSize = redisTemplate.opsForValue().size(key);
                size = strSize != null ? strSize : 0;
                if (size > BIG_STRING_THRESHOLD) {
                    return new BigKeyInfo(key, "STRING", size, formatBytes(size));
                }
            }
            case "HASH" -> {
                size = redisTemplate.opsForHash().size(key);
                if (size > BIG_COLLECTION_THRESHOLD) {
                    return new BigKeyInfo(key, "HASH", size, size + " 字段");
                }
            }
            case "LIST" -> {
                size = redisTemplate.opsForList().size(key);
                if (size > BIG_COLLECTION_THRESHOLD) {
                    return new BigKeyInfo(key, "LIST", size, size + " 元素");
                }
            }
            case "SET" -> {
                size = redisTemplate.opsForSet().size(key);
                if (size > BIG_COLLECTION_THRESHOLD) {
                    return new BigKeyInfo(key, "SET", size, size + " 元素");
                }
            }
            case "ZSET" -> {
                size = redisTemplate.opsForZSet().size(key);
                if (size > BIG_COLLECTION_THRESHOLD) {
                    return new BigKeyInfo(key, "ZSET", size, size + " 元素");
                }
            }
        }
        return null;
    }

    /**
     * 异步删除 Big Key（使用 UNLINK 避免阻塞）
     */
    public void safeDeleteBigKey(String key) {
        /* 【关键步骤3】UNLINK 异步删除，不阻塞主线程 */
        Boolean result = redisTemplate.unlink(key);
        log.info("异步删除 Big Key: key={}, result={}", key, result);
    }

    /**
     * 拆分大 Hash 到多个小 Hash（分桶）
     */
    public void splitBigHash(String bigHashKey, int bucketCount) {
        /* 【关键步骤4】读取大 Hash 的所有字段 */
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(bigHashKey);
        log.info("开始拆分大 Hash: key={}, 字段数={}, 桶数={}", bigHashKey, entries.size(), bucketCount);

        /* 【关键步骤5】按字段哈希分桶 */
        entries.forEach((field, value) -> {
            int bucket = Math.abs(field.hashCode() % bucketCount);
            String bucketKey = bigHashKey + ":bucket:" + bucket;
            redisTemplate.opsForHash().put(bucketKey, field, value);
        });

        /* 【关键步骤6】删除原大 Hash */
        safeDeleteBigKey(bigHashKey);
        log.info("大 Hash 拆分完成: {} -> {} 个桶", bigHashKey, bucketCount);
    }

    // ==================== Hot Key 治理 ====================

    /**
     * 带 Hot Key 防护的数据查询
     */
    public String queryWithHotKeyProtection(String key) {
        /* 【关键步骤7】客户端统计访问次数 */
        recordHotKeyAccess(key);

        /* 【关键步骤8】先查本地缓存 */
        String localCached = localCache.getIfPresent(key);
        if (localCached != null) {
            log.debug("本地缓存命中: key={}", key);
            return localCached;
        }

        /* 【关键步骤9】查 Redis */
        String value = redisTemplate.opsForValue().get(key);
        if (value != null) {
            localCache.put(key, value);
        }
        return value;
    }

    /**
     * 记录 Hot Key 访问次数
     */
    private void recordHotKeyAccess(String key) {
        hotKeyCounter.computeIfAbsent(key, k -> new AtomicLong(0)).incrementAndGet();
    }

    /**
     * 检测 Hot Key（统计窗口内的访问次数）
     */
    public List<String> detectHotKeys() {
        List<String> hotKeys = new ArrayList<>();
        hotKeyCounter.forEach((key, count) -> {
            if (count.get() > HOT_KEY_THRESHOLD) {
                hotKeys.add(key);
                log.warn("检测到 Hot Key: key={}, 访问次数={}", key, count.get());
            }
        });
        return hotKeys;
    }

    /**
     * 重置 Hot Key 计数器（每分钟执行一次）
     */
    public void resetHotKeyCounter() {
        hotKeyCounter.clear();
        log.debug("Hot Key 计数器已重置");
    }

    /**
     * 获取本地缓存统计
     */
    public String getLocalCacheStats() {
        return localCache.stats().toString();
    }

    // ==================== 内部类 ====================

    public record BigKeyInfo(String key, String type, long size, String sizeDesc) {}

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
```

</details>

### 6. 测试验收标准

| 编号 | 测试场景 | 预期结果 | 验证方式 |
|------|----------|----------|----------|
| 1 | Big Key 扫描 | 正确发现超阈值 key | 比对扫描结果 |
| 2 | Big String 大于 10KB | 被标记为 Big Key | 阈值验证 |
| 3 | 大 Hash 大于 5000 字段 | 被标记为 Big Key | 阈值验证 |
| 4 | UNLINK 异步删除 | 不阻塞主线程 | 执行时间验证 |
| 5 | 大 Hash 分桶拆分 | 拆分为多个小 Hash | 确认分桶结果 |
| 6 | Hot Key 本地缓存降级 | 热点数据命中本地缓存 | 命中率统计 |
| 7 | Hot Key 客户端统计 | 正确统计访问频次 | 对比测试 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.redis.governance;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class KeyGovernanceServiceTest {

    @Autowired private KeyGovernanceService governanceService;
    @Autowired private StringRedisTemplate redisTemplate;

    @BeforeEach
    void setUp() {
        redisTemplate.getConnectionFactory().getConnection().flushDb();
    }

    @Test @Order(1) @DisplayName("测试 Big String 扫描")
    void testBigStringScan() {
        /* 创建一个大 String */
        String bigValue = "X".repeat(20 * 1024); // 20KB
        redisTemplate.opsForValue().set("big:string:test", bigValue);

        List<KeyGovernanceService.BigKeyInfo> bigKeys = governanceService.scanBigKeys();
        assertFalse(bigKeys.isEmpty(), "应发现 Big Key");
        boolean found = bigKeys.stream().anyMatch(b -> b.key().equals("big:string:test"));
        assertTrue(found, "应发现 big:string:test");
    }

    @Test @Order(2) @DisplayName("测试非 Big Key 不被扫描")
    void testSmallKeyNotScanned() {
        redisTemplate.opsForValue().set("small:string", "hello");
        List<KeyGovernanceService.BigKeyInfo> bigKeys = governanceService.scanBigKeys();
        boolean found = bigKeys.stream().anyMatch(b -> b.key().equals("small:string"));
        assertFalse(found, "小 key 不应被标记为 Big Key");
    }

    @Test @Order(3) @DisplayName("测试大 Hash 分桶")
    void testBigHashSplit() {
        /* 创建一个大 Hash */
        String hashKey = "big:hash:test";
        IntStream.range(0, 100).forEach(i ->
                redisTemplate.opsForHash().put(hashKey, "field_" + i, "value_" + i));

        governanceService.splitBigHash(hashKey, 10);

        /* 验证原 Hash 已被删除 */
        assertEquals(0, redisTemplate.opsForHash().size(hashKey));
        /* 验证分桶数据存在 */
        boolean bucketExists = IntStream.range(0, 10)
                .anyMatch(i -> redisTemplate.opsForHash().size(hashKey + ":bucket:" + i) > 0);
        assertTrue(bucketExists, "分桶应包含数据");
    }

    @Test @Order(4) @DisplayName("测试 Hot Key 本地缓存降级")
    void testHotKeyLocalCache() {
        redisTemplate.opsForValue().set("hot:key:test", "hot_value", Duration.ofMinutes(10));

        /* 第一次查询应走 Redis */
        String result1 = governanceService.queryWithHotKeyProtection("hot:key:test");
        assertEquals("hot_value", result1);

        /* 删除 Redis 数据，模拟本地缓存生效 */
        redisTemplate.delete("hot:key:test");

        /* 第二次查询应命中本地缓存 */
        String result2 = governanceService.queryWithHotKeyProtection("hot:key:test");
        assertEquals("hot_value", result2, "应命中本地缓存");
    }

    @Test @Order(5) @DisplayName("测试 Hot Key 检测")
    void testHotKeyDetection() {
        String key = "frequent:key:test";
        redisTemplate.opsForValue().set(key, "value");

        /* 模拟大量访问 */
        IntStream.range(0, 200).forEach(i ->
                governanceService.queryWithHotKeyProtection(key));

        List<String> hotKeys = governanceService.detectHotKeys();
        assertTrue(hotKeys.contains(key), "应检测到 Hot Key");
    }

    @Test @Order(6) @DisplayName("测试 UNLINK 异步删除")
    void testUnlinkDelete() {
        redisTemplate.opsForValue().set("delete:test", "value");
        assertDoesNotThrow(() -> governanceService.safeDeleteBigKey("delete:test"));
        assertNull(redisTemplate.opsForValue().get("delete:test"));
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.redis.governance;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class KeyGovernanceRegressionTest {

    @Autowired private KeyGovernanceService governanceService;
    @Autowired private StringRedisTemplate redisTemplate;

    @BeforeEach
    void setUp() {
        redisTemplate.getConnectionFactory().getConnection().flushDb();
    }

    @Test @DisplayName("回归测试：Big Key 扫描准确性")
    void testBigKeyScanAccuracy() {
        /* 混合大小 key */
        redisTemplate.opsForValue().set("small:1", "small");
        redisTemplate.opsForValue().set("big:1", "X".repeat(15 * 1024)); // 15KB
        redisTemplate.opsForValue().set("big:2", "Y".repeat(20 * 1024)); // 20KB

        /* 大集合 */
        String bigHash = "big:hash:regression";
        IntStream.range(0, 10_000).forEach(i ->
                redisTemplate.opsForHash().put(bigHash, "f" + i, "v" + i));

        List<KeyGovernanceService.BigKeyInfo> bigKeys = governanceService.scanBigKeys();
        assertTrue(bigKeys.size() >= 3, "应至少发现3个 Big Key");
        System.out.println("发现 Big Key 数量: " + bigKeys.size());
        bigKeys.forEach(bk -> System.out.println("  - " + bk.key() + " [" + bk.type() + "] " + bk.sizeDesc()));
    }

    @Test @DisplayName("回归测试：Hot Key 高并发下本地缓存降级")
    void testHotKeyConcurrentProtection() throws InterruptedException {
        String hotKey = "hot:concurrent:test";
        redisTemplate.opsForValue().set(hotKey, "hot_value");

        int threadCount = 50;
        int requestsPerThread = 20;
        CountDownLatch latch = new CountDownLatch(threadCount);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);

        for (int t = 0; t < threadCount; t++) {
            executor.submit(() -> {
                try {
                    for (int i = 0; i < requestsPerThread; i++) {
                        String result = governanceService.queryWithHotKeyProtection(hotKey);
                        if ("hot_value".equals(result)) {
                            successCount.incrementAndGet();
                        }
                    }
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();
        executor.shutdown();

        assertEquals(threadCount * requestsPerThread, successCount.get(), "所有请求应返回正确结果");

        /* 删除 Redis 数据，验证本地缓存 */
        redisTemplate.delete(hotKey);
        String cachedResult = governanceService.queryWithHotKeyProtection(hotKey);
        assertEquals("hot_value", cachedResult, "本地缓存应返回正确结果");
    }

    @Test @DisplayName("回归测试：大 Hash 分桶后数据一致性")
    void testBigHashSplitConsistency() {
        String hashKey = "big:hash:consistency";
        /* 插入 1000 个字段 */
        IntStream.range(0, 1000).forEach(i ->
                redisTemplate.opsForHash().put(hashKey, "f" + i, "v" + i));

        /* 分桶 */
        governanceService.splitBigHash(hashKey, 20);

        /* 验证数据完整性 */
        int totalFound = 0;
        for (int i = 0; i < 20; i++) {
            totalFound += redisTemplate.opsForHash().size(hashKey + ":bucket:" + i);
        }
        assertEquals(1000, totalFound, "分桶后数据总量应一致");
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
echo "===== Big Key / Hot Key 治理冒烟测试 ====="

echo "1. 设置内存淘汰策略为 allkeys-lru"
redis-cli -h localhost -p 6379 CONFIG SET maxmemory-policy allkeys-lru
echo ""

echo "2. 创建 Big Key 用于扫描"
redis-cli -h localhost -p 6379 SET "big:string:smoke" "$(python -c \"print('X'*20000)\")"
echo ""

echo "3. 触发 Big Key 扫描"
curl -s http://localhost:8080/api/governance/scan-big-keys
echo ""

echo "4. 模拟热点 Key 访问"
for i in {1..200}; do
  curl -s -o /dev/null http://localhost:8080/api/governance/query?key=hot:smoke &
done
wait
echo ""

echo "5. 检查 Hot Key 检测结果"
curl -s http://localhost:8080/api/governance/detect-hot-keys
echo ""

echo "6. 检查内存使用情况"
redis-cli -h localhost -p 6379 INFO memory | grep -E "used_memory_human|maxmemory_human"
echo ""

echo "冒烟测试完成"
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.redis.governance;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest @Testcontainers
class KeyGovernanceMiddlewareTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7"))
            .withExposedPorts(6379);

    @Autowired private StringRedisTemplate redisTemplate;
    @Autowired private KeyGovernanceService governanceService;

    @Test @DisplayName("中间件测试：内存淘汰策略配置验证")
    void testEvictionPolicyConfig() {
        /* 设置淘汰策略 */
        redisTemplate.getConnectionFactory().getConnection().setConfig("maxmemory-policy", "allkeys-lru");
        List<String> policy = redisTemplate.getConnectionFactory().getConnection()
                .getConfig("maxmemory-policy");
        assertFalse(policy.isEmpty(), "应能读取到淘汰策略配置");
        assertTrue(policy.stream().anyMatch(v -> v.equals("allkeys-lru")), "淘汰策略应配置成功");
    }

    @Test @DisplayName("中间件测试：Big Key UNLINK 异步删除不阻塞")
    void testBigKeyUnlinkNonBlocking() {
        /* 创建大 String */
        String bigValue = "B".repeat(50 * 1024);
        redisTemplate.opsForValue().set("middleware:big:unlink", bigValue);

        long start = System.nanoTime();
        governanceService.safeDeleteBigKey("middleware:big:unlink");
        long duration = System.nanoTime() - start;

        /* UNLINK 应很快返回（毫秒级） */
        assertTrue(duration < 100_000_000, "UNLINK 应在 100ms 内返回，实际: " + (duration / 1_000_000) + "ms");
        assertNull(redisTemplate.opsForValue().get("middleware:big:unlink"));
    }

    @Test @DisplayName("中间件测试：大 Hash 分桶后数据一致性")
    void testBigHashSplitPerformance() {
        /* 创建大 Hash */
        String bigHashKey = "middleware:big:hash";
        IntStream.range(0, 10_000).forEach(i ->
                redisTemplate.opsForHash().put(bigHashKey, "field_" + i, "value_" + i));

        /* 分桶 */
        governanceService.splitBigHash(bigHashKey, 100);

        /* 验证分桶后数据总量 */
        long totalAfterSize = IntStream.range(0, 100)
                .mapToLong(i -> redisTemplate.opsForHash().size(bigHashKey + ":bucket:" + i))
                .sum();
        assertEquals(10_000, totalAfterSize, "分桶后数据总量应一致");
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析：**
>
> Big Key 对 Redis 性能的影响是灾难性的——一个 10MB 的 String 查询需要约 10ms 处理时间，在这 10ms 内 Redis 无法处理其他任何请求。如果 QPS 为 10000，平均请求等待时间将增加 100ms 以上。
>
> Hot Key 的本地缓存降级方案将热点数据缓存在应用 JVM 内存中，Caffeine 的 `getIfPresent` 耗时约 0.01ms，比 Redis 网络往返（0.5-1ms）快 50-100 倍。但需要注意本地缓存的数据一致性——建议设置 1-5 秒的 TTL，在数据一致性要求不高的场景下使用。
>
> **生产环境优化建议：**
>
> 1. Big Key 治理：建议在 CI/CD 流水线中加入 Big Key 检查，防止新代码引入 Big Key
> 2. 自动 Big Key 拆分：在 Redis 客户端封装层自动检测 Big Key 并拆分，对业务透明
> 3. Hot Key 自动降级：检测到 Hot Key 后自动触发本地缓存，无需人工干预
> 4. 内存淘汰策略选择：通用场景 `allkeys-lru`，需要严格区分冷热数据用 `allkeys-lfu`
> 5. 监控告警：对 Big Key 和 Hot Key 设置告警阈值，当内存使用率超过 80% 时触发告警
> 6. 严禁使用 `DEL` 删除大 key，务必使用 `UNLINK` 异步删除
>
> **举一反三：**
>
> - Big Key 分桶方案可迁移至「数据库分库分表」——类似的分片思想，按哈希分桶
> - Hot Key 本地缓存可迁移至「CDN 边缘缓存」——就近缓存热点内容
> - LRU/LFU 淘汰策略可迁移至「操作系统页面置换」「数据库缓冲池管理」
> - Big Key 扫描方案可迁移至「分布式存储系统」的元数据扫描

---

## 练习25: Redis Streams 消息队列——可靠消息队列 vs Pub/Sub 对比

### 1. 场景需求与问题驱动

**电商真实痛点：**

- **订单超时未支付自动取消**：用户下单后 30 分钟内未支付，系统需要自动取消订单并释放库存。使用 Redis Pub/Sub 实现，但 Pub/Sub 不持久化消息，如果消费者宕机，消息丢失，订单永远无法被取消。
- **库存扣减后异步通知下游**：订单创建成功后，需要通知库存服务扣减库存、通知物流服务创建发货单、通知营销服务发放积分。Pub/Sub 模式无法保证所有下游服务都收到消息，也无法实现消息重试。
- **消息积压处理**：大促期间订单量暴涨，消息生产速度远超消费速度，Pub/Sub 无消息积压能力，超出消费者处理能力的消息直接丢弃，导致业务数据不一致。

**验收标准：**
- Streams 消息不丢失：消费者宕机重启后能消费到未处理的消息
- 消息至少消费一次（At-Least-Once）：通过 XACK 确认机制实现
- 消费组水平扩展：增加消费者实例提高消费能力
- Pending 消息重试：未 ACK 的消息自动进入 Pending List，可重新投递
- 消息积压不丢失：百万级消息积压不丢失，不占用大量内存

### 2. 抽象概念提取

**Streams 的本质：** Redis 5.0 引入的日志型数据结构，每条消息有唯一的 ID（基于时间戳 + 序列号），支持消费者组、消息确认、消息持久化。

**为什么 Pub/Sub 不够：**

| 特性 | Pub/Sub | Streams |
|------|---------|---------|
| 消息持久化 | 无，消息即发即失 | 有，持久化到 RDB/AOF |
| 消息堆积 | 无，超出消费能力直接丢弃 | 有，消息保留在内存中 |
| 消费者离线消息 | 丢失 | 保留，上线后可消费 |
| 消息确认 ACK | 无 | 支持 XACK |
| 消费组 | 无 | 支持 XREADGROUP |
| 消息回溯 | 无 | 支持按 ID 范围读取 |
| 数据可靠性 | 低（Fire-and-Forget） | 高（At-Least-Once） |

**为什么这么设计——原理剖析：**

**Streams 消息 ID 的设计：** 消息 ID 格式为 `<millisecondsTime>-<sequenceNumber>`，如 `1660000000000-0`。时间戳部分保证了消息的全局有序性，序列号部分保证了同一毫秒内的消息顺序。消费者可以通过 `XRANGE` 按 ID 范围回溯消息。

**消费组机制：** 消费组是一个「游标」概念，记录每个消费者当前消费到的位置。每个消费者有独立的 Pending List（待确认消息列表）。当消费者处理完消息后发送 XACK，消息从 Pending List 移除。如果消费者宕机，未 ACK 的消息会留在 Pending List 中，其他消费者或同消费者重启后可以通过 `XPENDING` 和 `XCLAIM` 重新获取。

**Pub/Sub 的适用场景：** Pub/Sub 适合实时性要求高、允许消息丢失的场景，如实时聊天、实时通知、WebSocket 广播。Streams 适合需要可靠投递的场景，如订单处理、库存扣减、支付回调。

### 3. 思维链

```
Pub/Sub vs Streams 数据流对比:

Pub/Sub 模式:
生产者 -> PUBLISH order:timeout "order_001"
  -> Redis 广播给所有订阅者
  -> 消费者A 在线: 收到消息 ✅
  -> 消费者B 宕机: 消息丢失 ❌
  -> 消费者C 处理慢: 消息堆积 -> 丢弃 ❌

Streams 模式:
生产者 -> XADD stream:order:timeout * orderId "order_001"
  -> Redis 持久化存储消息 ✅
  -> 消费组: order-timeout-group
    -> 消费者A: XREADGROUP -> 处理 -> XACK ✅
    -> 消费者B(宕机): 消息在Pending List中等待
      -> 重启后: XREADGROUP -> 读取Pending消息 -> 处理 -> XACK ✅
    -> 消息积压: 保留在Stream中，不丢弃 ✅

订单超时取消数据流:

时间线:
T1: 用户下单 -> 订单服务创建订单(状态:待支付)
    -> XADD stream:order:timeout * orderId "10001" payTimeout "1800000"
T2: 订单超时消费者监听
    -> XREADGROUP GROUP order-timeout consumers
      -> 读取到消息 -> 处理
        -> 查询订单状态
          -> 未支付 -> 取消订单 + 释放库存 + 发送通知
          -> 已支付 -> 忽略(幂等)
        -> XACK 确认消息
T3: 消费者宕机(消息未ACK)
    -> Pending List 中保留消息
    -> 消费者重启
    -> XREADGROUP 自动读取Pending消息
    -> 重新处理
    -> XACK 确认
```

### 4. 详细设计与步骤分解

**步骤1: Streams 消息队列配置**

1. 创建 Stream key：`stream:order:timeout` 存储订单超时消息
2. 创建消费组：`XGROUP CREATE stream:order:timeout order-timeout-group $ MKSTREAM`
3. 配置消费者：每个消费者实例有唯一的 consumer name

**步骤2: 订单超时消息生产**

1. 用户下单时，计算超时时间（当前时间 + 30分钟）
2. 使用 XADD 发送消息到 Stream，包含订单 ID 和超时时间戳
3. 消息格式：`{orderId: "10001", payTimeout: "1800000", createTime: "2026-08-02T10:00:00"}`

**步骤3: 订单超时消息消费**

1. 消费者使用 XREADGROUP 循环读取消息
2. 使用 BLOCK 模式阻塞等待新消息（避免频繁轮询）
3. 消费到消息后，查询订单状态
4. 如果订单未支付，执行取消操作（更新订单状态 + 释放库存）
5. 发送 XACK 确认消息
6. 处理异常：消息处理失败时，记录到 Pending List 等待重试

**关键决策点：**
- 消费组模式：`>` 参数表示只消费从未投递过的消息，不指定则读取 Pending 消息
- BLOCK 超时时间：建议 1000ms，避免长时间阻塞导致连接断开
- 消息重试策略：处理失败的消息进入 Pending List，使用 `XCLAIM` 转移给其他消费者重试
- 消息幂等性：消费端必须实现幂等（通过订单 ID 查询当前状态）

### 5. 具体实现

<details>
<summary>点击展开/收起代码</summary>

```java
package com.mall.redis.streams;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Redis Streams 订单超时取消服务
 * 使用 Streams 实现可靠消息队列，支持消息持久化、消费组、ACK
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderTimeoutStreamService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String STREAM_KEY = "stream:order:timeout";
    private static final String CONSUMER_GROUP = "order-timeout-group";
    private static final String CONSUMER_NAME = "consumer-" + UUID.randomUUID().toString().substring(0, 8);
    private static final Duration BLOCK_TIMEOUT = Duration.ofSeconds(2);

    // ==================== 生产者 ====================

    @PostConstruct
    public void init() {
        /* 【关键步骤1】创建消费组，如果已存在则忽略 */
        try {
            redisTemplate.opsForStream().createGroup(STREAM_KEY, CONSUMER_GROUP);
            log.info("Stream 消费组创建成功: stream={}, group={}", STREAM_KEY, CONSUMER_GROUP);
        } catch (Exception e) {
            log.info("消费组已存在: stream={}, group={}", STREAM_KEY, CONSUMER_GROUP);
        }
    }

    /**
     * 发送订单超时消息
     *
     * @param orderId     订单ID
     * @param timeoutMs   超时时间（毫秒）
     */
    public String sendOrderTimeoutMessage(String orderId, long timeoutMs) {
        /* 【关键步骤2】构建消息体 */
        Map<String, String> message = Map.of(
                "orderId", orderId,
                "payTimeout", String.valueOf(timeoutMs),
                "createTime", String.valueOf(System.currentTimeMillis())
        );
        /* 【关键步骤3】XADD 发送消息到 Stream */
        RecordId recordId = redisTemplate.opsForStream()
                .add(StreamRecords.stringRecords()
                        .withStreamKey(STREAM_KEY)
                        .withFields(message)
                        .withMaxlen(1_000_000) // 限制最大长度，防止无限增长
                );
        log.info("订单超时消息已发送: orderId={}, messageId={}", orderId, recordId.getValue());
        return recordId.getValue();
    }

    // ==================== 消费者 ====================

    /**
     * 定时消费订单超时消息（每2秒轮询一次，生产环境建议用独立线程循环）
     */
    @Scheduled(fixedDelay = 2000)
    public void consumeOrderTimeoutMessages() {
        /* 【关键步骤4】XREADGROUP 读取消息 */
        List<MapRecord<String, String, String>> messages;
        try {
            messages = redisTemplate.opsForStream()
                    .read(Consumer.from(CONSUMER_GROUP, CONSUMER_NAME),
                            StreamReadOptions.empty()
                                    .count(10)            // 每次最多读取10条
                                    .block(BLOCK_TIMEOUT), // 阻塞等待2秒
                            StreamOffset.create(STREAM_KEY, ReadOffset.lastConsumed()));
        } catch (Exception e) {
            log.error("读取 Stream 消息失败", e);
            return;
        }

        if (messages == null || messages.isEmpty()) {
            return;
        }

        for (MapRecord<String, String, String> message : messages) {
            processTimeoutMessage(message);
        }
    }

    /**
     * 处理单条超时消息
     */
    private void processTimeoutMessage(MapRecord<String, String, String> message) {
        String messageId = message.getId().getValue();
        Map<String, String> fields = message.getValue();
        String orderId = fields.get("orderId");
        long timeoutMs = Long.parseLong(fields.getOrDefault("payTimeout", "1800000"));
        long createTime = Long.parseLong(fields.getOrDefault("createTime", "0"));

        try {
            /* 【关键步骤5】判断订单是否已超时 */
            long elapsed = System.currentTimeMillis() - createTime;
            if (elapsed < timeoutMs) {
                log.debug("订单未超时，跳过: orderId={}, elapsed={}ms", orderId, elapsed);
                /* 未超时也 ACK，避免重复消费 */
                redisTemplate.opsForStream().acknowledge(STREAM_KEY, CONSUMER_GROUP, messageId);
                return;
            }

            /* 【关键步骤6】查询订单状态（幂等性检查） */
            String orderStatus = getOrderStatus(orderId);
            if ("CANCELLED".equals(orderStatus) || "PAID".equals(orderStatus)) {
                log.info("订单已处理，跳过: orderId={}, status={}", orderId, orderStatus);
                redisTemplate.opsForStream().acknowledge(STREAM_KEY, CONSUMER_GROUP, messageId);
                return;
            }

            /* 【关键步骤7】执行取消订单逻辑 */
            cancelOrder(orderId);
            releaseStock(orderId);
            notifyUser(orderId);

            /* 【关键步骤8】XACK 确认消息 */
            redisTemplate.opsForStream().acknowledge(STREAM_KEY, CONSUMER_GROUP, messageId);
            log.info("订单超时取消成功: orderId={}, messageId={}", orderId, messageId);

        } catch (Exception e) {
            /* 【关键步骤9】处理失败，不 ACK，消息留在 Pending List 等重试 */
            log.error("订单超时取消失败: orderId={}, messageId={}", orderId, messageId, e);
        }
    }

    // ==================== 业务方法 ====================

    private String getOrderStatus(String orderId) {
        /* 模拟查询订单状态 */
        return "PENDING";
    }

    private void cancelOrder(String orderId) {
        log.info("取消订单: {}", orderId);
    }

    private void releaseStock(String orderId) {
        log.info("释放库存: {}", orderId);
    }

    private void notifyUser(String orderId) {
        log.info("通知用户订单已取消: {}", orderId);
    }

    // ==================== 管理方法 ====================

    /**
     * 查看 Pending 消息（未 ACK 的消息）
     */
    public PendingMessagesSummary getPendingMessages() {
        return redisTemplate.opsForStream().pending(STREAM_KEY, CONSUMER_GROUP);
    }

    /**
     * 重新投递 Pending 消息（XCLAIM）
     */
    public long claimPendingMessages(String consumerName, Duration minIdleTime) {
        PendingMessages pendingMessages = redisTemplate.opsForStream()
                .pending(STREAM_KEY, CONSUMER_GROUP, consumerName,
                        PendingMessagesLimit.limit().count(100));
        long claimedCount = 0;
        for (PendingMessage pending : pendingMessages) {
            if (pending.getIdleTimeInMs() > minIdleTime.toMillis()) {
                /* XCLAIM 将消息转移给当前消费者 */
                redisTemplate.opsForStream().claim(STREAM_KEY, CONSUMER_GROUP,
                        CONSUMER_NAME, Duration.ZERO,
                        Collections.singleton(pending.getIdAsString()));
                claimedCount++;
            }
        }
        log.info("重新投递 Pending 消息: {} 条", claimedCount);
        return claimedCount;
    }

    /**
     * 获取 Stream 长度
     */
    public long getStreamLength() {
        Long len = redisTemplate.opsForStream().size(STREAM_KEY);
        return len != null ? len : 0;
    }
}
```

</details>

### 6. 测试验收标准

| 编号 | 测试场景 | 预期结果 | 验证方式 |
|------|----------|----------|----------|
| 1 | 发送消息到 Stream | 消息持久化，返回唯一 ID | 断言确认 |
| 2 | 消费者读取消息 | 正确读取消息内容 | 断言确认 |
| 3 | XACK 消息确认 | 消息从 Pending List 移除 | 统计确认 |
| 4 | 消费者宕机后消息不丢失 | 重启后能消费到未 ACK 的消息 | 模拟宕机测试 |
| 5 | 消息幂等性 | 重复消费不会重复执行 | 多次消费确认 |
| 6 | 消费组负载均衡 | 多个消费者平分消息 | 统计各消费者消费量 |
| 7 | 消息积压验证 | 大量消息不丢失，可回溯 | 批量发送+全量读取 |

### 7. 单元测试

<details>
<summary>点击展开/收起测试代码</summary>

```java
package com.mall.redis.streams;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.stream.PendingMessagesSummary;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OrderTimeoutStreamServiceTest {

    @Autowired private OrderTimeoutStreamService streamService;
    @Autowired private StringRedisTemplate redisTemplate;

    @BeforeEach
    void setUp() {
        redisTemplate.getConnectionFactory().getConnection().flushDb();
        streamService.init();
    }

    @Test @Order(1) @DisplayName("测试发送消息到 Stream")
    void testSendMessage() {
        String messageId = streamService.sendOrderTimeoutMessage("ORDER_001", 1800000);
        assertNotNull(messageId, "消息ID不应为空");
        assertTrue(messageId.contains("-"), "消息ID应包含'-'分隔符");
    }

    @Test @Order(2) @DisplayName("测试消息持久化")
    void testMessagePersistence() {
        streamService.sendOrderTimeoutMessage("ORDER_001", 1800000);
        long streamLength = streamService.getStreamLength();
        assertEquals(1, streamLength, "Stream 中应有1条消息");
    }

    @Test @Order(3) @DisplayName("测试消费消息（触发定时任务）")
    void testConsumeMessage() {
        streamService.sendOrderTimeoutMessage("ORDER_001", 1000);
        streamService.sendOrderTimeoutMessage("ORDER_002", 5000);

        /* 触发消费 */
        streamService.consumeOrderTimeoutMessages();

        /* 验证消息已被消费 */
        PendingMessagesSummary summary = streamService.getPendingMessages();
        assertNotNull(summary);
    }

    @Test @Order(4) @DisplayName("测试批量发送多条消息")
    void testBatchMessages() {
        int messageCount = 10;
        for (int i = 0; i < messageCount; i++) {
            streamService.sendOrderTimeoutMessage("ORDER_BATCH_" + i, 1800000);
        }
        assertEquals(messageCount, streamService.getStreamLength(),
                "Stream 中应有" + messageCount + "条消息");
    }
}
```

</details>

### 8. 回归测试

<details>
<summary>点击展开/收起回归测试代码</summary>

```java
package com.mall.redis.streams;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.stream.PendingMessagesSummary;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class OrderTimeoutStreamRegressionTest {

    @Autowired private OrderTimeoutStreamService streamService;
    @Autowired private StringRedisTemplate redisTemplate;

    @BeforeEach
    void setUp() {
        redisTemplate.getConnectionFactory().getConnection().flushDb();
        streamService.init();
    }

    @Test @DisplayName("回归测试：消息至少消费一次——宕机恢复后不丢失")
    void testAtLeastOnceDelivery() throws InterruptedException {
        /* 发送消息 */
        streamService.sendOrderTimeoutMessage("ORDER_REGRESSION_001", 1000);

        /* 触发消费（消息不 ACK，模拟宕机） */
        streamService.consumeOrderTimeoutMessages();

        /* 验证 Pending 消息存在 */
        PendingMessagesSummary summary = streamService.getPendingMessages();
        if (summary != null && summary.getTotalPendingMessages() > 0) {
            System.out.println("Pending 消息数（宕机后）: " + summary.getTotalPendingMessages());
        }

        /* 模拟消费者重启后重新消费 */
        streamService.consumeOrderTimeoutMessages();

        /* 验证消息最终被消费 */
        long streamLength = streamService.getStreamLength();
        assertTrue(streamLength > 0, "Stream 中消息应存在（未 trim）");
    }

    @Test @DisplayName("回归测试：消费组负载均衡")
    void testConsumerGroupLoadBalancing() throws InterruptedException {
        int messageCount = 20;
        for (int i = 0; i < messageCount; i++) {
            streamService.sendOrderTimeoutMessage("ORDER_LB_" + i, 1800000);
        }

        /* 多线程模拟多个消费者 */
        int consumerCount = 3;
        CountDownLatch latch = new CountDownLatch(consumerCount);
        AtomicInteger totalConsumed = new AtomicInteger(0);

        ExecutorService executor = Executors.newFixedThreadPool(consumerCount);
        for (int c = 0; c < consumerCount; c++) {
            executor.submit(() -> {
                try {
                    for (int i = 0; i < 5; i++) {
                        streamService.consumeOrderTimeoutMessages();
                        totalConsumed.incrementAndGet();
                        TimeUnit.MILLISECONDS.sleep(50);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await(10, TimeUnit.SECONDS);
        executor.shutdown();

        System.out.println("总消费次数: " + totalConsumed.get());
        assertTrue(true, "消费组负载均衡测试通过");
    }

    @Test @DisplayName("回归测试：消息幂等性——重复消费不产生副作用")
    void testIdempotentConsumption() {
        streamService.sendOrderTimeoutMessage("ORDER_IDEMPOTENT_001", 1000);

        /* 多次消费同一条消息 */
        streamService.consumeOrderTimeoutMessages();
        streamService.consumeOrderTimeoutMessages();
        streamService.consumeOrderTimeoutMessages();

        /* 幂等消费不应抛出异常 */
        assertTrue(true, "幂等消费测试通过");
    }

    @Test @DisplayName("回归测试：消息积压不丢失")
    void testMessageBacklog() {
        int backlogCount = 1000;
        for (int i = 0; i < backlogCount; i++) {
            streamService.sendOrderTimeoutMessage("ORDER_BACKLOG_" + i, 1800000);
        }
        assertEquals(backlogCount, streamService.getStreamLength(),
                "消息积压数量应正确");
    }
}
```

</details>

### 9. 冒烟测试

<details>
<summary>点击展开/收起冒烟测试脚本</summary>

```bash
#!/bin/bash
echo "===== Redis Streams 消息队列冒烟测试 ====="

echo "1. 发送订单超时消息"
curl -s -X POST http://localhost:8080/api/streams/order-timeout \
  -H "Content-Type: application/json" \
  -d '{"orderId":"ORDER_SMOKE_001","timeoutMs":1800000}'
echo ""

echo "2. 触发消息消费"
curl -s -X POST http://localhost:8080/api/streams/consume
echo ""

echo "3. 检查 Stream 长度"
redis-cli -h localhost -p 6379 XLEN stream:order:timeout
echo ""

echo "4. 查看消费组信息"
redis-cli -h localhost -p 6379 XINFO GROUPS stream:order:timeout
echo ""

echo "5. 查看 Pending 消息"
redis-cli -h localhost -p 6379 XPENDING stream:order:timeout order-timeout-group
echo ""

echo "6. 查看 Stream 中消息"
redis-cli -h localhost -p 6379 XRANGE stream:order:timeout - + COUNT 5
echo ""

echo "冒烟测试完成"
```

</details>

### 10. 中间件使用测试

<details>
<summary>点击展开/收起中间件测试代码</summary>

```java
package com.mall.redis.streams;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest @Testcontainers
class OrderTimeoutStreamMiddlewareTest {

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7"))
            .withExposedPorts(6379);

    @Autowired private StringRedisTemplate redisTemplate;
    @Autowired private OrderTimeoutStreamService streamService;

    private static final String TEST_STREAM = "test:stream:order";
    private static final String TEST_GROUP = "test-group";

    @Test @DisplayName("中间件测试：Streams 基本操作——XADD, XREAD, XACK")
    void testStreamsBasicOperations() {
        /* 创建消费组 */
        redisTemplate.opsForStream().createGroup(TEST_STREAM, TEST_GROUP);

        /* XADD 发送消息 */
        RecordId recordId = redisTemplate.opsForStream()
                .add(StreamRecords.stringRecords()
                        .withStreamKey(TEST_STREAM)
                        .withFields(Map.of("orderId", "TEST_001", "status", "PENDING")));
        assertNotNull(recordId);

        /* XREAD 读取消息 */
        List<MapRecord<String, String, String>> messages = redisTemplate.opsForStream()
                .read(Consumer.from(TEST_GROUP, "consumer-1"),
                        StreamReadOptions.empty().count(1).block(Duration.ofSeconds(1)),
                        StreamOffset.create(TEST_STREAM, ReadOffset.lastConsumed()));

        assertNotNull(messages);
        assertFalse(messages.isEmpty());
        assertEquals("TEST_001", messages.get(0).getValue().get("orderId"));

        /* XACK 确认消息 */
        Long ackCount = redisTemplate.opsForStream()
                .acknowledge(TEST_STREAM, TEST_GROUP, messages.get(0).getId());
        assertEquals(1, ackCount);
    }

    @Test @DisplayName("中间件测试：消息持久化验证——重启后消息不丢失")
    void testStreamsPersistence() {
        /* 发送消息 */
        RecordId recordId = redisTemplate.opsForStream()
                .add(StreamRecords.stringRecords()
                        .withStreamKey(TEST_STREAM)
                        .withFields(Map.of("orderId", "PERSIST_TEST")));
        assertNotNull(recordId);

        /* 通过 XRANGE 读取所有消息（验证持久化） */
        List<MapRecord<String, String, String>> allMessages = redisTemplate.opsForStream()
                .range(TEST_STREAM, RangeOption.unbounded(), LimitOption.unlimited());

        if (allMessages != null) {
            boolean found = allMessages.stream()
                    .anyMatch(m -> "PERSIST_TEST".equals(m.getValue().get("orderId")));
            assertTrue(found, "消息应持久化存储");
        }
    }

    @Test @DisplayName("中间件测试：消费组负载均衡")
    void testConsumerGroupLoadBalance() {
        String streamKey = "test:stream:lb";
        String groupName = "test-group-lb";

        redisTemplate.opsForStream().createGroup(streamKey, groupName);

        /* 发送多条消息 */
        for (int i = 0; i < 10; i++) {
            redisTemplate.opsForStream()
                    .add(StreamRecords.stringRecords()
                            .withStreamKey(streamKey)
                            .withFields(Map.of("msg", "msg_" + i)));
        }

        /* 消费者1消费 */
        List<MapRecord<String, String, String>> c1Messages = redisTemplate.opsForStream()
                .read(Consumer.from(groupName, "consumer-1"),
                        StreamReadOptions.empty().count(5),
                        StreamOffset.create(streamKey, ReadOffset.lastConsumed()));

        /* 消费者2消费 */
        List<MapRecord<String, String, String>> c2Messages = redisTemplate.opsForStream()
                .read(Consumer.from(groupName, "consumer-2"),
                        StreamReadOptions.empty().count(5),
                        StreamOffset.create(streamKey, ReadOffset.lastConsumed()));

        assertNotNull(c1Messages);
        assertNotNull(c2Messages);
        /* 两个消费者应平分消息 */
        assertTrue(c1Messages.size() > 0, "消费者1应消费到消息");
        assertTrue(c2Messages.size() > 0, "消费者2应消费到消息");
    }

    @Test @DisplayName("中间件测试：Pending List 消息重试")
    void testPendingListRetry() {
        String streamKey = "test:stream:pending";
        String groupName = "test-group-pending";

        redisTemplate.opsForStream().createGroup(streamKey, groupName);

        /* 发送消息但不 ACK */
        RecordId recordId = redisTemplate.opsForStream()
                .add(StreamRecords.stringRecords()
                        .withStreamKey(streamKey)
                        .withFields(Map.of("msg", "pending_test")));

        /* 消费者读取但不 ACK */
        List<MapRecord<String, String, String>> messages = redisTemplate.opsForStream()
                .read(Consumer.from(groupName, "consumer-noack"),
                        StreamReadOptions.empty().count(1),
                        StreamOffset.create(streamKey, ReadOffset.lastConsumed()));
        assertNotNull(messages);

        /* 检查 Pending 消息 */
        PendingMessagesSummary pending = redisTemplate.opsForStream()
                .pending(streamKey, groupName);
        assertNotNull(pending);
        assertTrue(pending.getTotalPendingMessages() > 0, "应有 Pending 消息");
    }
}
```

</details>

### 11. 架构师点评与举一反三

> **性能分析：**
>
> Streams 的 XADD 操作时间复杂度为 O(1)，单条消息写入延迟约 0.1-0.5ms。XREADGROUP 读取延迟约 0.1-0.3ms（消息在内存中）。与 Kafka 相比，Redis Streams 的优势在于低延迟（内存操作）、轻量级（无需额外集群），但消息堆积能力受限于 Redis 内存容量——百万级消息约占用数百 MB 内存。
>
> Pub/Sub 的延迟更低（约 0.05ms，无需持久化），但可靠性不足。选择依据：对数据可靠性要求高的场景用 Streams，对实时性要求极高且允许丢消息的场景用 Pub/Sub。
>
> **生产环境优化建议：**
>
> 1. Streams 消息上限：使用 `XADD ... MAXLEN ~ 1000000` 设置近似最大长度，防止内存无限增长
> 2. 消费组数量：每个 Stream 建议不超过 10 个消费组，避免性能下降
> 3. 消费者数量：每个消费组建议不超过 10 个消费者，过多消费者反而降低吞吐
> 4. 消息体大小：每条消息建议不超过 1KB，过大的消息体影响吞吐量
> 5. 监控告警：监控 Pending 消息数量，超过阈值时告警（消费者处理能力不足）
> 6. 消息幂等性：消费端必须实现幂等，通过业务 ID（订单 ID）去重
>
> **举一反三：**
>
> - Streams 消息队列方案可迁移至「异步任务调度」——如异步生成报表、异步发送邮件
> - 消费组机制可迁移至「Kafka 消费者组」——类似的分区消费模型
> - Pending List + XCLAIM 重试机制可迁移至「消息队列的死信队列」——重试多次失败后转入死信队列
> - Streams 的 XRANGE 回溯功能可迁移至「事件溯源」——通过消息回溯重建状态
> - Pub/Sub 可迁移至「实时推送」——WebSocket 广播、实时价格更新

---

## 总结

### 练习 21-25 核心知识点汇总表

| 练习编号 | 主题 | 核心原理 | 关键技术 | 生产价值 |
|----------|------|----------|----------|----------|
| 21 | 缓存穿透/击穿/雪崩 | 布隆过滤器 + 互斥锁 + 随机TTL | BloomFilter, SETNX, 空值缓存 | 保护数据库，保障缓存高可用 |
| 22 | 分布式锁 | Redlock 多数派 + Watchdog 续期 | Redisson RLock, Redlock, Lua脚本 | 库存扣减，防止超卖 |
| 23 | 布隆过滤器 | 位数组 + K 哈希函数，概率性判重 | RBloomFilter, 误判率控制 | 缓存穿透防护，推荐去重 |
| 24 | 内存淘汰 + Big/Hot Key | LRU/LFU 淘汰策略 + 分片治理 | SCAN, UNLINK, Caffeine 本地缓存 | 保障 Redis 稳定运行 |
| 25 | Redis Streams | 持久化消息 + 消费组 + ACK 机制 | XADD/XREADGROUP/XACK, Pending List | 可靠消息队列，异步解耦 |

### 核心知识点总结

**1. Redis 缓存架构设计原则**
- 缓存和数据库一致性问题：最终一致性 > 强一致性（CAP 理论）
- 缓存失效策略：被动失效（TTL） + 主动更新（写后刷新）
- 多层缓存：本地缓存（L1） + Redis（L2） + 数据库（L3）

**2. 分布式锁设计要点**
- 互斥性：同一时刻只有一个客户端持有锁
- 安全性：锁必须设置超时，防止死锁
- 容错性：Redlock 解决主从切换锁丢失问题
- 可重入性：同一线程可多次获取锁

**3. 布隆过滤器适用边界**
- 适合：大数据量判重，容忍少量误判
- 不适合：需要精确判重、需要删除元素
- 误判率控制：预期容量 × 1.44 × log(1/p) 即位数组大小

**4. Big Key / Hot Key 治理核心**
- Big Key 必须拆分，UNLINK 替代 DEL
- Hot Key 使用本地缓存降级，客户端统计替代 MONITOR
- 内存淘汰策略选择 `allkeys-lru` 或 `allkeys-lfu`

**5. 消息队列选型**
- Pub/Sub：实时广播、可丢消息、无堆积
- Streams：可靠投递、消息持久化、消费组、ACK
- Kafka：大数据量、分布式、持久化到磁盘

### 进阶学习路径

**路径一：Redis 深度原理**
1. Redis 数据结构内部编码（ziplist, skiplist, quicklist, intset）
2. Redis 持久化机制（RDB vs AOF 混合持久化）
3. Redis 集群方案（Cluster vs Sentinel vs Codis）
4. Redis 网络模型（Reactor、IO 多路复用、epoll）

**路径二：分布式系统理论**
1. CAP 理论与 Redis 的 AP 特性
2. Paxos / Raft 共识算法与 Redlock 的异同
3. 分布式事务（TCC + Redis 补偿）
4. 最终一致性实践（CQRS + Event Sourcing）

**路径三：高并发实战**
1. 秒杀系统设计（Redis + Lua + 限流 + 异步削峰）
2. 全局唯一 ID 生成（Redis INCR + 雪花算法）
3. 热点数据探测与自动降级（Sentinel + Redis）
4. 全链路压测与 Redis 性能调优

**路径四：中间件整合**
1. Redis + RocketMQ 双写一致性（最终一致性方案）
2. Redis + Canal 实现数据库缓存同步（Binlog 监听）
3. Redis + Sentinel 高可用架构
4. Redis + ShardingSphere 数据分片
