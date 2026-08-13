# Redis Skill — 缓存中间件

> **一句话定位**：Redis 是高性能键值存储系统，在 mall-micro-cloud 中承担缓存、分布式锁、会话管理、计数器等核心角色。
> **项目模块**：mall-cart-service（购物车缓存）、mall-common（Redis 配置）、mall-seckill-service（秒杀库存预热）
> **版本**：Redis 5.0.14.1 / Spring Data Redis 4.0+

---

## 1. 核心概念

### 1.1 数据结构
| 结构 | 说明 | 典型场景 | 复杂度 |
|------|------|---------|--------|
| String | 字符串/数值 | 缓存、计数器、分布式锁 | O(1) |
| Hash | 哈希表 | 购物车 skuId→quantity | O(1) 单字段 |
| List | 双向链表 | 消息队列、最新消息 | O(1) 头尾 |
| Set | 无序集合 | 标签、去重、抽奖 | O(1) 增删 |
| ZSet | 有序集合 | 排行榜、延时队列 | O(log N) |
| Stream | 消息流 (5.0+) | 消息队列、事件溯源 | O(1) |

### 1.2 持久化机制
**RDB（快照）**：SAVE 同步 / BGSAVE 异步 fork 子进程生成 dump.rdb
- 优点：全量备份，恢复快
- 缺点：丢失最后一次快照后的数据

**AOF（追加日志）**：记录每个写操作
- appendfsync always：每次写入都 fsync，最安全最慢
- appendfsync everysec：每秒 fsync，推荐
- appendfsync no：交给 OS，最快但丢数据最多

**混合持久化 (4.0+)**：aof-use-rdb-preamble yes，RDB 全量 + AOF 增量

### 1.3 高可用架构
- **主从复制**：一主多从，replicaof/slaveof，读写分离
- **哨兵模式**：redis-sentinel，自动故障转移，监控 + 通知
- **Redis Cluster**：16384 slots 数据分片，去中心化

### 1.4 过期与淘汰策略
**过期策略**：定期删除（100ms 随机抽查）+ 惰性删除（访问时检查）
**内存淘汰**：maxmemory-policy 可选：
- noeviction：不淘汰，写操作返回错误（默认）
- allkeys-lru：淘汰最近最少使用的 key
- allkeys-lfu：淘汰最不经常使用的 key (4.0+)
- volatile-lru：只在设置了 TTL 的 key 中淘汰
- volatile-ttl：淘汰 TTL 最短的 key

---

## 2. 配置模板

### 2.1 Spring Boot Redis 配置
```yaml
spring:
  data:
    redis:
      host: 192.168.150.101
      port: 6379
      password: ${REDIS_PASSWORD:}
      database: 0
      timeout: 3000ms
      lettuce:
        pool:
          max-active: 16
          max-idle: 8
          min-idle: 4
          max-wait: 200ms
```

### 2.2 RedisConfig 配置类
```java
package itcast.cloud.mall.common.config;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.jsontype.impl.LazyValidatorPolyForBasicTypeValidator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

@Configuration
public class RedisConfig {

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);

        Jackson2JsonRedisSerializer<Object> serializer = new Jackson2JsonRedisSerializer<>(Object.class);
        ObjectMapper mapper = new ObjectMapper();
        mapper.setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.ANY);
        mapper.activateDefaultTyping(LazyValidatorPolyForBasicTypeValidator.instance,
                ObjectMapper.DefaultTyping.NON_FINAL);
        serializer.setObjectMapper(mapper);

        StringRedisSerializer stringSerializer = new StringRedisSerializer();
        template.setKeySerializer(stringSerializer);
        template.setValueSerializer(serializer);
        template.setHashKeySerializer(stringSerializer);
        template.setHashValueSerializer(serializer);
        template.afterPropertiesSet();
        return template;
    }
}
```

---

## 3. 代码示例

### 3.1 缓存工具类
```java
package itcast.cloud.mall.common.util;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
public class CacheService {

    private final RedisTemplate<String, Object> redisTemplate;

    public void set(String key, Object value) {
        redisTemplate.opsForValue().set(key, value);
    }

    public void set(String key, Object value, long timeout, TimeUnit unit) {
        redisTemplate.opsForValue().set(key, value, timeout, unit);
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key) {
        return (T) redisTemplate.opsForValue().get(key);
    }

    public Boolean delete(String key) {
        return redisTemplate.delete(key);
    }

    public Boolean expire(String key, long timeout, TimeUnit unit) {
        return redisTemplate.expire(key, timeout, unit);
    }

    public Long getExpire(String key, TimeUnit unit) {
        return redisTemplate.getExpire(key, unit);
    }

    public Boolean hasKey(String key) {
        return redisTemplate.hasKey(key);
    }

    public Long increment(String key, long delta) {
        return redisTemplate.opsForValue().increment(key, delta);
    }

    public void hSet(String key, String hashKey, Object value) {
        redisTemplate.opsForHash().put(key, hashKey, value);
    }

    @SuppressWarnings("unchecked")
    public <T> T hGet(String key, String hashKey) {
        return (T) redisTemplate.opsForHash().get(key, hashKey);
    }

    public Long hIncrement(String key, String hashKey, long delta) {
        return redisTemplate.opsForHash().increment(key, hashKey, delta);
    }

    public Map<Object, Object> hGetAll(String key) {
        return redisTemplate.opsForHash().entries(key);
    }

    public Long hDelete(String key, Object... hashKeys) {
        return redisTemplate.opsForHash().delete(key, hashKeys);
    }

    public Boolean setNx(String key, String value, long timeout, TimeUnit unit) {
        return redisTemplate.opsForValue().setIfAbsent(key, value, timeout, unit);
    }
}
```

### 3.2 分布式锁
```java
package itcast.cloud.mall.common.util;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
public class RedisDistributedLock {

    private final RedisTemplate<String, Object> redisTemplate;

    public boolean tryLock(String key, String value, long expire, TimeUnit unit) {
        return Boolean.TRUE.equals(
            redisTemplate.opsForValue().setIfAbsent(key, value, expire, unit)
        );
    }

    public boolean unlock(String key, String value) {
        String script = "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                        "return redis.call('del', KEYS[1]) " +
                        "else return 0 end";
        Long result = redisTemplate.execute(
            connection -> connection.eval(
                script.getBytes(),
                org.springframework.data.redis.connection.ReturnType.INTEGER,
                1,
                key.getBytes(),
                value.getBytes()
            ),
            true
        );
        return Long.valueOf(1).equals(result);
    }
}
```

### 3.3 购物车缓存
```java
@Service
public class CartCachingService {
    private static final String CART_PREFIX = "cart:";
    @Autowired
    private CacheService cacheService;

    public void addItem(Long userId, Long skuId, Integer quantity) {
        String key = CART_PREFIX + userId;
        cacheService.hIncrement(key, String.valueOf(skuId), quantity);
        cacheService.expire(key, 7, TimeUnit.DAYS);
    }

    public void removeItem(Long userId, Long skuId) {
        cacheService.hDelete(CART_PREFIX + userId, String.valueOf(skuId));
    }

    public Map<Object, Object> getCart(Long userId) {
        return cacheService.hGetAll(CART_PREFIX + userId);
    }

    public void clearCart(Long userId) {
        cacheService.delete(CART_PREFIX + userId);
    }
}
```

---

## 4. 场景实战

### 4.1 缓存穿透
**问题**：查询不存在的数据，大量请求穿透缓存直达数据库。
**方案**：布隆过滤器 + 缓存空值（短 TTL）。
```java
public <T> T queryWithProtection(String key, Callable<T> dbQuery, long expire, TimeUnit unit) {
    T result = cacheService.get(key);
    if (result != null) return result;
    // 互斥锁
    String lockKey = "lock:" + key;
    if (cacheService.setNx(lockKey, "1", 10, TimeUnit.SECONDS)) {
        try {
            result = dbQuery.call();
            cacheService.set(key, result, result == null ? 60 : expire, unit);
            return result;
        } finally {
            cacheService.delete(lockKey);
        }
    }
    return null;
}
```

### 4.2 缓存击穿
**问题**：热点 key 失效瞬间，大量请求并发打到数据库。
**方案**：互斥锁 + 逻辑过期（后台异步更新）。

### 4.3 缓存雪崩
**问题**：大量 key 同时过期，数据库被打崩。
**方案**：过期时间加随机值 + 多级缓存。
```java
public void setWithRandomExpire(String key, Object value, long baseExpire) {
    long random = baseExpire + ThreadLocalRandom.current().nextLong(60, 300);
    cacheService.set(key, value, random, TimeUnit.SECONDS);
}
```

---

## 5. 面试必备

| 问题 | 要点 |
|------|------|
| Redis 为什么快？ | 纯内存、单线程、IO 多路复用、高效数据结构 |
| 过期策略 | 定期删除（100ms 随机抽样）+ 惰性删除 |
| 内存淘汰策略 | noeviction/allkeys-lru/allkeys-lfu/volatile-lru/volatile-ttl |
| 缓存穿透/击穿/雪崩 | 见上节场景实战 |
| 分布式锁 | SET NX EX + Lua 脚本 / Redisson RLock |
| 主从复制原理 | 全量复制（RDB）+ 增量复制（repl_backlog）|
| 哨兵模式 | 监控 → 主观下线 → 客观下线 → 选举 → 故障转移 |
| 缓存一致性 | Cache Aside Pattern：先更新 DB，再删缓存 |
| Redis 事务 | MULTI/EXEC 乐观锁，WATCH 实现 CAS |
| 缓存与 DB 一致性 | 延迟双删、CANAL 订阅 binlog |

---

## 6. 故障排查

### 6.1 慢查询
```bash
redis-cli CONFIG SET slowlog-log-slower-than 10000
redis-cli SLOWLOG GET 10
redis-cli SLOWLOG LEN
```

### 6.2 大 Key
```bash
redis-cli --bigkeys
redis-cli MEMORY USAGE <key>
redis-cli DEBUG OBJECT <key>
```

### 6.3 内存分析
```bash
redis-cli INFO memory
redis-cli DBSIZE
redis-cli INFO keyspace
```

### 6.4 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 连接超时 | CLIENT LIST、INFO clients | 扩大连接池、maxclients |
| 缓存雪崩 | INFO keyspace 检查 TTL | 过期时间随机化、本地缓存 |
| 主从延迟 | INFO replication lag | 优化网络、调整 min-replicas-max-lag |
| 内存暴涨 | MEMORY STATS、INFO memory | 设置 maxmemory、大 key 拆分 |
| Fork 阻塞 | INFO persistence rdb_bgsave | 优化内存、调整 rdb 策略 |

---

## 7. 参考链接

- [Redis 官方文档](https://redis.io/docs/)
- [Spring Data Redis 参考](https://docs.spring.io/spring-data/redis/docs/current/reference/html/)
- [Redisson 官方文档](https://redisson.org/docs/)