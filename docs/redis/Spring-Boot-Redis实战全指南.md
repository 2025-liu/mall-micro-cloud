# Spring Boot Redis 实战全指南

> **版本**: Spring Boot 3.5+ / Spring Data Redis 4.0+ / Java 17+
> **更新日期**: 2026-06-19
> **核心理念**: 举一反三、融会贯通、知其然更要知其所以然

---

## 目录

1. [用户故事](#用户故事)
2. [业务流程描述](#业务流程描述)
3. [逻辑思维链实现](#逻辑思维链实现)
4. [Redis 核心概念与数据结构](#redis-核心概念与数据结构)
5. [Spring Boot 集成配置](#spring-boot-集成配置)
6. [核心场景实战](#核心场景实战)
   - [场景一: 缓存加速](#场景一-缓存加速)
   - [场景二: 分布式锁](#场景二-分布式锁)
   - [场景三: 分布式会话](#场景三-分布式会话)
   - [场景四: 消息队列](#场景四-消息队列)
   - [场景五: 排行榜系统](#场景五-排行榜系统)
   - [场景六: 限流器](#场景六-限流器)
   - [场景七: 发布订阅](#场景七-发布订阅)
   - [场景八: 位图与HyperLogLog](#场景八-位图与hyperloglog)
7. [缓存三大经典问题](#缓存三大经典问题)
8. [单元测试实践](#单元测试实践)
9. [生产环境最佳实践](#生产环境最佳实践)
10. [Redis 15道实战题目](#redis-15道实战题目)

---

## 用户故事

### 故事一: 商品详情页缓存加速

**作为** 电商系统的用户
**我希望** 访问商品详情页时能快速加载
**以便于** 节省时间并获得流畅的购物体验

**验收标准**:
- 商品详情页响应时间 < 100ms
- 缓存命中率达到 95% 以上
- 支持缓存自动刷新机制

### 故事二: 秒杀系统库存扣减

**作为** 参与秒杀活动的用户
**我希望** 系统能公平处理我的订单请求
**以便于** 防止超卖和恶意刷单

**验收标准**:
- 使用分布式锁保证原子性操作
- 库存扣减支持原子递减
- 高并发场景下数据一致性保证

### 故事三: 分布式Session共享

**作为** 多实例部署的应用系统
**我希望** 用户Session能在所有实例间共享
**以便于** 实现无缝的用户登录状态

**验收标准**:
- 支持集群部署Session共享
- Session过期时间可配置
- 支持Session事件监听

---

## 业务流程描述

### 商品详情缓存流程

```
┌─────────────┐
│ 用户请求商品 │
└──────┬──────┘
       │
       ▼
┌─────────────────────┐
│ 检查Redis缓存是否存在 │
└──────┬──────────────┘
       │
       ├─────────────┐      存在
       │             ▼
       │    ┌────────────────┐
       │    │ 返回缓存数据     │
       │    └────────────────┘
       │
       │ 不存在
       ▼
┌─────────────────────┐
│ 查询数据库获取数据   │
└──────┬──────────────┘
       │
       ▼
┌─────────────────────┐
│ 写入Redis缓存       │
└──────┬──────────────┘
       │
       ▼
┌─────────────────────┐
│ 返回数据给用户       │
└─────────────────────┘
```

### 分布式锁库存扣减流程

```
┌──────────────────┐
│ 用户发起秒杀请求  │
└────────┬─────────┘
         │
         ▼
┌────────────────────┐
│ 尝试获取分布式锁    │
└────────┬───────────┘
         │
    ┌────┴────┐
    │         │
   失败      成功
    │         │
    ▼         ▼
┌────────┐ ┌─────────────────┐
│ 返回   │ │ 检查库存是否充足 │
│ 失败   │ └────────┬────────┘
└────────┘          │
              ┌────┴────┐
              │         │
            充足      不足
              │         │
              ▼         ▼
     ┌──────────────┐ ┌────────┐
     │ 原子扣减库存  │ │ 释放锁 │
     └──────┬───────┘ │ 返回   │
            │         └────────┘
            ▼
     ┌──────────────┐
     │ 创建订单     │
     └──────┬───────┘
            │
            ▼
     ┌──────────────┐
     │ 释放分布式锁  │
     └──────┬───────┘
            │
            ▼
     ┌──────────────┐
     │ 返回成功     │
     └──────────────┘
```

---

## 逻辑思维链实现

### 为什么选择Redis?

```
传统数据库瓶颈
       │
       ├─► 磁盘I/O瓶颈 → 内存数据库
       │
       ├─► 单表数据量大 → 数据分片
       │
       └─► 复杂查询慢 → 简单KV存储
              │
              ▼
         Redis诞生
              │
              ├─► 内存存储,速度极快
              ├─► 丰富数据结构
              ├─► 持久化支持
              └─► 分布式集群支持
```

### Redis数据结构选择思维链

```
需求分析
    │
    ├─► 简单KV存储?
    │       └─► String (最基础)
    │
    ├─► 需要存储对象?
    │       ├─► Hash (字段级别操作)
    │       └─► JSON String (Redis OM Spring)
    │
    ├─► 需要列表/队列?
    │       └─► List (双向列表)
    │
    ├─► 需要去重集合?
    │       └─► Set (无序唯一)
    │
    ├─► 需要排序?
    │       └─► ZSet (有序唯一)
    │
    ├─► 需要位操作?
    │       └─► Bitmap (位图)
    │
    ├─► 需要基数统计?
    │       └─► HyperLogLog (去重计数)
    │
    └─► 需要地理位置?
            └─► Geo (地理坐标)
```

---

## Redis核心概念与数据结构

### 五大基础数据结构

| 数据结构 | 特点 | 典型场景 | 底层实现 |
|---------|------|---------|---------|
| String | 最基础,可存储任意类型 | 缓存、计数器、分布式锁 | SDS(Simple Dynamic String) |
| Hash | 字段-值映射,适合存储对象 | 用户信息、商品属性 | 哈希表+压缩列表 |
| List | 有序可重复,支持双向操作 | 消息队列、最新列表 | 压缩列表+双向链表 |
| Set | 无序唯一元素 | 标签、社交关系 | 哈希表+整数集合 |
| ZSet | 有序唯一元素 | 排行榜、延时队列 | 跳表+哈希表 |

### Redis内部编码优化

```
┌─────────────────────────────────────────────────┐
│                  Redis Object                    │
├─────────────────────────────────────────────────┤
│  type: 数据类型 (STRING, LIST, HASH...)         │
│  encoding: 编码方式                              │
│  ptr: 指向底层实现                                │
│  refcount: 引用计数                               │
│  lru: 最近访问时间                                │
└─────────────────────────────────────────────────┘

编码转换示例 (Hash):
┌─────────────────┐
│ 元素数量 <= 512  │ ──► 压缩列表 (ziplist)
│ 且单值 <= 64字节 │     内存紧凑
└─────────────────┘
         │ 超过阈值
         ▼
┌─────────────────┐
│  哈希表 (hashtable)│     查询O(1)
└─────────────────┘
```

### 为什么Redis快?

```
1. 纯内存操作
   ┌──────────┐
   │ CPU → 内存 │ 毫秒级
   └──────────┘
   vs
   ┌──────────┐
   │ CPU → 磁盘 │ 秒级
   └──────────┘

2. 单线程模型 (避免上下文切换)
   ┌─────────────────┐
   │ 主线程: 事件循环  │
   │ ├─► 文件事件     │
   │ └─► 时间事件     │
   └─────────────────┘

3. IO多路复用
   ┌──────────┐
   │ epoll    │ 单线程处理多连接
   │ select   │
   │ kqueue   │
   └──────────┘

4. 高效数据结构
   ┌──────────────────┐
   │ SDS: O(1)长度获取 │
   │ 跳表: O(logN)查询 │
   │ 哈希表: O(1)操作  │
   └──────────────────┘
```

---

## Spring Boot集成配置

### 依赖配置

```xml
<!-- pom.xml -->
<dependencies>
    <!-- Spring Boot Starter Data Redis -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-data-redis</artifactId>
    </dependency>

    <!-- Spring Boot Starter Cache -->
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-cache</artifactId>
    </dependency>

    <!-- Spring Session Data Redis (可选) -->
    <dependency>
        <groupId>org.springframework.session</groupId>
        <artifactId>spring-session-data-redis</artifactId>
    </dependency>

    <!-- Lettuce连接池 (推荐) -->
    <dependency>
        <groupId>org.apache.commons</groupId>
        <artifactId>commons-pool2</artifactId>
    </dependency>

    <!-- Jackson序列化支持 -->
    <dependency>
        <groupId>com.fasterxml.jackson.core</groupId>
        <artifactId>jackson-databind</artifactId>
    </dependency>
</dependencies>
```

### 配置文件

```yaml
# application.yml
spring:
  data:
    redis:
      # 单机模式
      host: localhost
      port: 6379
      password: ${REDIS_PASSWORD:}
      database: 0
      timeout: 5000ms

      # 连接池配置 (Lettuce)
      lettuce:
        pool:
          max-active: 20      # 最大连接数
          max-idle: 10        # 最大空闲连接
          min-idle: 5         # 最小空闲连接
          max-wait: 3000ms    # 获取连接最大等待时间

      # 集群模式 (可选)
      # cluster:
      #   nodes:
      #     - 192.168.1.1:6379
      #     - 192.168.1.2:6379
      #     - 192.168.1.3:6379
      #   max-redirects: 3

  # 缓存配置
  cache:
    type: redis
    redis:
      time-to-live: 600000ms  # 缓存过期时间10分钟
      cache-null-values: false # 不缓存null值
      key-prefix: "mall:"     # 缓存key前缀
      use-key-prefix: true

  # Session配置 (可选)
  session:
    store-type: redis
    redis:
      namespace: "mall:session"
```

### RedisTemplate配置类

<details>
<summary>💻 点击展开/收起代码 - RedisConfig.java</summary>

```java
package com.mall.redis.config;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.jsontype.impl.LaissezFaireSubTypeValidator;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Redis配置类
 *
 * <p>为什么需要自定义序列化?
 * <ul>
 *   <li>默认JDK序列化不可读,占用空间大</li>
 *   <li>JSON序列化可读性好,但需要类型信息</li>
 *   <li>String序列化适合简单KV场景</li>
 * </ul>
 */
@Configuration
@EnableCaching
public class RedisConfig {

    /**
     * 自定义RedisTemplate
     * 使用JSON序列化,便于查看和调试
     */
    @Bean
    public RedisTemplate<String, Object> redisTemplate(
            RedisConnectionFactory connectionFactory) {

        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        // 创建JSON序列化器
        GenericJackson2JsonRedisSerializer jsonSerializer =
            createJsonSerializer();

        // Key使用String序列化
        template.setKeySerializer(new StringRedisSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());

        // Value使用JSON序列化
        template.setValueSerializer(jsonSerializer);
        template.setHashValueSerializer(jsonSerializer);

        template.afterPropertiesSet();
        return template;
    }

    /**
     * StringRedisTemplate
     * 适用于String类型操作,性能更好
     */
    @Bean
    public StringRedisTemplate stringRedisTemplate(
            RedisConnectionFactory connectionFactory) {

        StringRedisTemplate template = new StringRedisTemplate();
        template.setConnectionFactory(connectionFactory);
        return template;
    }

    /**
     * 缓存管理器
     * 支持不同缓存名称使用不同过期时间
     */
    @Bean
    public CacheManager cacheManager(RedisConnectionFactory factory) {

        // 默认配置
        RedisCacheConfiguration defaultConfig = RedisCacheConfiguration
            .defaultCacheConfig()
            .entryTtl(Duration.ofMinutes(10))
            .serializeKeysWith(
                RedisSerializationContext.SerializationPair
                    .fromSerializer(new StringRedisSerializer()))
            .serializeValuesWith(
                RedisSerializationContext.SerializationPair
                    .fromSerializer(createJsonSerializer()))
            .disableCachingNullValues();

        // 特定缓存的配置
        Map<String, RedisCacheConfiguration> cacheConfigurations =
            new HashMap<>();

        // 商品缓存: 30分钟
        cacheConfigurations.put("product",
            defaultConfig.entryTtl(Duration.ofMinutes(30)));

        // 用户缓存: 1小时
        cacheConfigurations.put("user",
            defaultConfig.entryTtl(Duration.ofHours(1)));

        // 验证码缓存: 5分钟
        cacheConfigurations.put("captcha",
            defaultConfig.entryTtl(Duration.ofMinutes(5)));

        return RedisCacheManager.builder(factory)
            .cacheDefaults(defaultConfig)
            .withInitialCacheConfigurations(cacheConfigurations)
            .transactionAware()
            .build();
    }

    /**
     * 创建JSON序列化器
     */
    private GenericJackson2JsonRedisSerializer createJsonSerializer() {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.setVisibility(PropertyAccessor.ALL,
            JsonAutoDetect.Visibility.ANY);
        objectMapper.activateDefaultTyping(
            LaissezFaireSubTypeValidator.instance,
            ObjectMapper.DefaultTyping.NON_FINAL);
        objectMapper.registerModule(new JavaTimeModule());

        return new GenericJackson2JsonRedisSerializer(objectMapper);
    }
}
```

</details>

---

## 核心场景实战

### 场景一: 缓存加速

#### 业务场景

商品详情页是电商系统的高频访问页面,直接查库会导致:
- 数据库压力大
- 响应时间长
- 用户体验差

#### 实体类

<details>
<summary>💻 点击展开/收起代码 - Product.java</summary>

```java
package com.mall.product.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.redis.core.RedisHash;
import org.springframework.data.redis.core.index.Indexed;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品实体
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@RedisHash(value = "product", timeToLive = 1800) // Redis Hash存储,30分钟过期
public class Product implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    private Long id;

    @Indexed  // 创建索引,支持按名称查询
    private String name;

    private String subTitle;

    private BigDecimal price;

    private Integer stock;

    private Integer status;

    private Long categoryId;

    private String mainImage;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
```

</details>

#### 缓存服务实现

<details>
<summary>💻 点击展开/收起代码 - ProductCacheService.java</summary>

```java
package com.mall.product.service.impl;

import com.mall.product.entity.Product;
import com.mall.product.mapper.ProductMapper;
import com.mall.product.service.ProductCacheService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * 商品缓存服务实现
 *
 * <p>缓存策略分析:
 * <pre>
 * 1. Cache-Aside Pattern (旁路缓存):
 *    - 读: 先查缓存,未命中再查DB并写入缓存
 *    - 写: 先更新DB,再删除缓存
 *
 * 2. 为什么删除而不是更新缓存?
 *    - 更新缓存需要两次序列化,开销大
 *    - 并发写可能导致脏数据
 *    - 懒加载更符合实际访问模式
 * </pre>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProductCacheServiceImpl implements ProductCacheService {

    private final ProductMapper productMapper;
    private final RedisTemplate<String, Object> redisTemplate;

    private static final String CACHE_KEY_PREFIX = "product:";
    private static final String LOCK_KEY_PREFIX = "lock:product:";
    private static final long LOCK_EXPIRE_TIME = 10; // 秒

    /**
     * 查询商品详情 (Cache-Aside模式)
     *
     * <p>使用Spring Cache注解简化缓存操作
     */
    @Override
    @Cacheable(value = "product", key = "#id", unless = "#result == null")
    public Product getProductById(Long id) {
        log.info("查询数据库获取商品: {}", id);
        return productMapper.selectById(id);
    }

    /**
     * 手动实现缓存逻辑 (用于理解底层原理)
     *
     * <p>流程图:
     * <pre>
     * 请求 → 检查缓存 → 命中? → 返回
     *                    ↓ 否
     *              获取分布式锁 → 成功? → 查DB → 写缓存 → 返回
     *                              ↓ 否
     *                           等待重试
     * </pre>
     */
    @Override
    public Product getProductByIdManual(Long id) {
        String cacheKey = CACHE_KEY_PREFIX + id;

        // 1. 尝试从缓存获取
        Object cachedValue = redisTemplate.opsForValue().get(cacheKey);
        if (cachedValue != null) {
            log.debug("缓存命中: {}", id);
            return (Product) cachedValue;
        }

        // 2. 缓存未命中,尝试获取锁防止缓存击穿
        String lockKey = LOCK_KEY_PREFIX + id;
        Boolean locked = false;

        try {
            locked = redisTemplate.opsForValue()
                .setIfAbsent(lockKey, "1", LOCK_EXPIRE_TIME, TimeUnit.SECONDS);

            if (Boolean.TRUE.equals(locked)) {
                // 获取锁成功,查询数据库
                log.info("获取锁成功,查询数据库: {}", id);
                Product product = productMapper.selectById(id);

                if (product != null) {
                    // 写入缓存,设置随机过期时间防止缓存雪崩
                    long expireTime = 1800 + (long)(Math.random() * 300);
                    redisTemplate.opsForValue()
                        .set(cacheKey, product, expireTime, TimeUnit.SECONDS);
                }

                return product;
            } else {
                // 获取锁失败,等待并重试
                log.info("获取锁失败,等待重试: {}", id);
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return getProductByIdManual(id); // 递归重试
            }
        } finally {
            // 释放锁
            if (Boolean.TRUE.equals(locked)) {
                redisTemplate.delete(lockKey);
            }
        }
    }

    /**
     * 更新商品 (先更新DB,再删除缓存)
     */
    @Override
    @CacheEvict(value = "product", key = "#product.id")
    public boolean updateProduct(Product product) {
        log.info("更新商品: {}", product.getId());

        int rows = productMapper.updateById(product);
        return rows > 0;
    }

    /**
     * 使用Lua脚本保证原子性更新
     *
     * <p>为什么使用Lua?
     * <ul>
     *   <li>Redis单线程执行Lua,保证原子性</li>
     *   <li>减少网络往返次数</li>
     *   <li>复杂逻辑封装在服务端</li>
     * </ul>
     */
    @Override
    public boolean updateProductWithLua(Product product) {
        String luaScript = """
            -- 删除缓存
            redis.call('DEL', KEYS[1])
            -- 返回成功
            return 1
            """;

        String cacheKey = CACHE_KEY_PREFIX + product.getId();

        // 使用事务保证DB和缓存一致性
        redisTemplate.execute(new SessionCallback<Void>() {
            @Override
            public Void execute(RedisOperations operations) throws DataAccessException {
                operations.multi(); // 开启事务

                try {
                    // 更新数据库
                    productMapper.updateById(product);

                    // 删除缓存 (在事务中)
                    operations.delete(cacheKey);

                    operations.exec(); // 提交事务
                } catch (Exception e) {
                    operations.discard(); // 回滚事务
                    throw e;
                }

                return null;
            }
        });

        return true;
    }

    /**
     * 批量获取商品 (使用Pipeline优化)
     *
     * <p>Pipeline优势:
     * <pre>
     * 普通模式: 请求1 → 响应1 → 请求2 → 响应2 → ...
     * Pipeline: 请求1 → 请求2 → ... → 响应1 → 响应2 → ...
     * </pre>
     */
    @Override
    public List<Product> batchGetProducts(List<Long> ids) {
        List<Object> results = redisTemplate.executePipelined(
            new SessionCallback<Object>() {
                @Override
                public Object execute(RedisOperations operations) {
                    for (Long id : ids) {
                        operations.opsForValue().get(CACHE_KEY_PREFIX + id);
                    }
                    return null; // Pipeline必须返回null
                }
            }
        );

        return results.stream()
            .filter(Objects::nonNull)
            .map(obj -> (Product) obj)
            .collect(Collectors.toList());
    }

    /**
     * 缓存预热
     *
     * <p>应用启动时加载热点数据到缓存
     */
    @Override
    public void warmUpCache() {
        log.info("开始缓存预热...");

        // 查询热门商品ID列表
        List<Long> hotProductIds = productMapper.selectHotProductIds(100);

        // 批量加载到缓存
        for (Long id : hotProductIds) {
            getProductById(id);
        }

        log.info("缓存预热完成,共预热{}个商品", hotProductIds.size());
    }
}
```

</details>

#### 单元测试

<details>
<summary>🧪 点击展开/收起代码 - ProductCacheServiceTest.java (单元测试)</summary>

```java
package com.mall.product.service;

import com.mall.product.entity.Product;
import com.mall.product.mapper.ProductMapper;
import com.mall.product.service.impl.ProductCacheServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 商品缓存服务单元测试
 */
@ExtendWith(MockitoExtension.class)
class ProductCacheServiceTest {

    @Mock
    private ProductMapper productMapper;

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private ValueOperations<String, Object> valueOperations;

    @InjectMocks
    private ProductCacheServiceImpl productService;

    private Product testProduct;

    @BeforeEach
    void setUp() {
        testProduct = Product.builder()
            .id(1L)
            .name("测试商品")
            .price(new BigDecimal("99.99"))
            .stock(100)
            .status(1)
            .createTime(LocalDateTime.now())
            .build();

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    }

    @Test
    @DisplayName("缓存命中场景")
    void testCacheHit() {
        // Given
        when(valueOperations.get(anyString())).thenReturn(testProduct);

        // When
        Product result = productService.getProductByIdManual(1L);

        // Then
        assertNotNull(result);
        assertEquals("测试商品", result.getName());
        verify(productMapper, never()).selectById(any()); // 未查库
    }

    @Test
    @DisplayName("缓存未命中场景")
    void testCacheMiss() {
        // Given
        when(valueOperations.get(anyString())).thenReturn(null);
        when(valueOperations.setIfAbsent(anyString(), any(), anyLong(), any()))
            .thenReturn(true);
        when(productMapper.selectById(1L)).thenReturn(testProduct);

        // When
        Product result = productService.getProductByIdManual(1L);

        // Then
        assertNotNull(result);
        assertEquals("测试商品", result.getName());
        verify(productMapper, times(1)).selectById(1L); // 查库一次
        verify(valueOperations, times(1)).set(anyString(), any(), anyLong(), any());
    }

    @Test
    @DisplayName("并发获取锁失败重试")
    void testLockAcquisitionFailed() {
        // Given
        when(valueOperations.get(anyString()))
            .thenReturn(null)           // 第一次未命中
            .thenReturn(testProduct);   // 重试时命中
        when(valueOperations.setIfAbsent(anyString(), any(), anyLong(), any()))
            .thenReturn(false);         // 获取锁失败

        // When
        Product result = productService.getProductByIdManual(1L);

        // Then
        assertNotNull(result);
        assertEquals("测试商品", result.getName());
    }
}
```

</details>

---

### 场景二: 分布式锁

#### 业务场景

秒杀场景需要保证:
- 库存扣减原子性
- 防止超卖
- 高并发下数据一致性

#### 分布式锁原理

```
分布式锁的核心要求:
┌──────────────────────────────────────┐
│ 1. 互斥性: 任意时刻只有一个客户端持有锁  │
│ 2. 防死锁: 锁必须能自动释放             │
│ 3. 容错性: 即使Redis节点宕机也能正常工作  │
│ 4. 可重入: 同一线程可多次获取同一把锁     │
└──────────────────────────────────────┘

Redis实现方案对比:
┌──────────────────────────────────────────────┐
│ 方案一: SETNX + EXPIRE (不推荐)               │
│   问题: 非原子操作,可能死锁                    │
├──────────────────────────────────────────────┤
│ 方案二: SET key value NX EX seconds (推荐)    │
│   优势: 原子操作,设置值和过期时间              │
├──────────────────────────────────────────────┤
│ 方案三: Redisson (生产推荐)                   │
│   优势: 可重入锁、看门狗续期、红锁             │
└──────────────────────────────────────────────┘
```

#### RedisTemplate实现简单分布式锁

<details>
<summary>💻 点击展开/收起代码 - SimpleDistributedLock.java</summary>

```java
package com.mall.redis.lock;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 简单分布式锁实现
 *
 * <p>重要: 生产环境推荐使用Redisson
 *
 * <p>实现原理:
 * <pre>
 * 加锁:
 *   SET lock_key unique_value NX EX expire_time
 *   └─► NX: 不存在才设置
 *   └─► EX: 设置过期时间
 *
 * 解锁 (Lua脚本保证原子性):
 *   if redis.call("GET", KEYS[1]) == ARGV[1] then
 *       return redis.call("DEL", KEYS[1])
 *   else
 *       return 0
 *   end
 * </pre>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SimpleDistributedLock {

    private final RedisTemplate<String, String> redisTemplate;

    private static final String LOCK_PREFIX = "lock:";
    private static final String UNLOCK_SCRIPT =
        "if redis.call('GET', KEYS[1]) == ARGV[1] then " +
        "    return redis.call('DEL', KEYS[1]) " +
        "else " +
        "    return 0 " +
        "end";

    /**
     * 尝试获取锁
     *
     * @param lockKey 锁的key
     * @param expireTime 过期时间(秒)
     * @return 锁的唯一标识,用于解锁
     */
    public String tryLock(String lockKey, long expireTime) {
        String key = LOCK_PREFIX + lockKey;
        String value = UUID.randomUUID().toString();

        Boolean success = redisTemplate.opsForValue()
            .setIfAbsent(key, value, expireTime, TimeUnit.SECONDS);

        if (Boolean.TRUE.equals(success)) {
            log.debug("获取锁成功: key={}, value={}", key, value);
            return value;
        }

        log.debug("获取锁失败: key={}", key);
        return null;
    }

    /**
     * 尝试获取锁 (带等待时间)
     *
     * @param lockKey 锁的key
     * @param waitTime 等待时间(毫秒)
     * @param expireTime 过期时间(秒)
     * @return 锁的唯一标识
     */
    public String tryLock(String lockKey, long waitTime, long expireTime)
            throws InterruptedException {

        String key = LOCK_PREFIX + lockKey;
        String value = UUID.randomUUID().toString();
        long startTime = System.currentTimeMillis();

        while (true) {
            Boolean success = redisTemplate.opsForValue()
                .setIfAbsent(key, value, expireTime, TimeUnit.SECONDS);

            if (Boolean.TRUE.equals(success)) {
                log.debug("获取锁成功: key={}, value={}", key, value);
                return value;
            }

            // 检查是否超时
            if (System.currentTimeMillis() - startTime > waitTime) {
                log.warn("获取锁超时: key={}", key);
                return null;
            }

            // 短暂休眠后重试
            Thread.sleep(50);
        }
    }

    /**
     * 释放锁
     *
     * <p>使用Lua脚本保证原子性:
     * <ul>
     *   <li>先检查锁是否属于当前客户端</li>
     *   <li>只有锁的持有者才能释放锁</li>
     * </ul>
     */
    public boolean releaseLock(String lockKey, String lockValue) {
        String key = LOCK_PREFIX + lockKey;

        // 执行Lua脚本
        Long result = redisTemplate.execute(
            redisTemplate.getConnectionFactory().getScriptExecutor(),
            (connection) -> connection.eval(
                UNLOCK_SCRIPT.getBytes(),
                org.springframework.data.redis.core.script.ScriptType.readOnly(),
                1,
                key.getBytes(),
                lockValue.getBytes()
            ),
            true
        );

        boolean released = Long.valueOf(1L).equals(result);
        if (released) {
            log.debug("释放锁成功: key={}", key);
        } else {
            log.warn("释放锁失败(锁已被其他客户端持有或已过期): key={}", key);
        }

        return released;
    }

    /**
     * 检查锁是否存在
     */
    public boolean isLocked(String lockKey) {
        String key = LOCK_PREFIX + lockKey;
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }
}
```

</details>

#### Redisson分布式锁实现 (生产推荐)

<details>
<summary>💻 点击展开/收起代码 - Redisson配置和实现</summary>

```xml
<!-- 添加Redisson依赖 -->
<dependency>
    <groupId>org.redisson</groupId>
    <artifactId>redisson-spring-boot-starter</artifactId>
    <version>3.27.0</version>
</dependency>
```

```java
package com.mall.redis.lock;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Redisson分布式锁
 *
 * <p>Redisson优势:
 * <ul>
 *   <li>可重入锁: 支持同一线程多次获取锁</li>
 *   <li>看门狗机制: 自动续期,防止业务执行超时</li>
 *   <li>红锁(RedLock): 多Redis节点高可用</li>
 *   <li>读写锁: 支持读写分离场景</li>
 *   <li>信号量/闭锁: 支持更复杂的并发控制</li>
 * </ul>
 *
 * <p>看门狗原理:
 * <pre>
 *               业务执行时间
 *  ├─────────────────────────────────┤
 *  获取锁    续期     续期    续期   释放锁
 *    │        │       │      │      │
 *    ▼        ▼       ▼      ▼      ▼
 *   ─┬────────┬───────┬──────┬──────┬─
 *    │ ←30s→ │ ←30s→ │ ←30s→│
 *           看门狗自动续期(默认30秒)
 * </pre>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedissonDistributedLock {

    private final RedissonClient redissonClient;

    private static final String LOCK_PREFIX = "lock:";

    /**
     * 获取锁 (不等待)
     */
    public RLock getLock(String lockKey) {
        return redissonClient.getLock(LOCK_PREFIX + lockKey);
    }

    /**
     * 获取公平锁
     *
     * <p>公平锁保证按请求顺序获取锁
     */
    public RLock getFairLock(String lockKey) {
        return redissonClient.getFairLock(LOCK_PREFIX + lockKey);
    }

    /**
     * 获取读写锁
     */
    public org.redisson.api.RReadWriteLock getReadWriteLock(String lockKey) {
        return redissonClient.getReadWriteLock(LOCK_PREFIX + lockKey);
    }

    /**
     * 加锁 (看门狗自动续期)
     *
     * <p>适用于执行时间不确定的场景
     */
    public boolean lock(String lockKey) {
        RLock lock = getLock(lockKey);
        lock.lock();
        return true;
    }

    /**
     * 加锁 (指定过期时间,无看门狗)
     *
     * <p>适用于执行时间可预估的场景
     */
    public boolean lock(String lockKey, long leaseTime, TimeUnit unit) {
        RLock lock = getLock(lockKey);
        lock.lock(leaseTime, unit);
        return true;
    }

    /**
     * 尝试获取锁
     *
     * @param lockKey 锁key
     * @param waitTime 等待时间
     * @param leaseTime 持有时间 (设为-1启用看门狗)
     * @param unit 时间单位
     * @return 是否获取成功
     */
    public boolean tryLock(String lockKey, long waitTime, long leaseTime,
                          TimeUnit unit) {
        RLock lock = getLock(lockKey);
        try {
            return lock.tryLock(waitTime, leaseTime, unit);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("获取锁被中断: {}", lockKey, e);
            return false;
        }
    }

    /**
     * 释放锁
     */
    public void unlock(String lockKey) {
        RLock lock = getLock(lockKey);
        if (lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }

    /**
     * 判断锁是否被任何线程持有
     */
    public boolean isLocked(String lockKey) {
        RLock lock = getLock(lockKey);
        return lock.isLocked();
    }

    /**
     * 判断当前线程是否持有锁
     */
    public boolean isHeldByCurrentThread(String lockKey) {
        RLock lock = getLock(lockKey);
        return lock.isHeldByCurrentThread();
    }
}
```

</details>

#### 秒杀服务实现

<details>
<summary>💻 点击展开/收起代码 - SeckillServiceImpl.java</summary>

```java
package com.mall.seckill.service.impl;

import com.mall.product.entity.Product;
import com.mall.product.mapper.ProductMapper;
import com.mall.redis.lock.RedissonDistributedLock;
import com.mall.seckill.entity.SeckillOrder;
import com.mall.seckill.mapper.SeckillOrderMapper;
import com.mall.seckill.service.SeckillService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.TimeUnit;

/**
 * 秒杀服务实现
 *
 * <p>秒杀系统核心要点:
 * <pre>
 * 1. 防止超卖: 使用原子操作扣减库存
 *    DECR key (原子递减)
 *
 * 2. 防止重复购买: 使用Set记录已购用户
 *    SADD key user_id (去重)
 *
 * 3. 限流: 使用令牌桶或滑动窗口
 *
 * 4. 异步下单: 使用消息队列削峰
 * </pre>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SeckillServiceImpl implements SeckillService {

    private final RedissonDistributedLock distributedLock;
    private final StringRedisTemplate redisTemplate;
    private final ProductMapper productMapper;
    private final SeckillOrderMapper orderMapper;

    private static final String STOCK_KEY = "seckill:stock:";
    private static final String PURCHASED_KEY = "seckill:purchased:";
    private static final String LOCK_KEY_PREFIX = "seckill:";

    /**
     * 秒杀下单 (同步模式)
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long doSeckill(Long productId, Long userId) {
        String stockKey = STOCK_KEY + productId;
        String purchasedKey = PURCHASED_KEY + productId;
        String lockKey = LOCK_KEY_PREFIX + productId;

        // 1. 检查是否已购买 (Redis Set去重)
        Boolean isPurchased = redisTemplate.opsForSet()
            .isMember(purchasedKey, userId.toString());

        if (Boolean.TRUE.equals(isPurchased)) {
            log.warn("用户已购买过该商品: userId={}, productId={}", userId, productId);
            throw new RuntimeException("您已购买过该商品");
        }

        // 2. 尝试获取分布式锁
        boolean locked = distributedLock.tryLock(lockKey, 3, 10, TimeUnit.SECONDS);

        if (!locked) {
            log.warn("获取锁失败,秒杀太火爆了: productId={}", productId);
            throw new RuntimeException("秒杀太火爆了,请稍后再试");
        }

        try {
            // 3. 原子扣减库存
            Long stock = redisTemplate.opsForValue().decrement(stockKey);

            if (stock == null || stock < 0) {
                // 库存不足,恢复库存
                redisTemplate.opsForValue().increment(stockKey);
                log.warn("库存不足: productId={}", productId);
                throw new RuntimeException("商品已售罄");
            }

            // 4. 记录已购买用户
            redisTemplate.opsForSet().add(purchasedKey, userId.toString());

            // 5. 创建订单
            SeckillOrder order = SeckillOrder.builder()
                .productId(productId)
                .userId(userId)
                .status(1)
                .build();

            orderMapper.insert(order);

            log.info("秒杀成功: orderId={}, userId={}, productId={}",
                order.getId(), userId, productId);

            return order.getId();

        } finally {
            // 6. 释放锁
            distributedLock.unlock(lockKey);
        }
    }

    /**
     * 秒杀下单 (异步模式 - 推荐用于高并发)
     *
     * <p>异步模式流程:
     * <pre>
     * 用户请求 → Redis预扣库存 → 发送消息到队列
     *                ↓
     *            返回订单号
     *
     * 消费者 ← 消息队列 ←
     *    ↓
     * 创建订单 (异步)
     *    ↓
     * 更新数据库
     * </pre>
     */
    @Override
    public Long doSeckillAsync(Long productId, Long userId) {
        // 使用Lua脚本保证原子性
        String luaScript = """
            -- 检查是否已购买
            if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 then
                return -1
            end

            -- 扣减库存
            local stock = redis.call('DECR', KEYS[1])
            if stock < 0 then
                redis.call('INCR', KEYS[1])
                return -2
            end

            -- 记录已购买
            redis.call('SADD', KEYS[2], ARGV[1])
            return stock
            """;

        Long result = redisTemplate.execute(
            redisTemplate.getConnectionFactory().getScriptExecutor(),
            (connection) -> connection.eval(
                luaScript.getBytes(),
                org.springframework.data.redis.core.script.ScriptType.readOnly(),
                2,
                (STOCK_KEY + productId).getBytes(),
                (PURCHASED_KEY + productId).getBytes(),
                userId.toString().getBytes()
            ),
            true
        );

        if (result == -1) {
            throw new RuntimeException("您已购买过该商品");
        }
        if (result == -2) {
            throw new RuntimeException("商品已售罄");
        }

        // TODO: 发送消息到队列,异步创建订单
        // rocketMQTemplate.asyncSend("seckill-order", orderMessage);

        return System.currentTimeMillis(); // 返回临时订单号
    }

    /**
     * 初始化秒杀库存
     */
    @Override
    public void initSeckillStock(Long productId, Integer stock) {
        String stockKey = STOCK_KEY + productId;

        // 查询商品实际库存
        Product product = productMapper.selectById(productId);
        int actualStock = Math.min(stock, product.getStock());

        // 写入Redis
        redisTemplate.opsForValue().set(stockKey, String.valueOf(actualStock));

        log.info("初始化秒杀库存: productId={}, stock={}", productId, actualStock);
    }
}
```

</details>

---

### 场景三: 分布式Session

#### 配置

<details>
<summary>💻 点击展开/收起代码 - SessionConfig.java</summary>

```java
package com.mall.redis.session;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.data.redis.config.annotation.web.http.EnableRedisHttpSession;
import org.springframework.session.web.http.CookieHttpSessionIdResolver;
import org.springframework.session.web.http.HttpSessionIdResolver;

/**
 * 分布式Session配置
 *
 * <p>Spring Session Redis原理:
 * <pre>
 * 传统Session:
 * ┌─────────┐
 * │ Tomcat  │ ← Session存储在JVM内存
 * │ 内存     │ ← 集群部署时Session不共享
 * └─────────┘
 *
 * 分布式Session:
 * ┌─────────┐      ┌─────────┐
 * │ App 1   │──┬──→│  Redis  │
 * └─────────┘  │   │ Session │
 * ┌─────────┐  │   │ Storage │
 * │ App 2   │──┘   └─────────┘
 * └─────────┘
 *
 * Session结构:
 * hset spring:session:sessions:sessionId
 *   creationTime: 1234567890
 *   maxInactiveInterval: 1800
 *   lastAccessedTime: 1234567900
 *   sessionAttr:user: {用户信息JSON}
 * </pre>
 */
@Configuration
@EnableRedisHttpSession(
    maxInactiveIntervalInSeconds = 1800, // Session过期时间30分钟
    redisNamespace = "mall:session"      // Redis key前缀
)
public class SessionConfig {

    /**
     * Session ID解析器
     * 支持Cookie和Header两种方式
     */
    @Bean
    public HttpSessionIdResolver sessionIdResolver() {
        return new CookieHttpSessionIdResolver();
    }
}
```

#### Session监听器

```java
package com.mall.redis.session;

import lombok.extern.slf4j.Slf4j;
import org.springframework.session.events.SessionCreatedEvent;
import org.springframework.session.events.SessionDeletedEvent;
import org.springframework.session.events.SessionExpiredEvent;
import org.springframework.stereotype.Component;
import org.springframework.context.event.EventListener;

/**
 * Session事件监听器
 *
 * <p>应用场景:
 * <ul>
 *   <li>统计在线用户数</li>
 *   <li>用户登录/退出日志记录</li>
 *   <li>强制下线通知</li>
 * </ul>
 */
@Slf4j
@Component
public class SessionEventListener {

    /**
     * Session创建事件
     */
    @EventListener
    public void onSessionCreated(SessionCreatedEvent event) {
        String sessionId = event.getSessionId();
        log.info("Session创建: {}", sessionId);

        // TODO: 统计在线用户数
    }

    /**
     * Session删除事件 (主动退出)
     */
    @EventListener
    public void onSessionDeleted(SessionDeletedEvent event) {
        String sessionId = event.getSessionId();
        log.info("Session删除: {}", sessionId);

        // TODO: 记录退出日志
    }

    /**
     * Session过期事件
     */
    @EventListener
    public void onSessionExpired(SessionExpiredEvent event) {
        String sessionId = event.getSessionId();
        log.info("Session过期: {}", sessionId);

        // TODO: 处理过期逻辑
    }
}
```

---

### 场景四: 消息队列

#### 基于List的消息队列

<details>
<summary>💻 点击展开/收起代码 - RedisMessageQueue.java</summary>

```java
package com.mall.redis.queue;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Redis List消息队列
 *
 * <p>为什么用List?
 * <pre>
 * 1. LPUSH + BRPOP = 生产者消费者模型
 * 2. BRPOP是阻塞式获取,减少轮询开销
 * 3. 消息持久化,支持消息确认
 *
 * 消息流转:
 * 生产者                    消费者
 *   │                         │
 *   ▼                         ▼
 * LPUSH ──→ [消息1|消息2|...] ──→ BRPOP
 *           └─────────────────┘
 *               Redis List
 * </pre>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisMessageQueue {

    private final StringRedisTemplate redisTemplate;

    /**
     * 发送消息
     */
    public void send(String queueName, String message) {
        redisTemplate.opsForList().leftPush(queueName, message);
        log.debug("发送消息: queue={}, message={}", queueName, message);
    }

    /**
     * 接收消息 (阻塞式)
     *
     * @param timeout 超时时间(秒),0表示永久阻塞
     */
    public String receive(String queueName, long timeout) {
        // BRPOP返回[key, value]
        var result = redisTemplate.opsForList()
            .rightPop(queueName, timeout, TimeUnit.SECONDS);

        if (result != null) {
            log.debug("接收消息: queue={}, message={}", queueName, result);
        }

        return result;
    }

    /**
     * 发送延迟消息
     *
     * <p>使用ZSet实现延迟队列:
     * <pre>
     * score = 执行时间戳
     * member = 消息内容
     *
     * 消费者轮询:
     * ZRANGEBYSCORE queue 0 当前时间戳
     * </pre>
     */
    public void sendDelayMessage(String queueName, String message, long delaySeconds) {
        long executeTime = System.currentTimeMillis() + delaySeconds * 1000;
        redisTemplate.opsForZSet().add(queueName, message, executeTime);
        log.debug("发送延迟消息: queue={}, delay={}s", queueName, delaySeconds);
    }

    /**
     * 获取到期消息
     */
    public String receiveDelayMessage(String queueName) {
        long now = System.currentTimeMillis();

        // 查询到期消息
        var messages = redisTemplate.opsForZSet()
            .rangeByScore(queueName, 0, now, 0, 1);

        if (messages == null || messages.isEmpty()) {
            return null;
        }

        String message = messages.iterator().next();

        // 删除已处理消息
        redisTemplate.opsForZSet().remove(queueName, message);

        return message;
    }
}
```

#### 消息消费者

```java
package com.mall.redis.queue;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 消息队列消费者
 *
 * <p>消费模式:
 * <pre>
 * 1. 轮询模式: 定时检查队列是否有消息
 * 2. 阻塞模式: BRPOP阻塞等待消息 (推荐)
 * 3. 发布订阅模式: 实时推送
 * </pre>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MessageConsumer implements CommandLineRunner {

    private final RedisMessageQueue messageQueue;
    private final ExecutorService executor = Executors.newFixedThreadPool(3);

    @Override
    public void run(String... args) {
        // 启动订单处理消费者
        executor.submit(this::consumeOrders);

        // 启动延迟任务消费者
        executor.submit(this::consumeDelayTasks);
    }

    /**
     * 消费订单消息
     */
    private void consumeOrders() {
        String queueName = "order:queue";

        while (true) {
            try {
                String message = messageQueue.receive(queueName, 5);

                if (message != null) {
                    log.info("处理订单消息: {}", message);
                    // TODO: 处理订单逻辑
                }
            } catch (Exception e) {
                log.error("消费消息异常", e);
            }
        }
    }

    /**
     * 消费延迟任务
     */
    private void consumeDelayTasks() {
        String queueName = "delay:queue";

        while (true) {
            try {
                String message = messageQueue.receiveDelayMessage(queueName);

                if (message != null) {
                    log.info("处理延迟任务: {}", message);
                    // TODO: 处理延迟任务
                }

                Thread.sleep(1000); // 1秒检查一次
            } catch (Exception e) {
                log.error("消费延迟任务异常", e);
            }
        }
    }
}
```

---

### 场景五: 排行榜系统

<details>
<summary>💻 点击展开/收起代码 - LeaderboardService.java</summary>

```java
package com.mall.redis.rank;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 排行榜服务
 *
 * <p>ZSet特性:
 * <pre>
 * 1. 有序唯一元素
 * 2. 每个元素关联一个score
 * 3. 默认按score升序排列
 *
 * 时间复杂度:
 * ZADD: O(logN)
 * ZRANGE: O(logN + M)
 * ZRANK: O(logN)
 * </pre>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RankService {

    private final StringRedisTemplate redisTemplate;

    /**
     * 更新用户积分
     */
    public void updateScore(String rankKey, String userId, double score) {
        redisTemplate.opsForZSet().add(rankKey, userId, score);
    }

    /**
     * 增加用户积分
     */
    public void incrementScore(String rankKey, String userId, double delta) {
        redisTemplate.opsForZSet().incrementScore(rankKey, userId, delta);
    }

    /**
     * 获取用户排名 (从高到低)
     *
     * <p>ZREVRANK: 返回排名(0开始)
     */
    public Long getUserRank(String rankKey, String userId) {
        Long rank = redisTemplate.opsForZSet().reverseRank(rankKey, userId);
        return rank != null ? rank + 1 : null; // 排名从1开始
    }

    /**
     * 获取用户积分
     */
    public Double getUserScore(String rankKey, String userId) {
        return redisTemplate.opsForZSet().score(rankKey, userId);
    }

    /**
     * 获取排行榜Top N
     *
     * <p>ZREVRANGE: 按score降序返回
     */
    public List<RankVO> getTopN(String rankKey, int n) {
        Set<ZSetOperations.TypedTuple<String>> tuples =
            redisTemplate.opsForZSet()
                .reverseRangeWithScores(rankKey, 0, n - 1);

        if (tuples == null) {
            return Collections.emptyList();
        }

        List<RankVO> result = new ArrayList<>();
        int rank = 1;
        for (ZSetOperations.TypedTuple<String> tuple : tuples) {
            result.add(RankVO.builder()
                .rank(rank++)
                .userId(tuple.getValue())
                .score(tuple.getScore())
                .build());
        }

        return result;
    }

    /**
     * 获取用户周围排名 (分页)
     */
    public List<RankVO> getRankAroundUser(String rankKey, String userId, int range) {
        Long rank = redisTemplate.opsForZSet().reverseRank(rankKey, userId);

        if (rank == null) {
            return Collections.emptyList();
        }

        // 计算范围
        long start = Math.max(0, rank - range);
        long end = rank + range;

        Set<ZSetOperations.TypedTuple<String>> tuples =
            redisTemplate.opsForZSet()
                .reverseRangeWithScores(rankKey, start, end);

        if (tuples == null) {
            return Collections.emptyList();
        }

        List<RankVO> result = new ArrayList<>();
        int currentRank = (int) start + 1;
        for (ZSetOperations.TypedTuple<String> tuple : tuples) {
            result.add(RankVO.builder()
                .rank(currentRank++)
                .userId(tuple.getValue())
                .score(tuple.getScore())
                .build());
        }

        return result;
    }

    /**
     * 获取指定分数范围的用户
     */
    public List<RankVO> getByScoreRange(String rankKey, double min, double max) {
        Set<ZSetOperations.TypedTuple<String>> tuples =
            redisTemplate.opsForZSet()
                .reverseRangeByScoreWithScores(rankKey, min, max);

        if (tuples == null) {
            return Collections.emptyList();
        }

        return tuples.stream()
            .map(tuple -> RankVO.builder()
                .userId(tuple.getValue())
                .score(tuple.getScore())
                .build())
            .collect(Collectors.toList());
    }

    /**
     * 统计指定分数范围的用户数
     */
    public Long countByScoreRange(String rankKey, double min, double max) {
        return redisTemplate.opsForZSet().count(rankKey, min, max);
    }

    /**
     * 移除用户
     */
    public void removeUser(String rankKey, String userId) {
        redisTemplate.opsForZSet().remove(rankKey, userId);
    }
}

/**
 * 排行榜VO
 */
@Data
@Builder
class RankVO {
    private Integer rank;
    private String userId;
    private Double score;
}
```

</details>

---

### 场景六: 限流器

<details>
<summary>💻 点击展开/收起代码 - RateLimiter.java</summary>

```java
package com.mall.redis.ratelimit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.concurrent.TimeUnit;

/**
 * Redis限流器
 *
 * <p>限流算法对比:
 * <pre>
 * ┌─────────────────────────────────────────────────────────┐
 * │ 固定窗口                       │
 * │   优点: 实现简单                                      │
 * │   缺点: 边界问题,临界时刻可能2倍流量                   │
 * │   例: 限制100次/分钟,在59秒和01秒各请求100次           │
 * ├─────────────────────────────────────────────────────────┤
 * │ 滑动窗口                                      │
 * │   优点: 更平滑                                         │
 * │   缺点: 内存占用高                                     │
 * │   实现: ZSet记录每次请求时间戳                         │
 * ├─────────────────────────────────────────────────────────┤
 * │ 令牌桶                                   │
 * │   优点: 允许突发流量,实现简单                          │
 * │   缺点: 需要定时器生成令牌                             │
 * ├─────────────────────────────────────────────────────────┤
 * │ 漏桶                                       │
 * │   优点: 流量平滑                                       │
 * │   缺点: 无法应对突发流量                               │
 * └─────────────────────────────────────────────────────────┘
 * </pre>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimiter {

    private final StringRedisTemplate redisTemplate;

    /**
     * 固定窗口限流
     *
     * <p>原理:
     * <pre>
     * 时间窗口: [00:00 - 00:59]
     * 请求计数: INCR key
     * 过期时间: EXPIRE key 60
     *
     * 问题:
     * ┌─────────────────────────────────┐
     * │ 00:59 请求100次  │ 01:00 请求100次 │
     * │                 │                 │
     * │  ←─ 窗口1 ──→   │  ←─ 窗口2 ──→   │
     * │                 │                 │
     * │ 临界时刻可能200次/分钟           │
     * └─────────────────────────────────┘
     * </pre>
     */
    public boolean allowByFixedWindow(String key, long limit, long period) {
        Long count = redisTemplate.opsForValue().increment(key);

        if (count == 1) {
            redisTemplate.expire(key, period, TimeUnit.SECONDS);
        }

        boolean allowed = count <= limit;

        if (!allowed) {
            log.warn("限流触发: key={}, count={}, limit={}", key, count, limit);
        }

        return allowed;
    }

    /**
     * 滑动窗口限流 (基于ZSet)
     *
     * <p>原理:
     * <pre>
     * ZSet存储: member=请求ID, score=时间戳
     *
     * 时间线:
     * ──────────────────────────────────→ 时间
     *    ↑              ↑
     *  窗口开始        当前时间
     *
     * 步骤:
     * 1. 删除窗口外的请求 ZREMRANGEBYSCORE
     * 2. 统计窗口内请求数 ZCARD
     * 3. 未超限则添加新请求 ZADD
     * </pre>
     */
    public boolean allowBySlidingWindow(String key, long limit, long period) {
        long now = System.currentTimeMillis();
        long windowStart = now - period * 1000;

        // 使用Lua保证原子性
        String luaScript = """
            -- 删除窗口外的请求
            redis.call('ZREMRANGEBYSCORE', KEYS[1], 0, ARGV[1])

            -- 统计窗口内请求数
            local count = redis.call('ZCARD', KEYS[1])

            -- 判断是否超限
            if count < tonumber(ARGV[2]) then
                -- 添加新请求
                redis.call('ZADD', KEYS[1], ARGV[3], ARGV[3])
                redis.call('EXPIRE', KEYS[1], ARGV[4])
                return 1
            else
                return 0
            end
            """;

        Long result = redisTemplate.execute(
            new DefaultRedisScript<>(luaScript, Long.class),
            Collections.singletonList(key),
            String.valueOf(windowStart),
            String.valueOf(limit),
            String.valueOf(now),
            String.valueOf(period)
        );

        return result != null && result == 1;
    }

    /**
     * 令牌桶限流
     *
     * <p>原理:
     * <pre>
     *           ┌─────────────┐
     * 定时器 ──→│  生成令牌   │──→ 令牌桶(容量N)
     *           └─────────────┘              │
     *                                        ▼
     * 请求 ──→ 尝试获取令牌 ──→ 成功/失败 ──→ 处理请求
     *
     * Lua脚本实现:
     * 1. 计算可用令牌数
     *    available = min(capacity, tokens + (now - last_refill) * rate)
     * 2. 尝试获取令牌
     * 3. 更新状态
     * </pre>
     */
    public boolean allowByTokenBucket(String key, long capacity, long rate) {
        String luaScript = """
            local key = KEYS[1]
            local capacity = tonumber(ARGV[1])
            local rate = tonumber(ARGV[2])
            local now = tonumber(ARGV[3])

            -- 获取当前状态
            local last_refill = tonumber(redis.call('HGET', key, 'last_refill') or now)
            local tokens = tonumber(redis.call('HGET', key, 'tokens') or capacity)

            -- 计算新令牌数
            local delta = math.max(0, now - last_refill)
            local new_tokens = math.min(capacity, tokens + delta * rate / 1000)

            -- 尝试获取令牌
            if new_tokens >= 1 then
                redis.call('HMSET', key, 'tokens', new_tokens - 1, 'last_refill', now)
                redis.call('EXPIRE', key, 3600)
                return 1
            else
                return 0
            end
            """;

        Long result = redisTemplate.execute(
            new DefaultRedisScript<>(luaScript, Long.class),
            Collections.singletonList(key),
            String.valueOf(capacity),
            String.valueOf(rate),
            String.valueOf(System.currentTimeMillis())
        );

        return result != null && result == 1;
    }
}
```

</details>

---

### 场景七: 发布订阅

<details>
<summary>💻 点击展开/收起代码 - RedisPubSub.java</summary>

```java
package com.mall.redis.pubsub;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.listener.adapter.MessageListenerAdapter;
import org.springframework.stereotype.Component;

/**
 * Redis发布订阅
 *
 * <p>Pub/Sub vs 消息队列:
 * <pre>
 * ┌─────────────────────────────────────────────────┐
 * │              发布订阅 (Pub/Sub)                   │
 * ├─────────────────────────────────────────────────┤
 * │ 优点:                                          │
 * │   - 实时推送,无延迟                             │
 * │   - 支持多订阅者(广播)                          │
 * │ 缺点:                                          │
 * │   - 消息不持久化,离线消息丢失                    │
 * │   - 无消息确认机制                              │
 * ├─────────────────────────────────────────────────┤
 * │ 适用场景:                                       │
 * │   - 实时通知                                    │
 * │   - 配置更新广播                                │
 * │   - 聊天室                                      │
 * └─────────────────────────────────────────────────┘
 *
 * 消息流转:
 * ┌──────────┐
 * │ 发布者   │
 * └────┬─────┘
 *      │ PUBLISH channel message
 *      ▼
 * ┌──────────────────────┐
 * │      Redis          │
 * │  ┌────────────────┐ │
 * │  │   Channel      │ │
 * │  └───────┬────────┘ │
 * └──────────┼───────────┘
 *            │
 *   ┌────────┼────────┐
 *   ▼        ▼        ▼
 * ┌─────┐  ┌─────┐  ┌─────┐
 * │订阅1│  │订阅2│  │订阅3│
 * └─────┘  └─────┘  └─────┘
 * </pre>
 */
@Slf4j
@Component
public class RedisPubSub {

    /**
     * 消息发布者
     */
    @Component
    @RequiredArgsConstructor
    public static class Publisher {

        private final StringRedisTemplate redisTemplate;

        /**
         * 发布消息
         */
        public void publish(String channel, String message) {
            redisTemplate.convertAndSend(channel, message);
            log.info("发布消息: channel={}, message={}", channel, message);
        }
    }

    /**
     * 消息订阅者
     */
    @Component
    public static class Subscriber implements MessageListener {

        @Override
        public void onMessage(Message message, byte[] pattern) {
            String channel = new String(message.getChannel());
            String body = new String(message.getBody());

            log.info("接收消息: channel={}, body={}", channel, body);

            // 根据频道处理不同业务
            switch (channel) {
                case "order:created":
                    handleOrderCreated(body);
                    break;
                case "product:updated":
                    handleProductUpdated(body);
                    break;
                default:
                    log.warn("未知频道: {}", channel);
            }
        }

        private void handleOrderCreated(String message) {
            // TODO: 处理订单创建消息
        }

        private void handleProductUpdated(String message) {
            // TODO: 处理商品更新消息
        }
    }

    /**
     * 订阅配置
     */
    @org.springframework.context.annotation.Configuration
    @RequiredArgsConstructor
    public static class PubSubConfig {

        private final RedisConnectionFactory connectionFactory;
        private final Subscriber subscriber;

        @Bean
        RedisMessageListenerContainer container() {
            RedisMessageListenerContainer container =
                new RedisMessageListenerContainer();

            container.setConnectionFactory(connectionFactory);

            // 订阅多个频道
            container.addMessageListener(
                subscriber,
                Arrays.asList(
                    new PatternTopic("order:*"),
                    new PatternTopic("product:*")
                )
            );

            return container;
        }
    }
}
```

</details>

---

### 场景八: 位图与HyperLogLog

<details>
<summary>💻 点击展开/收起代码 - RedisAdvancedFeatures.java</summary>

```java
package com.mall.redis.advanced;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Redis高级数据结构应用
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdvancedRedisService {

    private final StringRedisTemplate redisTemplate;

    /* ==================== Bitmap 位图应用 ==================== */

    /**
     * 用户签到
     *
     * <p>位图原理:
     * <pre>
     * 每个bit代表一天: 0=未签到, 1=已签到
     *
     * 假设6月份数据:
     * ┌────────────────────────────────────┐
     * │ 1  2  3  4  5  6  7  8  9  10 ... │
     * │ 1  0  1  1  0  1  1  0  1  1  ... │
     * └────────────────────────────────────┘
     *
     * 存储: SETBIT sign:userId:202406 day 1
     * 查询: GETBIT sign:userId:202406 day
     * 统计: BITCOUNT sign:userId:202406
     *
     * 优势: 极大节省内存
     *   1年签到数据 = 365 bits ≈ 46 bytes
     *   vs Set存储 ≈ 365 * 32 bytes = 11KB
     * </pre>
     */
    public boolean signIn(Long userId, LocalDate date) {
        String key = String.format("sign:%d:%s", userId,
            date.format(DateTimeFormatter.ofPattern("yyyyMM")));

        int dayOfMonth = date.getDayOfMonth();

        Boolean result = redisTemplate.opsForValue()
            .setBit(key, dayOfMonth - 1, true);

        log.info("用户签到: userId={}, date={}, isNew={}",
            userId, date, !Boolean.TRUE.equals(result));

        return !Boolean.TRUE.equals(result);
    }

    /**
     * 检查是否已签到
     */
    public boolean hasSignedIn(Long userId, LocalDate date) {
        String key = String.format("sign:%d:%s", userId,
            date.format(DateTimeFormatter.ofPattern("yyyyMM")));

        int dayOfMonth = date.getDayOfMonth();

        Boolean signed = redisTemplate.opsForValue()
            .getBit(key, dayOfMonth - 1);

        return Boolean.TRUE.equals(signed);
    }

    /**
     * 统计本月签到天数
     */
    public Long countSignIn(Long userId, LocalDate date) {
        String key = String.format("sign:%d:%s", userId,
            date.format(DateTimeFormatter.ofPattern("yyyyMM")));

        Long count = redisTemplate.execute(
            (connection) -> connection.bitCount(key.getBytes()),
            true
        );

        return count != null ? count : 0L;
    }

    /**
     * 连续签到天数
     *
     * <p>原理: BITPOS查找第一个0
     */
    public int continuousSignInDays(Long userId, LocalDate today) {
        String key = String.format("sign:%d:%s", userId,
            today.format(DateTimeFormatter.ofPattern("yyyyMM")));

        int days = 0;
        int dayOfMonth = today.getDayOfMonth();

        for (int i = dayOfMonth; i >= 1; i--) {
            Boolean signed = redisTemplate.opsForValue()
                .getBit(key, i - 1);

            if (Boolean.TRUE.equals(signed)) {
                days++;
            } else {
                break;
            }
        }

        return days;
    }

    /* ==================== HyperLogLog 基数统计 ==================== */

    /**
     * 记录UV (独立访客)
     *
     * <p>HyperLogLog原理:
     * <pre>
     * 基于概率的基数估计算法
     *
     * 误差率: 0.81%
     * 内存占用: 12KB (无论多少元素)
     *
     * vs Set存储:
     *   1亿UV × 32字节 = 3.2GB
     *   HyperLogLog = 12KB
     *
     * 使用场景:
     *   - 网站UV统计
     *   - 搜索关键词去重计数
     *   - 广告点击去重
     * </pre>
     */
    public void recordUV(String pageId, Long userId, LocalDate date) {
        String key = String.format("uv:%s:%s", pageId,
            date.format(DateTimeFormatter.ofPattern("yyyyMMdd")));

        redisTemplate.opsForHyperLogLog().add(key, userId.toString());

        // 设置过期时间
        redisTemplate.expire(key, 30, java.util.concurrent.TimeUnit.DAYS);
    }

    /**
     * 统计UV
     */
    public Long countUV(String pageId, LocalDate date) {
        String key = String.format("uv:%s:%s", pageId,
            date.format(DateTimeFormatter.ofPattern("yyyyMMdd")));

        Long count = redisTemplate.opsForHyperLogLog().size(key);

        return count != null ? count : 0L;
    }

    /**
     * 合并多天UV
     */
    public Long mergeUV(String pageId, LocalDate startDate, LocalDate endDate) {
        String destKey = String.format("uv:%s:%s-%s", pageId,
            startDate.format(DateTimeFormatter.ofPattern("yyyyMMdd")),
            endDate.format(DateTimeFormatter.ofPattern("yyyyMMdd")));

        // 构建源key列表
        java.util.List<String> sourceKeys = new java.util.ArrayList<>();
        LocalDate current = startDate;

        while (!current.isAfter(endDate)) {
            sourceKeys.add(String.format("uv:%s:%s", pageId,
                current.format(DateTimeFormatter.ofPattern("yyyyMMdd"))));
            current = current.plusDays(1);
        }

        // 合并
        redisTemplate.opsForHyperLogLog().union(destKey,
            sourceKeys.toArray(new String[0]));

        Long count = redisTemplate.opsForHyperLogLog().size(destKey);

        return count != null ? count : 0L;
    }
}
```

</details>

---

## 缓存三大经典问题

### 问题一: 缓存穿透

```
定义: 查询不存在的数据,缓存和DB都没有,导致每次都查DB

场景:
  ┌─────────┐
  │ 恶意请求 │ → 商品ID=-1
  └────┬────┘
       │
       ▼
  ┌─────────┐     ┌───────┐     ┌─────────┐
  │  Redis  │ → 未命中 → │ MySQL  │ → 无数据
  └─────────┘     └───────┘     └─────────┘
       ↑                            │
       └────────────────────────────┘
               继续查询(循环)

解决方案:
┌─────────────────────────────────────────────────┐
│ 1. 缓存空值 (null值缓存)                         │
│    SET key null EX 60                           │
│    问题: 占用内存,需要设置较短过期时间            │
├─────────────────────────────────────────────────┤
│ 2. 布隆过滤器 (推荐)                             │
│    预热所有合法ID到布隆过滤器                    │
│    查询前先判断ID是否可能存在                    │
├─────────────────────────────────────────────────┤
│ 3. 参数校验                                     │
│    提前拦截非法请求                              │
└─────────────────────────────────────────────────┘
```

#### 布隆过滤器实现

```java
package com.mall.redis.filter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.BitSet;

/**
 * 布隆过滤器 (简化版)
 *
 * <p>原理:
 * <pre>
 * 1. 使用多个哈希函数计算位置
 * 2. 将对应位置的bit设为1
 * 3. 查询时所有位置都为1则可能存在
 * 4. 只要有一个位置为0则一定不存在
 *
 * 误判: 元素不存在但所有位置都被其他元素设置为1
 *       概率可通过调整数组大小和哈希函数数量控制
 *
 * ┌─────────────────────────────────────┐
 * │ 位数组 (假设大小m)                   │
 * │ [0][1][0][1][1][0][1][0][1][1][0]...│
 * └─────────────────────────────────────┘
 *     ↑     ↑     ↑
 *     │     │     │
 *  hash1 hash2 hash3
 *     └─────┴─────┘
 *        同一元素
 * </pre>
 */
@Slf4j
@Component
public class BloomFilter {

    private final StringRedisTemplate redisTemplate;

    // Redis Bitmap实现的布隆过滤器
    private static final String BLOOM_KEY = "bloom:products";

    // 位数组大小 (越大误判率越低)
    private static final int SIZE = 10000000;

    // 哈希函数数量
    private static final int HASH_COUNT = 5;

    public BloomFilter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 添加元素
     */
    public void add(String value) {
        int[] positions = getHashPositions(value);

        for (int position : positions) {
            redisTemplate.opsForValue()
                .setBit(BLOOM_KEY, position % SIZE, true);
        }

        log.debug("添加元素到布隆过滤器: {}", value);
    }

    /**
     * 判断元素是否存在
     *
     * @return true=可能存在, false=一定不存在
     */
    public boolean mightContain(String value) {
        int[] positions = getHashPositions(value);

        for (int position : positions) {
            Boolean bit = redisTemplate.opsForValue()
                .getBit(BLOOM_KEY, position % SIZE);

            if (!Boolean.TRUE.equals(bit)) {
                return false; // 一定不存在
            }
        }

        return true; // 可能存在
    }

    /**
     * 计算哈希位置
     */
    private int[] getHashPositions(String value) {
        int[] positions = new int[HASH_COUNT];

        // 使用不同种子模拟多个哈希函数
        for (int i = 0; i < HASH_COUNT; i++) {
            positions[i] = Math.abs(
                (value + String.valueOf(i)).hashCode()
            );
        }

        return positions;
    }
}
```

### 问题二: 缓存击穿

```
定义: 热点key过期,大量并发请求同时查询DB

场景:
  热点key过期
       ↓
  ┌─────────────────────────────┐
  │ 并发请求1 ──┐               │
  │ 并发请求2 ──┤               │
  │ 并发请求3 ──┼──→ 全部查询DB  │
  │ ...       ──┤    (压力骤增) │
  │ 并发请求N ──┘               │
  └─────────────────────────────┘

解决方案:
┌─────────────────────────────────────────────────┐
│ 1. 分布式锁 (推荐)                               │
│    - 只有获取锁的线程查DB                         │
│    - 其他线程等待后从缓存获取                     │
├─────────────────────────────────────────────────┤
│ 2. 逻辑过期                                      │
│    - value中包含过期时间字段                     │
│    - 后台异步刷新缓存                            │
├─────────────────────────────────────────────────┤
│ 3. 热点数据永不过期                              │
│    - 定时任务主动刷新                            │
└─────────────────────────────────────────────────┘
```

### 问题三: 缓存雪崩

```
定义: 大量key同时过期,或Redis宕机,所有请求打到DB

场景:
  ┌─────────────────────────────────────┐
  │ 缓存层大量key同时过期                 │
  │    ↓                                │
  │ 所有请求打到数据库                    │
  │    ↓                                │
  │ 数据库崩溃                           │
  │    ↓                                │
  │ 整个系统不可用                        │
  └─────────────────────────────────────┘

解决方案:
┌─────────────────────────────────────────────────┐
│ 1. 过期时间随机化                                 │
│    baseExpire + random(0, 300)                  │
├─────────────────────────────────────────────────┤
│ 2. 多级缓存                                       │
│    L1: 本地缓存 (Caffeine)                       │
│    L2: 分布式缓存 (Redis)                         │
│    L3: 数据库                                     │
├─────────────────────────────────────────────────┤
│ 3. 熔断降级                                       │
│    监控缓存命中率,触发阈值时降级                  │
├─────────────────────────────────────────────────┤
│ 4. 高可用                                         │
│    Redis主从+哨兵/集群                            │
└─────────────────────────────────────────────────┘
```

#### 多级缓存实现

```java
package com.mall.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * 多级缓存 (L1: 本地缓存 + L2: Redis)
 *
 * <p>架构:
 * <pre>
 * 请求 → L1本地缓存 → L2 Redis → 数据库
 *         ↑ 命中返回    ↑ 命中返回   ↑ 查询并回填
 *
 * 优势:
 *   - 本地缓存无网络开销,极快
 *   - Redis缓存集群共享
 *   - 多级防护,高可用
 *
 * 注意:
 *   - 本地缓存需要控制大小
 *   - 需要考虑缓存一致性问题
 * </pre>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MultiLevelCache {

    private final RedisTemplate<String, Object> redisTemplate;

    // L1: 本地缓存 (Caffeine)
    private final Cache<String, Object> localCache = Caffeine.newBuilder()
        .maximumSize(1000)                    // 最大缓存数量
        .expireAfterWrite(5, TimeUnit.MINUTES) // 写入5分钟后过期
        .recordStats()                         // 记录统计信息
        .build();

    /**
     * 获取缓存 (多级查询)
     */
    @SuppressWarnings("unchecked")
    public <T> T get(String key, Function<String, T> dbLoader) {
        // 1. 查询L1本地缓存
        Object l1Value = localCache.getIfPresent(key);
        if (l1Value != null) {
            log.debug("L1缓存命中: {}", key);
            return (T) l1Value;
        }

        // 2. 查询L2 Redis缓存
        Object l2Value = redisTemplate.opsForValue().get(key);
        if (l2Value != null) {
            log.debug("L2缓存命中: {}", key);
            // 回填L1
            localCache.put(key, l2Value);
            return (T) l2Value;
        }

        // 3. 查询数据库
        log.debug("查询数据库: {}", key);
        T dbValue = dbLoader.apply(key);

        if (dbValue != null) {
            // 回填L2和L1
            redisTemplate.opsForValue()
                .set(key, dbValue, 30, TimeUnit.MINUTES);
            localCache.put(key, dbValue);
        }

        return dbValue;
    }

    /**
     * 删除缓存 (多级删除)
     */
    public void evict(String key) {
        // 先删除L2,再删除L1
        redisTemplate.delete(key);
        localCache.invalidate(key);

        log.debug("删除多级缓存: {}", key);
    }

    /**
     * 获取缓存统计信息
     */
    public String getStats() {
        var stats = localCache.stats();
        return String.format(
            "L1缓存统计: 命中率=%.2f%%, 请求数=%d, 命中数=%d, 未命中数=%d",
            stats.hitRate() * 100,
            stats.requestCount(),
            stats.hitCount(),
            stats.missCount()
        );
    }
}
```

---

## 单元测试实践

### 测试配置

```java
package com.mall.redis;

import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

/**
 * Redis测试基类
 *
 * <p>使用Testcontainers启动真实Redis容器
 * 比Mock更接近生产环境
 */
@SpringBootTest
@Testcontainers
@ExtendWith(MockitoExtension.class)
public abstract class BaseRedisTest {

    @Container
    public static GenericContainer<?> redisContainer =
        new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", redisContainer::getHost);
        registry.add("spring.data.redis.port",
            () -> redisContainer.getMappedPort(6379));
    }
}
```

### 综合测试示例

```java
package com.mall.redis;

import com.mall.product.entity.Product;
import com.mall.product.service.ProductCacheService;
import com.mall.redis.lock.RedissonDistributedLock;
import com.mall.redis.ratelimit.RateLimiter;
import com.mall.redis.rank.RankService;
import org.junit.jupiter.api.*;
import org.redisson.api.RLock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Redis综合测试
 */
class RedisIntegrationTest extends BaseRedisTest {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private ProductCacheService productCacheService;

    @Autowired
    private RedissonDistributedLock distributedLock;

    @Autowired
    private RateLimiter rateLimiter;

    @Autowired
    private RankService rankService;

    @BeforeEach
    void setUp() {
        // 清空Redis
        redisTemplate.getConnectionFactory()
            .getConnection()
            .flushDb();
    }

    @Test
    @DisplayName("商品缓存测试")
    void testProductCache() {
        Long productId = 1L;

        // 第一次查询 (未命中)
        Product product1 = productCacheService.getProductById(productId);
        assertNotNull(product1);

        // 第二次查询 (命中)
        Product product2 = productCacheService.getProductById(productId);
        assertNotNull(product2);

        assertEquals(product1.getId(), product2.getId());
    }

    @Test
    @DisplayName("分布式锁并发测试")
    void testDistributedLockConcurrency() throws InterruptedException {
        String lockKey = "test:lock";
        int threadCount = 10;
        AtomicInteger successCount = new AtomicInteger(0);
        CountDownLatch latch = new CountDownLatch(threadCount);
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    boolean locked = distributedLock.tryLock(
                        lockKey, 1, 5, TimeUnit.SECONDS);

                    if (locked) {
                        successCount.incrementAndGet();
                        Thread.sleep(100); // 模拟业务执行
                        distributedLock.unlock(lockKey);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                } finally {
                    latch.countDown();
                }
            });
        }

        latch.await(10, TimeUnit.SECONDS);

        // 验证只有一个线程能获取锁
        assertEquals(1, successCount.get());
    }

    @Test
    @DisplayName("限流器测试")
    void testRateLimiter() {
        String key = "test:ratelimit";
        int limit = 5;
        int allowed = 0;

        // 尝试10次请求
        for (int i = 0; i < 10; i++) {
            if (rateLimiter.allowByFixedWindow(key, limit, 60)) {
                allowed++;
            }
        }

        // 只有前5次应该被允许
        assertEquals(5, allowed);
    }

    @Test
    @DisplayName("排行榜测试")
    void testRank() {
        String rankKey = "test:rank";

        // 添加积分
        rankService.updateScore(rankKey, "user1", 100);
        rankService.updateScore(rankKey, "user2", 200);
        rankService.updateScore(rankKey, "user3", 150);

        // 获取排名
        Long rank = rankService.getUserRank(rankKey, "user2");
        assertEquals(1L, rank); // user2排名第1

        // 获取Top N
        var top3 = rankService.getTopN(rankKey, 3);
        assertEquals(3, top3.size());
        assertEquals("user2", top3.get(0).getUserId());
    }

    @Test
    @DisplayName("位图签到测试")
    void testBitmapSignIn() {
        Long userId = 1001L;
        LocalDate today = LocalDate.now();

        // 签到
        redisTemplate.opsForValue()
            .setBit("sign:" + userId + ":" +
                today.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMM")),
                today.getDayOfMonth() - 1, true);

        // 检查签到状态
        Boolean signed = redisTemplate.opsForValue()
            .getBit("sign:" + userId + ":" +
                today.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMM")),
                today.getDayOfMonth() - 1);

        assertTrue(signed);
    }

    @Test
    @DisplayName("HyperLogLog UV测试")
    void testHyperLogLog() {
        String key = "test:uv";

        // 添加用户
        redisTemplate.opsForHyperLogLog().add(key, "user1", "user2", "user3");
        redisTemplate.opsForHyperLogLog().add(key, "user1", "user4"); // user1重复

        // 统计UV
        Long uv = redisTemplate.opsForHyperLogLog().size(key);

        assertEquals(4L, uv); // user1-user4共4个独立用户
    }
}
```

---

## 生产环境最佳实践

### 1. 键命名规范

```
规范: 业务:模块:ID[:字段]

示例:
┌─────────────────────────────────────────────┐
│ 商品缓存:     product:info:12345            │
│ 商品库存:     product:stock:12345           │
│ 用户Session:  session:user:67890            │
│ 分布式锁:     lock:order:12345              │
│ 排行榜:       rank:score:202406              │
│ 限流器:       limit:api:user:67890          │
└─────────────────────────────────────────────┘
```

### 2. 内存优化

```java
// 使用更紧凑的数据结构

// 差: 每个字段一个key
SET user:1:name "John"
SET user:1:age "30"
SET user:1:email "john@example.com"

// 好: 使用Hash存储对象
HSET user:1 name "John" age "30" email "john@example.com"

// 差: 存储完整JSON
SET product:1 '{"id":1,"name":"Product","price":99.99,"stock":100}'

// 好: 使用Hash或Redis OM Spring
HSET product:1 id 1 name "Product" price "99.99" stock 100
```

### 3. 持久化配置

```yaml
# redis.conf

# RDB持久化 (快照)
save 900 1     # 900秒内至少1次修改
save 300 10    # 300秒内至少10次修改
save 60 10000  # 60秒内至少10000次修改

# AOF持久化 (追加日志)
appendonly yes
appendfsync everysec  # 每秒同步

# 混合持久化 (推荐)
aof-use-rdb-preamble yes
```

### 4. 监控指标

```java
/**
 * Redis监控指标
 */
@Component
@RequiredArgsConstructor
public class RedisMonitor {

    private final RedisTemplate<String, Object> redisTemplate;

    /**
     * 获取Redis信息
     */
    public Map<String, Object> getRedisInfo() {
        Properties info = redisTemplate.execute(
            (RedisCallback<Properties>) connection ->
                connection.info()
        );

        Map<String, Object> metrics = new HashMap<>();

        // 内存使用
        metrics.put("used_memory", info.get("used_memory"));
        metrics.put("used_memory_peak", info.get("used_memory_peak"));

        // 连接数
        metrics.put("connected_clients", info.get("connected_clients"));

        // 命令统计
        metrics.put("total_commands_processed",
            info.get("total_commands_processed"));

        // 键空间统计
        metrics.put("keys", info.get("keys"));
        metrics.put("expires", info.get("expires"));

        return metrics;
    }

    /**
     * 监控慢查询日志
     */
    public List<Map<String, Object>> getSlowLog() {
        List<Object> slowLogs = redisTemplate.execute(
            (RedisCallback<List<Object>>) connection ->
                connection.slowLog()
        );

        return slowLogs.stream()
            .map(log -> {
                Map<String, Object> map = new HashMap<>();
                // 解析慢查询日志
                return map;
            })
            .collect(Collectors.toList());
    }
}
```

---

## Redis 15道实战题目

### 基础题 (1-5)

**1. Redis为什么这么快?请从多个维度分析。**

```
答案要点:
┌──────────────────────────────────────────────────┐
│ 1. 内存存储                                      │
│    - 所有数据存储在内存,避免磁盘I/O              │
│    - 内存访问速度是纳秒级,磁盘是毫秒级           │
├──────────────────────────────────────────────────┤
│ 2. 单线程模型                                    │
│    - 避免多线程上下文切换开销                     │
│    - 避免锁竞争                                  │
│    - Redis主要瓶颈在内存和网络,不在CPU           │
├──────────────────────────────────────────────────┤
│ 3. IO多路复用                                    │
│    - epoll(Linux)/kqueue(BSD)                    │
│    - 单线程处理多个客户端连接                     │
│    - 非阻塞IO                                    │
├──────────────────────────────────────────────────┤
│ 4. 高效数据结构                                  │
│    - SDS: O(1)获取长度,避免C字符串N遍历          │
│    - 哈希表: O(1)平均查找                        │
│    - 跳表: O(logN)有序查找                       │
│    - 压缩列表: 内存紧凑                          │
├──────────────────────────────────────────────────┤
│ 5. 协议简单                                      │
│    - RESP协议解析高效                            │
│    - 文本协议,易于调试                          │
└──────────────────────────────────────────────────┘
```

**2. Redis的持久化机制有哪些?各有什么优缺点?**

```
答案:

┌──────────────────────────────────────────────────────┐
│                RDB (Redis Database)                   │
├──────────────────────────────────────────────────────┤
│ 原理: 定时将内存数据快照保存到磁盘                    │
│ 优点:                                               │
│   - 文件紧凑,适合备份                               │
│   - 恢复速度快                                      │
│   - 对性能影响小                                    │
│ 缺点:                                               │
│   - 可能丢失最后一次快照后的数据                      │
│   - 大数据集fork耗时                                │
├──────────────────────────────────────────────────────┤
│                AOF (Append Only File)                 │
├──────────────────────────────────────────────────────┤
│ 原理: 记录所有写命令                                 │
│ 优点:                                               │
│   - 数据安全性高,最多丢失1秒数据                     │
│   - 可读性好,易于分析                               │
│ 缺点:                                               │
│   - 文件体积大                                      │
│   - 恢复速度慢                                      │
│   - 对性能有一定影响                                │
├──────────────────────────────────────────────────────┤
│              混合持久化 (推荐)                         │
├──────────────────────────────────────────────────────┤
│ 原理: RDB + AOF结合                                  │
│   - AOF重写时以RDB格式写入                           │
│   - 后续增量以AOF追加                                │
│ 优点: 兼顾恢复速度和数据安全                          │
└──────────────────────────────────────────────────────┘
```

**3. Redis为什么选择单线程?6.0之后为什么引入多线程?**

```
答案:

单线程原因:
┌──────────────────────────────────────────────────┐
│ 1. Redis瓶颈不在CPU                              │
│    - 内存访问速度 >> CPU处理速度                  │
│    - 网络带宽才是瓶颈                             │
├──────────────────────────────────────────────────┤
│ 2. 避免锁开销                                     │
│    - 无需加锁解锁                                 │
│    - 无死锁风险                                   │
├──────────────────────────────────────────────────┤
│ 3. 实现简单                                       │
│    - 代码易维护                                   │
│    - 调试方便                                    │
└──────────────────────────────────────────────────┘

引入多线程原因 (6.0+):
┌──────────────────────────────────────────────────┐
│ 目的: 提高网络IO处理能力                          │
│                                                  │
│ 实现:                                            │
│   - 主线程: 处理命令执行                          │
│   - IO线程: 处理网络读写                          │
│   - 默认不开启,需配置:                            │
│     io-threads 4                                 │
│     io-threads-do-reads yes                      │
│                                                  │
│ 注意:                                            │
│   - 命令执行仍是单线程                             │
│   - 避免线程安全问题                              │
└──────────────────────────────────────────────────┘
```

**4. Redis的过期键删除策略是什么?**

```
答案:

┌──────────────────────────────────────────────────┐
│             惰性删除 (Lazy Expiration)            │
├──────────────────────────────────────────────────┤
│ 原理:                                             │
│   - 访问key时检查是否过期                         │
│   - 过期则删除                                    │
│                                                  │
│ 优点: CPU友好,只在使用时检查                      │
│ 缺点: 可能堆积大量过期key未删除                    │
└──────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────┐
│             定期删除 (Regular Expiration)          │
├──────────────────────────────────────────────────┤
│ 原理:                                             │
│   - 每隔一段时间随机检查部分key                    │
│   - 默认每秒10次检查                              │
│   - 每次随机抽取20个key检查                       │
│   - 如果过期比例>25%,继续检查                     │
│                                                  │
│ 优点: 平衡CPU和内存                               │
│ 缺点: 可能部分key未及时删除                       │
└──────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────┐
│                  内存淘汰策略                       │
├──────────────────────────────────────────────────┤
│ 当内存达到上限时:                                 │
│   - noeviction: 不淘汰,报错                       │
│   - allkeys-lru: 淘汰最近最少使用                 │
│   - volatile-lru: 淘汰有过期时间的LRU              │
│   - allkeys-lfu: 淘汰最少使用频率                 │
│   - volatile-lfu: 淘汰有过期时间的LFU             │
│   - allkeys-random: 随机淘汰                      │
│   - volatile-random: 随机淘汰有过期时间的          │
│   - volatile-ttl: 淘汰即将过期的                  │
└──────────────────────────────────────────────────┘
```

**5. Redis如何实现分布式锁?需要注意什么?**

```
答案:

实现方案:

┌──────────────────────────────────────────────────┐
│ 方案一: SET命令 (推荐)                            │
├──────────────────────────────────────────────────┤
│ 加锁:                                             │
│   SET lock_key unique_value NX EX 30            │
│   - NX: 不存在才设置                              │
│   - EX: 设置过期时间30秒                          │
│                                                  │
│ 解锁 (Lua脚本):                                   │
│   if redis.call("GET", KEYS[1]) == ARGV[1] then  │
│       return redis.call("DEL", KEYS[1])          │
│   else                                           │
│       return 0                                   │
│   end                                            │
└──────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────┐
│ 方案二: Redisson (生产推荐)                        │
├──────────────────────────────────────────────────┤
│ 优势:                                             │
│   - 可重入锁                                      │
│   - 看门狗自动续期                                │
│   - 红锁(RedLock)高可用                           │
│   - 读写锁支持                                    │
└──────────────────────────────────────────────────┘

注意事项:
┌──────────────────────────────────────────────────┐
│ 1. 必须设置过期时间 (防死锁)                      │
│ 2. value必须唯一 (防误删)                         │
│ 3. 解锁必须原子 (Lua脚本)                         │
│ 4. 锁续期问题 (业务执行时间 > 锁过期时间)         │
│ 5. 主从切换可能丢锁 (RedLock解决)                 │
└──────────────────────────────────────────────────┘
```

### 进阶题 (6-10)

**6. 如何解决缓存穿透、缓存击穿、缓存雪崩?**

```
答案:

缓存穿透:
┌──────────────────────────────────────────────────┐
│ 定义: 查询不存在的数据,缓存和DB都没有             │
│                                                  │
│ 解决:                                            │
│   1. 缓存空值 (设置短过期时间)                    │
│   2. 布隆过滤器 (预先判断是否存在)                │
│   3. 参数校验 (拦截非法请求)                      │
└──────────────────────────────────────────────────┘

缓存击穿:
┌──────────────────────────────────────────────────┐
│ 定义: 热点key过期,大量并发同时查询DB              │
│                                                  │
│ 解决:                                            │
│   1. 分布式锁 (只让一个线程查DB)                  │
│   2. 逻辑过期 (后台异步刷新)                      │
│   3. 热点数据永不过期                             │
└──────────────────────────────────────────────────┘

缓存雪崩:
┌──────────────────────────────────────────────────┐
│ 定义: 大量key同时过期或Redis宕机                  │
│                                                  │
│ 解决:                                            │
│   1. 过期时间随机化                               │
│   2. 多级缓存 (本地缓存 + Redis)                  │
│   3. 熔断降级                                     │
│   4. Redis高可用 (主从+哨兵/集群)                 │
│   5. 缓存预热 (启动时加载热点数据)                │
└──────────────────────────────────────────────────┘
```

**7. Redis的集群方案有哪些?各有什么特点?**

```
答案:

┌──────────────────────────────────────────────────────┐
│              主从复制 (Master-Slave)                  │
├──────────────────────────────────────────────────────┤
│ 架构:                                                │
│   Master (读写) ──复制──→ Slave (只读)               │
│                                                      │
│ 特点:                                                │
│   - 实现简单                                         │
│   - 读写分离                                         │
│   - 手动故障转移                                     │
│                                                      │
│ 问题:                                                │
│   - Master宕机需手动切换                             │
│   - 主从延迟                                         │
└──────────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────────┐
│              哨兵模式 (Sentinel)                      │
├──────────────────────────────────────────────────────┤
│ 架构:                                                │
│   ┌──────────────┐                                   │
│   │   Sentinel   │ 监控+故障转移                     │
│   │  (多个)       │                                   │
│   └──────┬───────┘                                   │
│          ↓                                           │
│   Master ──→ Slave                                   │
│                                                      │
│ 功能:                                                │
│   - 监控: 检查Master/Slave是否存活                    │
│   - 提醒: 发现问题通知管理员                          │
│   - 自动故障转移: 选举新Master                        │
└──────────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────────┐
│              集群模式 (Cluster)                       │
├──────────────────────────────────────────────────────┤
│ 架构:                                                │
│   ┌───────┐   ┌───────┐   ┌───────┐                   │
│   │Master1│   │Master2│   │Master3│                  │
│   │Slot 0-5460│ │Slot 5461-10922│ │Slot 10923-16383││
│   └───┬───┘   └───┬───┘   └───┬───┘                  │
│       ↓           ↓           ↓                      │
│   ┌───────┐   ┌───────┐   ┌───────┐                   │
│   │Slave1 │   │Slave2 │   │Slave3 │                  │
│   └───────┘   └───────┘   └───────┘                   │
│                                                      │
│ 特点:                                                │
│   - 数据分片 (16384个槽位)                           │
│   - 分布式存储                                        │
│   - 自动故障转移                                      │
│   - 线性扩展能力                                      │
└──────────────────────────────────────────────────────┘
```

**8. 如何保证缓存与数据库的一致性?**

```
答案:

┌──────────────────────────────────────────────────────┐
│             Cache-Aside Pattern (推荐)                │
├──────────────────────────────────────────────────────┤
│ 读流程:                                              │
│   1. 先查缓存                                        │
│   2. 命中则返回                                      │
│   3. 未命中则查DB,写入缓存                            │
│                                                      │
│ 写流程:                                              │
│   1. 先更新DB                                        │
│   2. 再删除缓存                                      │
│                                                      │
│ 为什么删除而不是更新缓存?                             │
│   - 更新缓存需要两次序列化                            │
│   - 并发写可能导致脏数据                              │
│   - 懒加载更符合访问模式                              │
└──────────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────────┐
│                  延时双删策略                          │
├──────────────────────────────────────────────────────┤
│ 解决并发读写导致的数据不一致:                         │
│                                                      │
│ 线程A: 更新DB → 删除缓存 → (延时500ms) → 再次删除缓存 │
│                                                      │
│ 时序问题:                                            │
│   1. 缓存失效                                        │
│   2. 线程A更新DB                                     │
│   3. 线程B读DB(旧值) → 写入缓存                       │
│   4. 线程A删除缓存                                   │
│                                                      │
│ 延时双删确保线程B写入的脏数据被删除                    │
└──────────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────────┐
│                  订阅Binlog                           │
├──────────────────────────────────────────────────────┤
│ 架构:                                                │
│   DB → Binlog → Canal → 删除缓存                      │
│                                                      │
│ 优点:                                                │
│   - 解耦                                             │
│   - 最终一致性保证                                   │
└──────────────────────────────────────────────────────┘

结论:
  最终一致性 (推荐) > 强一致性 (性能代价大)
```

**9. Redis的跳跃表(ZSet底层)是如何实现的?为什么使用跳表而不是红黑树?**

```
答案:

跳跃表结构:
┌──────────────────────────────────────────────────────┐
│ Level 4:    ┌─────→ 50 ──────────────→ NULL          │
│ Level 3:    └─────→ 50 ────→ 70 ────→ NULL          │
│ Level 2:    └─────→ 50 ────→ 70 ────→ 90 ────→ NULL│
│ Level 1: 10 → 20 → 50 → 60 → 70 → 90 → 100 → NULL  │
│                                                      │
│ 最底层是完整的有序链表                                │
│ 上层是索引层,随机生成                                 │
└──────────────────────────────────────────────────────┘

查找过程 (查找70):
┌──────────────────────────────────────────────────────┐
│ 1. 从最高层开始,找到第一个 > 70 的节点               │
│ 2. 向下一层,继续查找                                │
│ 3. 重复直到找到目标                                  │
│                                                      │
│ 时间复杂度: O(logN)                                  │
└──────────────────────────────────────────────────────┘

为什么用跳表而不是红黑树?
┌──────────────────────────────────────────────────────┐
│ 1. 实现简单                                          │
│    - 跳表代码约100行                                  │
│    - 红黑树代码复杂,易出错                           │
│                                                      │
│ 2. 范围查询效率高                                    │
│    - 找到起点后顺序遍历即可                          │
│    - 红黑树需要中序遍历                              │
│                                                      │
│ 3. 内存占用可控                                      │
│    - 平均每个节点1.33个指针                          │
│    - 红黑树每个节点固定2个指针                       │
│                                                      │
│ 4. 并发友好                                          │
│    - 插入只需修改局部指针                            │
│    - 红黑树需要频繁旋转                              │
└──────────────────────────────────────────────────────┘
```

**10. Redis如何实现消息队列?与专业MQ的对比?**

```
答案:

Redis实现消息队列的方式:
┌──────────────────────────────────────────────────────┐
│ 1. List + BRPOP                                       │
│    - LPUSH生产, BRPOP消费                             │
│    - 阻塞式获取,避免轮询                              │
│    - 简单可靠                                        │
│                                                      │
│ 缺点:                                                │
│   - 无消息确认机制                                   │
│   - 无消息持久化保证                                 │
│   - 单消费者模式                                     │
├──────────────────────────────────────────────────────┤
│ 2. Pub/Sub                                           │
│    - PUBLISH发布, SUBSCRIBE订阅                       │
│    - 实时推送                                        │
│                                                      │
│ 缺点:                                                │
│   - 消息不持久化,离线丢失                            │
│   - 无消息确认                                       │
│   - 无消息堆积                                       │
├──────────────────────────────────────────────────────┤
│ 3. Stream (5.0+)                                     │
│    - XADD添加消息                                     │
│    - XREAD消费消息                                    │
│    - XACK确认消息                                     │
│    - 消费者组支持                                     │
│                                                      │
│ 优势:                                                │
│   - 消息持久化                                       │
│   - 消费者组                                        │
│   - 消息确认                                        │
│   - 消息回溯                                        │
└──────────────────────────────────────────────────────┘

与专业MQ对比:
┌──────────────────────────────────────────────────────┐
│                    Redis Stream    RabbitMQ   Kafka  │
├──────────────────────────────────────────────────────┤
│ 消息持久化               ✓              ✓         ✓  │
│ 消息确认                 ✓              ✓         ✓  │
│ 消费者组                 ✓              ✓         ✓  │
│ 消息堆积                 有限           强        强 │
│ 吞吐量                   中             中        高  │
│ 延迟                     低             中        低  │
│ 功能丰富度               中             高        高  │
│ 运维复杂度               低             中        高  │
└──────────────────────────────────────────────────────┘

选型建议:
┌──────────────────────────────────────────────────────┐
│ Redis Stream:                                        │
│   - 轻量级消息队列                                   │
│   - 已有Redis基础设施                                │
│   - 消息量不大                                       │
│                                                      │
│ RabbitMQ:                                            │
│   - 需要复杂路由规则                                 │
│   - 需要可靠消息投递                                 │
│                                                      │
│ Kafka:                                               │
│   - 大数据量日志收集                                 │
│   - 流式处理                                         │
│   - 高吞吐量场景                                     │
└──────────────────────────────────────────────────────┘
```

### 实战题 (11-15)

**11. 设计一个秒杀系统,要求防止超卖、防止重复购买、高并发处理。**

```
答案:

系统架构:
┌──────────────────────────────────────────────────────┐
│                    用户请求                           │
│                        ↓                             │
│              ┌────────────────┐                      │
│              │  CDN/静态资源   │                      │
│              └────────┬───────┘                      │
│                       ↓                             │
│              ┌────────────────┐                      │
│              │   限流层       │                      │
│              │ (令牌桶/漏桶)  │                      │
│              └────────┬───────┘                      │
│                       ↓                             │
│              ┌────────────────┐                      │
│              │  分布式锁      │                      │
│              │  (Redisson)   │                      │
│              └────────┬───────┘                      │
│                       ↓                             │
│         ┌─────────────┴─────────────┐               │
│         ↓                           ↓              │
│  ┌──────────────┐          ┌──────────────┐        │
│  │ Redis预扣库存 │          │  去重判断    │        │
│  │  (DECR原子)   │          │  (Set/SADD) │        │
│  └───────┬──────┘          └───────┬──────┘        │
│          └────────────┬────────────┘               │
│                       ↓                             │
│              ┌────────────────┐                      │
│              │   消息队列     │                      │
│              │ (异步下单)     │                      │
│              └────────┬───────┘                      │
│                       ↓                             │
│              ┌────────────────┐                      │
│              │   数据库       │                      │
│              │  (创建订单)    │                      │
│              └────────────────┘                      │
└──────────────────────────────────────────────────────┘

关键代码:
```java
// Lua脚本保证原子性
String seckillScript = """
    -- 检查库存
    local stock = redis.call('GET', KEYS[1])
    if tonumber(stock) <= 0 then
        return -1
    end

    -- 检查是否已购买
    if redis.call('SISMEMBER', KEYS[2], ARGV[1]) == 1 then
        return -2
    end

    -- 原子扣减库存
    redis.call('DECR', KEYS[1])

    -- 记录已购买
    redis.call('SADD', KEYS[2], ARGV[1])

    return 1
    """;
```

优化点:

┌──────────────────────────────────────────────────────┐
│ 1. 页面静态化 + CDN加速                               │
│ 2. 按钮防抖 + 验证码                                 │
│ 3. 多级限流 (网关层、应用层)                          │
│ 4. 库存预热 (提前加载到Redis)                         │
│ 5. 异步下单 (消息队列削峰)                            │
│ 6. 数据库优化 (分库分表、读写分离)                    │
└──────────────────────────────────────────────────────┘
```

**12. 设计一个排行榜系统,支持实时更新、分页查询、用户周围排名。**

答案:

数据结构选择:
```
┌──────────────────────────────────────────────────────┐
│ 使用ZSet (有序集合)                                   │
│   - member: 用户ID                                   │
│   - score: 积分                                      │
│                                                      │
│ 优势:                                                │
│   - 自动排序                                         │
│   - O(logN)插入/删除                                 │
│   - 支持范围查询                                     │
└──────────────────────────────────────────────────────┘
```

核心实现:
```java
// 更新积分
public void updateScore(String userId, double score) {
    redisTemplate.opsForZSet().add("rank:global", userId, score);
}

// 获取Top N
public List<RankVO> getTopN(int n) {
    Set<ZSetOperations.TypedTuple<String>> tuples =
        redisTemplate.opsForZSet()
            .reverseRangeWithScores("rank:global", 0, n - 1);

    // 转换为VO并添加排名
    List<RankVO> result = new ArrayList<>();
    int rank = 1;
    for (ZSetOperations.TypedTuple<String> tuple : tuples) {
        result.add(new RankVO(rank++, tuple.getValue(), tuple.getScore()));
    }
    return result;
}

// 获取用户周围排名
public List<RankVO> getAroundUser(String userId, int range) {
    Long rank = redisTemplate.opsForZSet()
        .reverseRank("rank:global", userId);

    if (rank == null) return Collections.emptyList();

    long start = Math.max(0, rank - range);
    long end = rank + range;

    // 获取周围用户
    Set<ZSetOperations.TypedTuple<String>> tuples =
        redisTemplate.opsForZSet()
            .reverseRangeWithScores("rank:global", start, end);

    // 转换并设置排名
    // ...
}
```

性能优化:

```
┌──────────────────────────────────────────────────────┐
│ 1. 缓存Top 100到本地内存                              │
│ 2. 分片: 按时间段分表 (日榜、周榜、月榜)               │
│ 3. 定时任务归档历史数据                               │
└──────────────────────────────────────────────────────┘
```

**13. 如何实现一个分布式限流器?**

答案:

限流算法对比:

```
┌──────────────────────────────────────────────────────┐
│ 固定窗口: 简单但有边界问题                            │
│ 滑动窗口: 精确但内存占用高                            │
│ 令牌桶: 允许突发,推荐                                 │
│ 漏桶: 平滑流量                                       │
└──────────────────────────────────────────────────────┘
```

令牌桶实现 (Lua脚本):
```java
String luaScript = """
    local key = KEYS[1]
    local capacity = tonumber(ARGV[1])
    local rate = tonumber(ARGV[2])
    local now = tonumber(ARGV[3])

    -- 获取当前状态
    local last_refill = tonumber(redis.call('HGET', key, 'last_refill') or now)
    local tokens = tonumber(redis.call('HGET', key, 'tokens') or capacity)

    -- 计算新令牌数
    local delta = math.max(0, now - last_refill)
    local new_tokens = math.min(capacity, tokens + delta * rate / 1000)

    -- 尝试获取令牌
    if new_tokens >= 1 then
        redis.call('HMSET', key, 'tokens', new_tokens - 1, 'last_refill', now)
        redis.call('EXPIRE', key, 3600)
        return 1
    else
        return 0
    end
    """;
```

应用级限流:

```
┌──────────────────────────────────────────────────────┐
│ 1. 接口限流: 限制每个接口的QPS                        │
│ 2. 用户限流: 限制每个用户的请求频率                   │
│ 3. IP限流: 防刷                                     │
│ 4. 全局限流: 保护系统整体                            │
└──────────────────────────────────────────────────────┘
```

**14. 如何实现延迟任务队列(如订单超时取消)?**

答案:

方案一: Redis ZSet

┌──────────────────────────────────────────────────────┐
│ 原理:                                                │
│   - score = 执行时间戳                               │
│   - member = 任务ID                                  │
│                                                      │
│ 生产者:                                              │
│   ZADD delay:queue execute_time task_id             │
│                                                      │
│ 消费者:                                              │
│   ZRANGEBYSCORE delay:queue 0 当前时间戳            │
│   ZREM delay:queue task_id                          │
└──────────────────────────────────────────────────────┘
```

方案二: Redis Keyspace Notifications

```
┌──────────────────────────────────────────────────────┐
│ 原理:                                                │
│   1. 设置key并指定过期时间                           │
│   2. 监听key过期事件                                 │
│   3. 执行取消逻辑                                    │
│                                                      │
│ 缺点:                                                │
│   - 需要开启通知配置                                 │
│   - 有一定延迟                                      │
└──────────────────────────────────────────────────────┘
```

方案三: 消息队列延时队列

```
┌──────────────────────────────────────────────────────┐
│ RabbitMQ: TTL + 死信队列                             │
│ RocketMQ: 延时等级                                   │
│ Kafka: 按时间分区                                    │
└──────────────────────────────────────────────────────┘
```

推荐方案:

```
┌──────────────────────────────────────────────────────┐
│ 简单场景: Redis ZSet                                 │
│ 高可靠场景: RabbitMQ/ RocketMQ                       │
│ 大规模场景: 时间轮算法                                │
└──────────────────────────────────────────────────────┘
```

**15. 如何设计一个高可用的Redis架构?**

答案:

架构演进:

```
┌──────────────────────────────────────────────────────┐
│ 单机 → 主从 → 哨兵 → 集群 → 多活                     │
└──────────────────────────────────────────────────────┘
```

推荐架构:

```
┌──────────────────────────────────────────────────────┐
│                                                      │
│        ┌─────────────┐     ┌─────────────┐          │
│        │   Client1   │     │   Client2   │          │
│        └──────┬──────┘     └──────┬──────┘          │
│               │                    │                 │
│               └──────────┬─────────┘                 │
│                          ↓                           │
│                  ┌───────────────┐                   │
│                  │   Proxy       │                   │
│                  │ (Twemproxy/   │                   │
│                  │  Codis)       │                   │
│                  └───────┬───────┘                   │
│                          │                           │
│         ┌────────────────┼────────────────┐         │
│         ↓                ↓                ↓         │
│  ┌─────────────┐ ┌─────────────┐ ┌─────────────┐  │
│  │   Master1   │ │   Master2   │ │   Master3   │  │
│  │  (0-5460)   │ │ (5461-10922)│ │ (10923-16383)│ │
│  └──────┬──────┘ └──────┬──────┘ └──────┬──────┘  │
│         ↓                ↓                ↓         │
│  ┌─────────────┐ ┌─────────────┐ ┌─────────────┐  │
│  │   Slave1    │ │   Slave2    │ │   Slave3    │  │
│  └─────────────┘ └─────────────┘ └─────────────┘  │
│                                                      │
│                  ┌───────────────┐                   │
│                  │   Sentinel    │                   │
│                  │  (奇数个)      │                   │
│                  └───────────────┘                   │
│                                                      │
└──────────────────────────────────────────────────────┘
```

容灾策略:

```
┌──────────────────────────────────────────────────────┐
│ 1. 主从复制                                          │
│   - 数据冗余                                         │
│   - 读写分离                                         │
│                                                      │
│ 2. 哨兵监控                                          │
│   - 自动故障转移                                     │
│   - 主观/客观下线                                    │
│                                                      │
│ 3. 集群分片                                          │
│   - 数据分片                                         │
│   - 横向扩展                                        │
│                                                      │
│ 4. 多活部署                                          │
│   - 同城双活                                        │
│   - 异地容灾                                        │
└──────────────────────────────────────────────────────┘
```

监控指标:

┌──────────────────────────────────────────────────────┐
│ 1. 内存使用率                                        │
│ 2. 连接数                                            │
│ 3. 命令执行延迟                                      │
│ 4. 键空间命中率                                      │
│ 5. 主从延迟                                          │
│ 6. 持久化状态                                        │
└──────────────────────────────────────────────────────┘
```

---

## 参考资料

- Spring Boot官方文档: https://spring.io/projects/spring-boot
- Spring Data Redis文档: https://spring.io/projects/spring-data-redis
- Redis官方文档: https://redis.io/documentation
- Redis OM Spring: https://github.com/redis/redis-om-spring

---

**版本历史**:
- v1.0 (2026-06-19): 初始版本,覆盖核心场景和15道实战题

**贡献者**: Mall AI Team

**许可**: 本文档基于实战经验编写,仅供学习参考
