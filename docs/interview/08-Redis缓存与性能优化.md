# Redis缓存与性能优化——实训项目面试题精讲

> **版本**: v1.0
> **更新日期**: 2026-07-27
> **特点**: 基于实训项目实战源码，涵盖Redis缓存、分布式锁、性能优化、数据库索引等核心面试内容

---

## 目录

- [基础篇](#基础篇)
  - [题目一: Redis数据结构与应用场景](#题目一-redis数据结构与应用场景)
  - [题目二: RedisTemplate的使用与原理](#题目二-redistemplate的使用与原理)
  - [题目三: 缓存过期策略与内存淘汰](#题目三-缓存过期策略与内存淘汰)
  - [题目四: 分布式锁实现](#题目四-分布式锁实现)
- [进阶篇](#进阶篇)
  - [题目五: Redis持久化机制](#题目五-redis持久化机制)
  - [题目六: 缓存穿透/击穿/雪崩](#题目六-缓存穿透击穿雪崩)
  - [题目七: Redis序列化原理](#题目七-redis序列化原理)
  - [题目八: 分布式锁的Redlock方案](#题目八-分布式锁的redlock方案)
  - [题目九: Token管理的Redis方案](#题目九-token管理的redis方案)
- [高级篇](#高级篇)
  - [题目十: 缓存一致性设计](#题目十-缓存一致性设计)
  - [题目十一: 性能优化方法论](#题目十一-性能优化方法论)
  - [题目十二: 索引优化与EXPLAIN](#题目十二-索引优化与explain)
  - [题目十三: N+1问题解决方案](#题目十三-n1问题解决方案)
  - [题目十四: 热点缓存架构设计](#题目十四-热点缓存架构设计)
  - [题目十五: 多级缓存架构](#题目十五-多级缓存架构)

---

# 基础篇

## 题目一: Redis数据结构与应用场景

### 面试官追问

> 你们项目中使用Redis缓存了哪些数据？分别用了什么数据结构？为什么这么选？

### 期望回答

**项目实践:**
在mall-ai电商项目中，Redis被广泛应用于以下场景：

| 数据结构 | 应用场景 | 项目源码位置 |
|---------|---------|------------|
| **String** | Token管理、短信验证码、商品缓存、分布式锁 | `ProductCacheServiceImpl.java` |
| **Hash** | 登录信息存储、购物车、配置中心 | `LoginStateServiceImpl.java` |
| **List** | 登录历史、消息队列 | `LoginStateServiceImpl.java` |
| **Set** | 秒杀去重、用户关注、文章点赞 | `SeckillServiceImpl.java` |
| **ZSet** | 排行榜、延迟队列(订单超时取消) | `RankServiceImpl.java`、`OrderTimeoutQueue.java` |

### 逻辑思维链

```
数据结构选择决策树:

需求分析
    │
    ├─ 需要简单KV缓存?
    │   └─ String (商品缓存、Token、验证码)
    │
    ├─ 需要存储对象字段?
    │   └─ Hash (登录信息、用户信息)
    │
    ├─ 需要有序列表/队列?
    │   └─ List (登录历史、消息队列)
    │
    ├─ 需要去重集合?
    │   └─ Set (已购用户、关注关系)
    │
    ├─ 需要排序?
    │   └─ ZSet (排行榜、延迟队列)
    │
    └─ 需要位操作?
        └─ Bitmap (签到统计、已读未读)
```

### 核心代码示例

**String - 商品缓存：**
```java
// 源码: ProductCacheServiceImpl.java
// 使用String存储商品对象(JSON序列化)
public Product getProductByIdManual(Long id) {
    String cacheKey = CACHE_KEY_PREFIX + id;
    // 1. 查缓存
    Object cachedValue = redisTemplate.opsForValue().get(cacheKey);
    if (cachedValue != null) {
        return (Product) cachedValue;
    }
    // 2. 查DB并回填缓存
    Product product = productMapper.selectById(id);
    if (product != null) {
        redisTemplate.opsForValue().set(cacheKey, product, 
            1800 + (long)(Math.random() * 300), TimeUnit.SECONDS);
    }
    return product;
}
```

**Hash - 登录信息：**
```java
// 源码: LoginStateServiceImpl.java
// 使用Hash存储用户登录信息，方便单字段读写
private void saveLoginInfo(Long userId, String token, LocalDateTime loginTime, 
                           String loginIp, String device, String location,
                           LocalDateTime expireTime) {
    String infoKey = LOGIN_INFO_KEY_PREFIX + userId;  // auth:login:info:{userId}
    HashOperations<String, String, String> hashOps = redisTemplate.opsForHash();
    Map<String, String> infoMap = new HashMap<>();
    infoMap.put("token", token);
    infoMap.put("loginTime", loginTime.format(formatter));
    infoMap.put("loginIp", loginIp);
    infoMap.put("device", device);
    infoMap.put("location", location);
    infoMap.put("expireTime", expireTime.format(formatter));
    hashOps.putAll(infoKey, infoMap);
    redisTemplate.expire(infoKey, TOKEN_EXPIRE_DAYS, TimeUnit.DAYS);
}
```

**ZSet - 排行榜：**
```java
// 源码: RankServiceImpl.java
// 使用ZSet实现实时排行榜
public void updateScore(Long userId, double scoreDelta) {
    String rankKey = RANK_KEY + LocalDate.now();  // rank:daily:2026-07-27
    // 原子递增积分
    redisTemplate.opsForZSet().incrementScore(rankKey, String.valueOf(userId), scoreDelta);
}

public List<RankDTO> getTopN(int n) {
    String rankKey = RANK_KEY + LocalDate.now();
    // 降序获取Top N
    Set<ZSetOperations.TypedTuple<String>> tuples = 
        redisTemplate.opsForZSet().reverseRangeWithScores(rankKey, 0, n - 1);
    // 转换为DTO...
}
```

### 面试追问

1. **ZSet底层数据结构是什么？** 跳表(SkipList) + 哈希表，跳表支持O(logN)的排序查询，哈希表支持O(1)的成员查找。
2. **Hash的底层编码？** 当元素数量<512且单值<64字节时使用ziplist(压缩列表)，否则使用hashtable。
3. **为什么ZSet用跳表不用红黑树？** 跳表实现简单(约100行)、范围查询效率高(找到起点后顺序遍历)、并发友好(插入只需修改局部指针)。

---

## 题目二: RedisTemplate的使用与原理

### 面试官追问

> 项目中用的是`StringRedisTemplate`还是`RedisTemplate`？有什么区别？为什么选这个？

### 期望回答

**项目实践:**
项目中使用的是`StringRedisTemplate` + `RedisTemplate<String, Object>`两种方式。

**源码分析:**
```java
// 源码: RedisConfig.java
@Bean
public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
    RedisTemplate<String, Object> template = new RedisTemplate<>();
    template.setConnectionFactory(connectionFactory);
    // Key使用String序列化
    template.setKeySerializer(new StringRedisSerializer());
    template.setHashKeySerializer(new StringRedisSerializer());
    // Value使用JSON序列化，便于查看和调试
    GenericJackson2JsonRedisSerializer jsonSerializer = createJsonSerializer();
    template.setValueSerializer(jsonSerializer);
    template.setHashValueSerializer(jsonSerializer);
    template.afterPropertiesSet();
    return template;
}

@Bean
public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory connectionFactory) {
    StringRedisTemplate template = new StringRedisTemplate();
    template.setConnectionFactory(connectionFactory);
    return template;
}
```

### 对比分析

```
┌──────────────────────────────────────────────────────────────┐
│              StringRedisTemplate vs RedisTemplate              │
├──────────────────────────────────────────────────────────────┤
│                        StringRedisTemplate                     │
│  - 继承自RedisTemplate<String, String>                        │
│  - key和value都是StringRedisSerializer(UTF-8编码)             │
│  - 适用于简单KV场景，如Token、验证码、计数器                    │
│  - 性能更好，无需序列化对象                                    │
│  - 存储的值可读性好                                          │
├──────────────────────────────────────────────────────────────┤
│                        RedisTemplate                           │
│  - 默认使用JdkSerializationRedisSerializer                    │
│  - 存储二进制数据，不可读，占用空间大                          │
│  - 项目自定义配置：key用String，value用JSON                    │
│  - 适用于存储对象(如商品信息、用户信息)                        │
│  - 需要配置序列化器，否则默认JDK序列化会有问题                  │
└──────────────────────────────────────────────────────────────┘
```

### 核心API使用

```
opsForValue()  → ValueOperations   → String操作
opsForHash()   → HashOperations    → Hash操作
opsForList()   → ListOperations    → List操作
opsForSet()    → SetOperations     → Set操作
opsForZSet()   → ZSetOperations    → ZSet操作
opsForGeo()    → GeoOperations     → 地理位置操作
boundValueOps()→ BoundValueOperations → 绑定key的操作
```

### 面试追问

1. **`opsForValue()`和`boundValueOps()`有什么区别？** `opsForValue()`每次操作都需要指定key，`boundValueOps()`绑定key后可以连续操作同一个key，减少参数传递。
2. **`executePipelined`和`execute`有什么区别？** Pipeline将多个命令打包发送，减少网络往返，但必须保证返回类型一致。`execute`逐条执行。
3. **`SessionCallback`的作用？** 用于开启Redis事务（`MULTI/EXEC/DISCARD`），保证一批命令的原子性执行。

---

## 题目三: 缓存过期策略与内存淘汰

### 面试官追问

> 项目中缓存过期时间怎么设置的？如果大量缓存同时过期会有什么问题？怎么解决？

### 期望回答

**项目实践:**
```java
// 源码: ProductCacheServiceImpl.java
// 设置随机过期时间，防止缓存雪崩
long expireTime = 1800 + (long)(Math.random() * 300);  // 1800~2100秒
redisTemplate.opsForValue().set(cacheKey, product, expireTime, TimeUnit.SECONDS);
```

### 过期键删除策略

```
┌──────────────────────────────────────────────────────────────┐
│  Redis过期键删除策略                                           │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  1. 惰性删除 (Lazy Expiration)                               │
│     - 原理：访问key时检查是否过期，过期则删除                  │
│     - 优点：CPU友好，只在访问时检查                           │
│     - 缺点：过期key可能长期占用内存（没有被访问就不会删除）      │
│                                                              │
│  2. 定期删除 (Regular Expiration)                            │
│     - 原理：每秒10次，每次随机抽取20个key检查                  │
│     - 如果过期比例>25%，继续抽查                              │
│     - 默认频率：hz=10（可配置）                              │
│     - 优点：平衡CPU和内存                                     │
│     - 缺点：可能部分key未及时删除                             │
│                                                              │
│  3. 内存淘汰策略 (当内存达到上限时触发)                        │
│     - noeviction: 不淘汰，返回错误（默认）                     │
│     - allkeys-lru: 淘汰最近最少使用的key                      │
│     - volatile-lru: 从设置了过期时间的key中淘汰LRU             │
│     - allkeys-lfu: 淘汰最少使用的key                          │
│     - volatile-lfu: 从设置了过期时间的key中淘汰LFU             │
│     - allkeys-random: 随机淘汰                               │
│     - volatile-ttl: 淘汰即将过期的key                         │
└──────────────────────────────────────────────────────────────┘
```

### 缓存过期时间设计策略

```
┌──────────────────────────────────────────────────────────────┐
│                    缓存过期时间设计策略                          │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  1. 固定过期时间 + 随机偏移                                   │
│     - 产品缓存: 1800 + random(0, 300) 秒                     │
│     - 目的：防止大量key同时过期造成缓存雪崩                     │
│     - 源码：ProductCacheServiceImpl.java                     │
│                                                              │
│  2. 分层过期时间                                              │
│     - 热点数据: 30分钟                                        │
│     - 普通数据: 10分钟                                        │
│     - 配置信息: 1小时                                         │
│     - 源码：RedisConfig.java 中的cacheManager配置              │
│                                                              │
│  3. 业务匹配过期时间                                          │
│     - Token: 7天（匹配用户登录周期）                           │
│     - 验证码: 5分钟（匹配验证码有效期）                        │
│     - 订单锁: 30分钟（匹配订单支付时限）                       │
│     - 购物车: 30天（匹配用户购物习惯）                         │
│                                                              │
│  4. 逻辑过期（永不过期 + 异步刷新）                            │
│     - value中存储逻辑过期时间字段                              │
│     - 后台线程定时刷新                                       │
│     - 适用于热点数据，避免缓存击穿                             │
└──────────────────────────────────────────────────────────────┘
```

### 面试追问

1. **LRU和LFU的区别？** LRU基于最近访问时间，LFU基于访问频率。LFU能更好地防止"缓存污染"（一次性的大量访问导致热点数据被淘汰）。
2. **Redis的近似LRU实现？** Redis没有实现标准的LRU（需要维护链表），而是采样淘汰（默认采样5个key，淘汰最旧的）。可以通过`maxmemory-samples`参数调整采样数，越大越接近标准LRU。
3. **项目中如何选择合适的淘汰策略？** 电商项目推荐`allkeys-lru`，因为商品维度的数据访问符合"二八定律"，20%的热点数据承担80%的访问量。

---

## 题目四: 分布式锁实现

### 面试官追问

> 项目中的分布式锁是怎么实现的？为什么不用synchronized？如果锁超时了业务还没执行完怎么办？

### 期望回答

**项目实践:**
```java
// 源码: ProductCacheServiceImpl.java
// 使用SETNX + 过期时间实现分布式锁，防止缓存击穿
public Product getProductByIdManual(Long id) {
    String cacheKey = CACHE_KEY_PREFIX + id;
    // 1. 查缓存
    Object cachedValue = redisTemplate.opsForValue().get(cacheKey);
    if (cachedValue != null) return (Product) cachedValue;
    
    // 2. 缓存未命中，获取分布式锁
    String lockKey = LOCK_KEY_PREFIX + id;
    Boolean locked = redisTemplate.opsForValue()
        .setIfAbsent(lockKey, "1", LOCK_EXPIRE_TIME, TimeUnit.SECONDS);
    
    if (Boolean.TRUE.equals(locked)) {
        // 获取锁成功，查DB
        Product product = productMapper.selectById(id);
        if (product != null) {
            redisTemplate.opsForValue().set(cacheKey, product, 
                1800 + (long)(Math.random() * 300), TimeUnit.SECONDS);
        }
        // 释放锁
        redisTemplate.delete(lockKey);
        return product;
    } else {
        // 获取锁失败，等待重试
        Thread.sleep(50);
        return getProductByIdManual(id);  // 递归重试
    }
}
```

### 分布式锁的演进

```
┌──────────────────────────────────────────────────────────────┐
│              分布式锁实现方案演进                               │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  方案一: SETNX + EXPIRE (不推荐)                              │
│  ┌────────────────────────────────────────────────────────┐  │
│  │ 问题: 非原子操作，SETNX成功后程序崩溃，EXPIRE未执行      │  │
│  │      导致死锁                                          │  │
│  └────────────────────────────────────────────────────────┘  │
│                                                              │
│  方案二: SET key value NX EX seconds (推荐，项目使用)          │
│  ┌────────────────────────────────────────────────────────┐  │
│  │ 优势: 原子操作，设置值和过期时间一起完成                  │  │
│  │ 示例: SET lock:product:1 "1" NX EX 10                  │  │
│  │ 问题: 锁超时后业务未完成，锁被释放                     │  │
│  └────────────────────────────────────────────────────────┘  │
│                                                              │
│  方案三: Redisson (生产推荐)                                  │
│  ┌────────────────────────────────────────────────────────┐  │
│  │ 优势: 可重入锁、看门狗自动续期、红锁                     │  │
│  │ 看门狗: 默认锁30秒，每10秒续期一次                       │  │
│  └────────────────────────────────────────────────────────┘  │
│                                                              │
│  方案四: RedLock (多节点高可用)                                │
│  ┌────────────────────────────────────────────────────────┐  │
│  │ 优势: 在N个Redis节点上获取锁，过半成功即认为获取成功      │  │
│  │ 适用: 对锁可靠性要求极高的场景                          │  │
│  └────────────────────────────────────────────────────────┘  │
└──────────────────────────────────────────────────────────────┘
```

### 解锁的Lua脚本保证原子性

```java
// 源码: SimpleDistributedLock.java
// 使用Lua脚本保证解锁原子性：只有锁的持有者才能释放锁
private static final String UNLOCK_SCRIPT =
    "if redis.call('GET', KEYS[1]) == ARGV[1] then " +
    "    return redis.call('DEL', KEYS[1]) " +
    "else " +
    "    return 0 " +
    "end";

public boolean releaseLock(String lockKey, String lockValue) {
    String key = LOCK_PREFIX + lockKey;
    Long result = redisTemplate.execute(
        (connection) -> connection.eval(
            UNLOCK_SCRIPT.getBytes(),
            ScriptType.READ_WRITE,
            1,
            key.getBytes(),
            lockValue.getBytes()
        ), true);
    return Long.valueOf(1L).equals(result);
}
```

### 面试追问

1. **为什么要用UUID作为锁的value？** 防止误删其他线程的锁。线程A超时释放锁，线程B获取锁，线程A业务执行完删除锁（实际删的是线程B的锁）。使用UUID可以确保只有锁的持有者才能释放。
2. **项目中的`getProductByIdManual`递归重试有什么问题？** 递归深度可能导致栈溢出，更推荐使用`while`循环 + `tryLock`等待机制，或者使用`Redisson`的`tryLock(waitTime, leaseTime, unit)`。
3. **Redis主从切换时分布式锁会丢失吗？** 会的。如果Master加锁成功但未同步到Slave，Master宕机后Slave晋升为Master，锁丢失。RedLock方案可以解决这个问题。

---

# 进阶篇

## 题目五: Redis持久化机制

### 面试官追问

> Redis是内存数据库，如果宕机了数据会丢吗？RDB和AOF有什么区别？项目中怎么配置的？

### 期望回答

**项目实践:**
项目中采用混合持久化模式（RDB + AOF），在redis.conf中配置：

```yaml
# RDB配置 (快照)
save 900 1       # 900秒内至少1次修改
save 300 10      # 300秒内至少10次修改
save 60 10000    # 60秒内至少10000次修改

# AOF配置 (追加日志)
appendonly yes
appendfsync everysec  # 每秒同步

# 混合持久化 (推荐)
aof-use-rdb-preamble yes
```

### 持久化机制对比

```
┌──────────────────────────────────────────────────────────────┐
│               RDB (Redis Database) 快照持久化                   │
├──────────────────────────────────────────────────────────────┤
│  原理: 定时将内存数据快照保存到dump.rdb文件                     │
│                                                              │
│  优点:                                                       │
│  - 文件紧凑，适合备份和灾难恢复                                │
│  - 恢复速度快（直接加载RDB文件）                              │
│  - 对性能影响小（fork子进程处理，主进程继续服务）              │
│                                                              │
│  缺点:                                                       │
│  - 可能丢失最后一次快照后的数据（如配置save 900 1，最多丢15分钟）│
│  - 大数据集fork时可能阻塞（Redis pauses）                     │
└──────────────────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────────────────┐
│               AOF (Append Only File) 追加日志                   │
├──────────────────────────────────────────────────────────────┤
│  原理: 记录所有写命令到appendonly.aof文件                      │
│                                                              │
│  优点:                                                       │
│  - 数据安全性高，最多丢失1秒数据（appendfsync everysec）       │
│  - AOF文件可读，可通过分析AOF文件排查问题                      │
│  - 支持AOF重写（BGREWRITEAOF），压缩文件体积                   │
│                                                              │
│  缺点:                                                       │
│  - 文件体积比RDB大                                           │
│  - 恢复速度比RDB慢                                           │
│  - 对性能有一定影响（fsync操作）                              │
└──────────────────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────────────────┐
│               混合持久化 (推荐，Redis 4.0+)                     │
├──────────────────────────────────────────────────────────────┤
│  原理: AOF重写时以RDB格式写入，后续增量以AOF追加               │
│                                                              │
│  优点: 兼顾恢复速度（RDB部分）和数据安全（AOF部分）             │
│  配置: aof-use-rdb-preamble yes                               │
└──────────────────────────────────────────────────────────────┘
```

### 持久化策略选择

```
业务场景                    推荐策略                    理由
─────────────────────────────────────────────────────────
缓存场景(可丢失)           RDB                         高性能，可接受数据丢失
金融场景(不能丢)           AOF everysec                 数据安全优先
电商项目(平衡)            混合持久化                   兼顾安全与性能
纯缓存(不重要)            关闭持久化                   极致性能
```

### 面试追问

1. **RDB的fork过程对Redis性能有什么影响？** fork采用写时复制(copy-on-write)机制，fork瞬间会阻塞主进程（通常是毫秒级），fork后子进程和主进程共享内存，只有主进程修改数据时才会复制内存页。如果写入量大，内存占用会翻倍。
2. **AOF的三种appendfsync策略？** always（每次写命令都同步，最安全但最慢）、everysec（每秒同步，折中）、no（由操作系统决定，最快但可能丢数据）。
3. **AOF重写的过程？** 触发条件（文件大小超过上次重写后的100%且大于64MB）→ fork子进程 → 读取当前内存数据生成最小命令集 → 写入临时文件 → 替换原文件。

---

## 题目六: 缓存穿透/击穿/雪崩

### 面试官追问

> 项目中如何解决缓存穿透、缓存击穿、缓存雪崩？你们的商品缓存服务是怎么处理的？

### 期望回答

**项目实践:**
```java
// 源码: ProductCacheServiceImpl.java
// 1. 缓存击穿: 使用分布式锁，只让一个线程查DB
public Product getProductByIdManual(Long id) {
    // 先查缓存
    Object cachedValue = redisTemplate.opsForValue().get(cacheKey);
    if (cachedValue != null) return (Product) cachedValue;
    
    // 获取分布式锁，防止缓存击穿
    Boolean locked = redisTemplate.opsForValue()
        .setIfAbsent(lockKey, "1", LOCK_EXPIRE_TIME, TimeUnit.SECONDS);
    
    if (Boolean.TRUE.equals(locked)) {
        // 获取锁成功，查DB
        Product product = productMapper.selectById(id);
        if (product != null) {
            // 2. 缓存雪崩: 设置随机过期时间
            long expireTime = 1800 + (long)(Math.random() * 300);
            redisTemplate.opsForValue().set(cacheKey, product, expireTime, TimeUnit.SECONDS);
        }
        return product;
    } else {
        // 获取锁失败，等待重试
        Thread.sleep(50);
        return getProductByIdManual(id);
    }
}
```

### 三大缓存问题详解

```
┌──────────────────────────────────────────────────────────────┐
│  缓存穿透: 查询不存在的数据，缓存和DB都没有                    │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  场景: 恶意请求商品ID=-1，每次都会穿透缓存查DB                 │
│                                                              │
│  解决方案:                                                   │
│  1. 缓存空值 (项目中使用)                                    │
│     - 查DB返回null时，缓存null值并设置短过期时间(如60秒)       │
│     - 优点: 简单有效                                        │
│     - 缺点: 占用内存，需要防缓存穿透的key堆积                  │
│                                                              │
│  2. 布隆过滤器                                               │
│     - 预热所有合法ID到布隆过滤器                              │
│     - 查询前先判断ID是否可能存在（一定不存在则直接返回）        │
│     - 优点: 内存占用极小                                     │
│     - 缺点: 有误判率，实现复杂                                │
│                                                              │
│  3. 参数校验                                                 │
│     - 提前拦截非法请求，如ID格式校验、范围校验                  │
└──────────────────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────────────────┐
│  缓存击穿: 热点key过期，大量并发请求同时查询DB                  │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  场景: 秒杀商品详情页的热点key过期，上万个请求同时查DB          │
│                                                              │
│  解决方案:                                                   │
│  1. 分布式锁 (项目中使用)                                    │
│     - 只有获取锁的线程查DB，其他线程等待后从缓存获取            │
│     - 优点: 实现简单，保证只有一个线程查DB                     │
│     - 源码: ProductCacheServiceImpl.java                     │
│                                                              │
│  2. 逻辑过期                                                 │
│     - value中包含逻辑过期时间字段                              │
│     - 发现过期时，获取锁的线程异步刷新缓存                      │
│     - 其他线程直接返回旧数据                                  │
│                                                              │
│  3. 热点数据永不过期                                          │
│     - 定时任务主动刷新热点缓存                                │
│     - 适用于访问量极大的热点key                               │
└──────────────────────────────────────────────────────────────┘

┌──────────────────────────────────────────────────────────────┐
│  缓存雪崩: 大量key同时过期或Redis宕机，所有请求打到DB          │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  场景: 批量上架商品缓存过期时间相同，同时过期导致DB压力暴增      │
│                                                              │
│  解决方案:                                                   │
│  1. 过期时间随机化 (项目中使用)                               │
│     - 基础过期时间 + 随机偏移量                               │
│     - 源码: expireTime = 1800 + random(0, 300)               │
│                                                              │
│  2. 多级缓存                                                 │
│     - L1: 本地缓存(Caffeine)                                 │
│     - L2: 分布式缓存(Redis)                                  │
│     - Redis宕机时，本地缓存仍能提供服务                        │
│                                                              │
│  3. 熔断降级                                                 │
│     - 监控缓存命中率，触发阈值时降级返回默认值                  │
│                                                              │
│  4. Redis高可用                                              │
│     - 主从复制 + 哨兵/集群                                    │
│     - 避免单点故障                                           │
│                                                              │
│  5. 缓存预热                                                 │
│     - 应用启动时加载热点数据到缓存                            │
│     - 源码: warmUpCache()                                    │
└──────────────────────────────────────────────────────────────┘
```

### 面试追问

1. **布隆过滤器的原理？** 使用多个哈希函数将元素映射到位数组的多个位置，查询时所有位置都为1则可能存在，有一个为0则一定不存在。有误判率（false positive），但无漏判（false negative）。
2. **项目中缓存空值需要注意什么？** 空值缓存时间要短（如60秒），防止大量空key占用内存。同时要防止恶意攻击者构造大量不存在的key。
3. **缓存预热如何实现？** 项目中的`warmUpCache()`方法：查询热门商品ID列表 → 批量调用`getProductById()`加载到缓存。可以结合`@PostConstruct`或`CommandLineRunner`在应用启动时执行。

---

## 题目七: Redis序列化原理

### 面试官追问

> 项目中Redis的序列化是怎么配置的？为什么value用JSON序列化？JDK序列化有什么问题？

### 期望回答

**项目实践:**
```java
// 源码: RedisConfig.java
// 自定义RedisTemplate，key用String序列化，value用JSON序列化
@Bean
public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
    RedisTemplate<String, Object> template = new RedisTemplate<>();
    template.setConnectionFactory(connectionFactory);
    
    // 创建JSON序列化器
    GenericJackson2JsonRedisSerializer jsonSerializer = createJsonSerializer();
    
    // Key使用String序列化
    template.setKeySerializer(new StringRedisSerializer());
    template.setHashKeySerializer(new StringRedisSerializer());
    
    // Value使用JSON序列化
    template.setValueSerializer(jsonSerializer);
    template.setHashValueSerializer(jsonSerializer);
    
    template.afterPropertiesSet();
    return template;
}

private GenericJackson2JsonRedisSerializer createJsonSerializer() {
    ObjectMapper objectMapper = new ObjectMapper();
    objectMapper.setVisibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.ANY);
    objectMapper.activateDefaultTyping(LaissezFaireSubTypeValidator.instance,
        ObjectMapper.DefaultTyping.NON_FINAL);
    objectMapper.registerModule(new JavaTimeModule());  // 支持Java 8时间类型
    return new GenericJackson2JsonRedisSerializer(objectMapper);
}
```

### 序列化方案对比

```
┌──────────────────────────────────────────────────────────────┐
│               Redis序列化方案对比                               │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  JDK序列化 (默认)                                             │
│  ┌────────────────────────────────────────────────────────┐  │
│  │ 优点: 无需配置，开箱即用                                │  │
│  │ 缺点:                                                │  │
│  │  - 二进制格式，不可读，无法通过redis-cli直接查看         │  │
│  │  - 占用空间大（包含类信息、继承结构等）                  │  │
│  │  - 需实现Serializable接口                              │  │
│  │  - 反序列化性能差                                      │  │
│  │  - 类结构变更后可能反序列化失败                         │  │
│  └────────────────────────────────────────────────────────┘  │
│                                                              │
│  JSON序列化 (项目使用)                                        │
│  ┌────────────────────────────────────────────────────────┐  │
│  │ 优点:                                                │  │
│  │  - 文本格式，可读性强，支持redis-cli查看                │  │
│  │  - 占用空间适中                                       │  │
│  │  - 跨语言兼容 (Python、Go等可读取)                      │  │
│  │  - 序列化/反序列化性能好                               │  │
│  │ 缺点:                                                │  │
│  │  - 需要存储类型信息(@class)，增加空间开销               │  │
│  │  - 大对象序列化时性能略低于二进制协议                    │  │
│  │  - 集合泛型类型信息可能丢失                             │  │
│  └────────────────────────────────────────────────────────┘  │
│                                                              │
│  String序列化                                                 │
│  ┌────────────────────────────────────────────────────────┐  │
│  │ 优点: 性能最好，空间最小，可读性最好                      │  │
│  │ 缺点: 只能存储字符串，对象需手动序列化为JSON字符串         │  │
│  │ 适用: Token、验证码、计数器等简单场景                      │  │
│  └────────────────────────────────────────────────────────┘  │
│                                                              │
│  Protobuf/Kryo (高性能场景)                                   │
│  ┌────────────────────────────────────────────────────────┐  │
│  │ 优点: 极致性能，占用空间最小                              │  │
│  │ 缺点: 需要定义Schema，调试困难，跨语言实现复杂             │  │
│  └────────────────────────────────────────────────────────┘  │
└──────────────────────────────────────────────────────────────┘
```

### 面试追问

1. **`GenericJackson2JsonRedisSerializer`和`Jackson2JsonRedisSerializer`的区别？** `GenericJackson2JsonRedisSerializer`会在序列化结果中自动添加`@class`字段存储类型信息，反序列化时自动恢复类型。`Jackson2JsonRedisSerializer`需要指定目标类型，适合已知类型的场景。
2. **`activateDefaultTyping`的作用？** 启用默认类型信息，序列化时在JSON中写入类的全限定名，以便反序列化时能正确恢复对象类型。但存在安全风险（反序列化攻击），需要配合`LaissezFaireSubTypeValidator`做白名单校验。
3. **为什么`StringRedisTemplate`不需要配置序列化？** 因为`StringRedisTemplate`的key和value都固定使用`StringRedisSerializer`，构造方法中已经写死了，适合所有简单KV场景。

---

## 题目八: 分布式锁的Redlock方案

### 面试官追问

> 项目中的分布式锁在Redis主从切换时会有问题吗？怎么解决？你了解Redlock算法吗？

### 期望回答

**问题分析:**
```
Redis主从架构下的分布式锁问题:

             ┌─────────────┐
             │   Client A  │
             └──────┬──────┘
                    │ SET lock value NX EX 10
                    ▼
             ┌─────────────┐
             │   Master    │  ← 加锁成功，但未同步到Slave
             └──────┬──────┘
                    │ Master宕机
                    ▼
             ┌─────────────┐
             │   Slave     │  ← 晋升为Master，没有锁信息
             └──────┬──────┘
                    │
             ┌─────────────┐
             │   Client B  │  ← 也能获取到同一把锁
             └─────────────┘

问题: 两个客户端同时持有同一把锁，锁的互斥性失效
```

### Redlock算法原理

```
┌──────────────────────────────────────────────────────────────┐
│                   Redlock (Redisson实现)                       │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  前提: 需要N个独立的Redis节点（通常N=5，奇数个）               │
│                                                              │
│  加锁流程:                                                    │
│                                                              │
│  1. 获取当前时间戳 T1                                         │
│                                                              │
│  2. 依次向N个Redis节点执行SET操作（相同key、相同value）         │
│     - 设置超时时间（如10ms），避免长时间等待                      │
│                                                              │
│  3. 计算获取锁的总耗时: elapsed = now - T1                    │
│                                                              │
│  4. 判断是否成功获取锁:                                       │
│     - 成功获取锁的节点数 >= N/2 + 1（即过半，至少3个）          │
│     - 且 elapsed < 锁的有效期                                  │
│                                                              │
│  5. 获取锁成功: 锁的有效期 = 原有效期 - elapsed                │
│                                                              │
│  6. 获取锁失败: 向所有节点发送解锁请求（释放已获取的锁）         │
│                                                              │
│  解锁流程:                                                    │
│  依次向所有节点发送解锁Lua脚本（和普通分布式锁一样）             │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### Redisson的看门狗机制

```java
// Redisson配置
@Bean
public RedissonClient redissonClient() {
    Config config = new Config();
    config.useSingleServer()
        .setAddress("redis://localhost:6379");
    // 看门狗默认配置
    config.setLockWatchdogTimeout(30 * 1000); // 默认30秒
    return Redisson.create(config);
}

// 使用Redisson分布式锁
public void doSeckill(Long productId, Long userId) {
    RLock lock = redissonClient.getLock("lock:seckill:" + productId);
    try {
        // 尝试获取锁，等待3秒，持有锁后每10秒自动续期
        boolean locked = lock.tryLock(3, 10, TimeUnit.SECONDS);
        if (locked) {
            // 业务处理...
        }
    } finally {
        if (lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }
}
```

```

看门狗工作原理:
┌──────────────────────────────────────────────────────────────┐
│                                                              │
│  获取锁成功 ───→ 锁默认30秒过期                               │
│                      │                                       │
│                      10秒后（锁有效期的1/3）                    │
│                      ▼                                       │
│                  看门狗检查业务是否还在执行                     │
│                      │                                       │
│                      ├── 业务还在执行 → 续期30秒               │
│                      │              （每10秒检查一次）         │
│                      │                                       │
│                      └── 业务执行完毕 → 释放锁，停止续期        │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### 面试追问

1. **Redlock的争议？** Martin Kleppmann（《数据密集型应用系统设计》作者）认为Redlock存在时钟漂移问题，且依赖同步时钟。Redis作者antirez进行了反驳，认为在合理配置下工程上可行。实际项目中，大多数场景使用普通分布式锁 + 看门狗已经足够。
2. **项目中为什么没用Redlock？** 项目中的缓存击穿防护场景对锁的可靠性要求不高，即使锁偶尔丢失，也只是多个线程同时查DB，不会造成数据不一致。秒杀场景使用了Lua脚本原子操作 + Redis单节点锁，配合异步下单流程，已经满足业务需求。
3. **Redlock的性能问题？** 需要与N个Redis节点通信，加锁延迟较高。适用于对锁可靠性要求极高、并发量相对较低的场景。

---

## 题目九: Token管理的Redis方案

### 面试官追问

> 项目中的用户登录Token是怎么用Redis管理的？单点登录怎么实现的？如果用户被踢出，前端怎么感知？

### 期望回答

**项目实践:**
```java
// 源码: LoginStateServiceImpl.java
// Redis Key设计
private static final String TOKEN_KEY_PREFIX = "auth:token:";           // token:{userId}
private static final String LOGIN_INFO_KEY_PREFIX = "auth:login:info:"; // auth:login:info:{userId}
private static final String LOGIN_HISTORY_KEY_PREFIX = "auth:login:history:"; // auth:login:history:{userId}
private static final String USER_TOKEN_MAPPING_PREFIX = "auth:user:token:"; // auth:user:token:{userId}

// 登录流程
public UserLoginInfo login(Long userId, String loginIp, String device) {
    // 1. 生成新Token
    String newToken = tokenGenerator.generateToken(userId);
    
    // 2. 检查是否已有登录（单点登录限制）
    String oldToken = getUserToken(userId);
    if (oldToken != null) {
        evictLogin(userId, oldToken, "被新登录踢出");  // 踢出旧登录
    }
    
    // 3. 存储Token和登录信息
    saveToken(userId, newToken, expireTime);           // String: token:{userId}
    saveLoginInfo(userId, newToken, ...);              // Hash: auth:login:info:{userId}
    saveUserTokenMapping(userId, newToken);            // String: auth:user:token:{userId}
    
    // 4. 记录登录历史
    recordLoginHistory(userId, ...);                   // List: auth:login:history:{userId}
    
    // 5. 异常登录检测
    boolean isAbnormal = detectAbnormalLogin(userId, loginIp, location);
    if (isAbnormal) {
        // 异地登录预警
        loginInfo.setAbnormalType("异地登录");
    }
    
    return loginInfo;
}
```

### Token管理架构

```
┌──────────────────────────────────────────────────────────────┐
│                    Token管理Redis架构                           │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  Key设计:                                                    │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ auth:token:{tokenValue}        → String:  userId    │   │
│  │ auth:user:token:{userId}       → String:  token     │   │
│  │ auth:login:info:{userId}       → Hash:   登录详情    │   │
│  │ auth:login:history:{userId}    → List:   登录历史    │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  登录流程:                                                    │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 1. 用户提交账号密码 → 验证通过                        │   │
│  │ 2. 生成新Token (MD5(userId + timestamp + salt))      │   │
│  │ 3. 检查auth:user:token:{userId} 是否存在              │   │
│  │ 4. 存在 → 删除旧Token，踢出旧登录                      │   │
│  │ 5. 存储新Token和登录信息，设置7天过期                   │   │
│  │ 6. 返回Token给客户端                                 │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  Token验证流程:                                               │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 1. 客户端携带Token请求接口                            │   │
│  │ 2. 从请求头获取Token，解析userId                      │   │
│  │ 3. 查询auth:token:{tokenValue} 是否存在               │   │
│  │ 4. 存在 → 验证通过，刷新过期时间                       │   │
│  │ 5. 不存在 → 返回401，前端跳转登录页                    │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  踢出登录流程:                                                │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 1. 删除auth:token:{oldToken}                         │   │
│  │ 2. 删除auth:login:info:{userId}                      │   │
│  │ 3. 删除auth:user:token:{userId}                      │   │
│  │ 4. 下次旧Token请求 → 验证失败 → 前端跳转登录页         │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### 单点登录实现

```
┌──────────────────────────────────────────────────────────────┐
│                    单点登录(SSO)实现逻辑                        │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  用户A已经在手机端登录:                                         │
│  auth:user:token:1001 → "token_mobile_xxx"                    │
│                                                              │
│  用户A在电脑端登录:                                            │
│  ┌────────────────────────────────────────────────────────┐  │
│  │ 1. 查询auth:user:token:1001                            │  │
│  │    → 返回 "token_mobile_xxx"                           │  │
│  │ 2. 删除auth:token:token_mobile_xxx (手机Token失效)     │  │
│  │ 3. 生成新Token: "token_pc_xxx"                         │  │
│  │ 4. 更新auth:user:token:1001 → "token_pc_xxx"           │  │
│  │ 5. 手机端下次请求 → Token验证失败 → 401 → 跳转登录页   │  │
│  └────────────────────────────────────────────────────────┘  │
│                                                              │
│  前端感知方案:                                                │
│  1. 全局HTTP拦截器捕获401响应                                  │
│  2. 清除本地Token存储                                         │
│  3. 弹出提示"您的账号在其他设备登录"                             │
│  4. 跳转到登录页                                              │
└──────────────────────────────────────────────────────────────┘
```

### 面试追问

1. **为什么不用Spring Session？** 项目需要精细控制单点登录（踢出旧登录）、异常登录检测等业务逻辑，Spring Session无法满足这些定制化需求。
2. **Token为什么要用MD5加密？** 防止Token泄露后直接使用。虽然MD5不算安全，但配合随机盐值（UUID），碰撞概率极低。生产环境建议使用JWT。
3. **登录历史为什么用List不用ZSet？** 登录历史按时间顺序展示，List天然支持按插入顺序排列。List的`LTRIM`可以方便地限制列表长度（只保留最近10条）。

---

# 高级篇

## 题目十: 缓存一致性设计

### 面试官追问

> 缓存和数据库的数据一致性怎么保证？先更新DB还是先删除缓存？如果并发读写导致数据不一致怎么办？

### 期望回答

**项目实践:**
```java
// 源码: ProductCacheServiceImpl.java
// 采用Cache-Aside模式：先更新DB，再删除缓存
@Override
@CacheEvict(value = "product", key = "#product.id")
public boolean updateProduct(Product product) {
    log.info("更新商品: {}", product.getId());
    int rows = productMapper.updateById(product);  // 先更新DB
    return rows > 0;  // 缓存由@CacheEvict切面删除
}
```

### Cache-Aside模式详解

```
┌──────────────────────────────────────────────────────────────┐
│               Cache-Aside Pattern (旁路缓存)                    │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  读流程:                                                      │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 1. 先查缓存                                          │   │
│  │ 2. 命中 → 直接返回                                    │   │
│  │ 3. 未命中 → 查DB，写入缓存，返回数据                    │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  写流程:                                                      │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 1. 先更新DB                                          │   │
│  │ 2. 再删除缓存                                        │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  为什么删除而不是更新缓存?                                      │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 1. 更新缓存需要两次序列化，开销大                       │   │
│  │ 2. 并发写可能导致脏数据（写写冲突）                     │   │
│  │  - 线程A写DB=100，线程B写DB=200                       │   │
│  │  - 线程A写缓存=100，线程B写缓存=200 ← 缓存最终值200     │   │
│  │  - DB最终值=100（线程A后执行？）← 不一致！              │   │
│  │ 3. 懒加载更符合实际访问模式（非热点数据不必加载）          │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### 延时双删策略

```
┌──────────────────────────────────────────────────────────────┐
│                  延时双删 (Double Delete)                       │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  问题场景:                                                    │
│  时序:                                                       │
│  1. 缓存失效                                                 │
│  2. 线程A更新DB → 数据变成100                                 │
│  3. 线程B查DB(读到了旧数据?) → 写入缓存(旧数据)                │
│  4. 线程A删除缓存 ← 但线程B已经写入了脏数据                     │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 结果: 缓存中是旧数据，DB中是新数据，数据不一致！          │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  解决方案: 延时双删                                            │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 1. 更新DB                                             │   │
│  │ 2. 删除缓存                                           │   │
│  │ 3. 延时500ms（确保线程B的写入已完成）                    │   │
│  │ 4. 再次删除缓存（删除线程B写入的脏数据）                  │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  Java实现:                                                   │
│  public void updateWithDoubleDelete(Product product) {        │
│      productMapper.updateById(product);      // 1. 更新DB    │
│      redisTemplate.delete(cacheKey);         // 2. 删除缓存  │
│      // 延时500ms                                            │
│      executorService.schedule(() -> {                        │
│          redisTemplate.delete(cacheKey);     // 3. 再次删除  │
│      }, 500, TimeUnit.MILLISECONDS);                         │
│  }                                                           │
└──────────────────────────────────────────────────────────────┘
```

### Canal + Binlog方案

```
┌──────────────────────────────────────────────────────────────┐
│              订阅Binlog实现最终一致性                            │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  架构:                                                       │
│  ┌──────────┐    ┌──────────┐    ┌──────────┐    ┌──────────┐│
│  │ MySQL    │───→│ Binlog   │───→│ Canal    │───→│ 删除缓存 ││
│  │          │    │          │    │ (伪装Slave)│   │          ││
│  └──────────┘    └──────────┘    └──────────┘    └──────────┘│
│                                                              │
│  优点:                                                       │
│  - 业务代码与缓存解耦                                         │
│  - 无需在业务代码中考虑缓存删除逻辑                             │
│  - 保证最终一致性                                             │
│                                                              │
│  缺点:                                                       │
│  - 引入Canal组件，增加运维复杂度                              │
│  - 有延迟（Binlog同步延迟）                                   │
│  - 需要处理Binlog重复消费问题                                 │
└──────────────────────────────────────────────────────────────┘
```

### 面试追问

1. **先删缓存再更新DB会有什么问题？** 线程A删除缓存 → 线程B查缓存未命中 → 线程B查DB(旧数据) → 线程B写缓存(旧数据) → 线程A更新DB。结果：缓存中是旧数据，DB中是新数据。所以推荐先更新DB再删缓存。
2. **项目中为什么没有用延时双删？** 商品缓存场景对一致性要求是最终一致性，Cache-Aside模式已经满足。而且在商品更新频率低、查询频率高的场景下，脏数据的概率很小。
3. **强一致性场景怎么保证？** 使用分布式锁，在更新时加锁，确保同一时间只有一个线程操作。或者使用Redis事务（WATCH/MULTI/EXEC）实现乐观锁。

---

## 题目十一: 性能优化方法论

### 面试官追问

> 你们的商品查询接口性能怎么样？做过哪些优化？Redis Pipeline用过吗？性能提升多少？

### 期望回答

**项目实践:**
```java
// 源码: ProductCacheServiceImpl.java
// 使用Pipeline批量查询，减少网络往返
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
```

### 性能优化方法论

```
┌──────────────────────────────────────────────────────────────┐
│                   Redis性能优化方法论                           │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  1. 网络优化                                                 │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ Pipeline批量操作:                                      │   │
│  │ 普通模式: 请求1 → 响应1 → 请求2 → 响应2 → ...         │   │
│  │  Pipeline: 请求1 → 请求2 → ... → 响应1 → 响应2 → ...  │   │
│  │ 性能提升: 减少N-1次网络往返 (RTT)                     │   │
│  │ 适用场景: 批量查询、批量写入                          │   │
│  │ 注意: Pipeline不是原子操作，中间可能穿插其他命令        │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  2. 数据结构优化                                             │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ - 使用Hash替代多个String键（减少key数量，节省内存）     │   │
│  │ - 使用Bitmap替代Set存储签到（节省99.6%内存）           │   │
│  │ - 使用HyperLogLog替代Set统计UV（12KB vs 3.2GB）       │   │
│  │ - 使用ZSet替代List+排序（O(logN) vs O(N)）            │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  3. 缓存优化                                                 │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ - 合理设置过期时间（避免缓存雪崩）                      │   │
│  │ - 缓存预热（启动时加载热点数据）                        │   │
│  │ - 缓存空值（防止缓存穿透）                              │   │
│  │ - 多级缓存（本地缓存+Redis）                           │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  4. 连接池优化                                               │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ spring.data.redis.lettuce.pool:                       │   │
│  │   max-active: 20     # 最大连接数                      │   │
│  │   max-idle: 10       # 最大空闲连接                    │   │
│  │   min-idle: 5        # 最小空闲连接                    │   │
│  │   max-wait: 3000ms   # 获取连接超时                    │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  5. 命令优化                                                 │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ - 使用批量命令替代循环单条命令 (mget/mset/pipe)        │   │
│  │ - 使用Lua脚本减少网络往返                             │   │
│  │ - 使用SCAN替代KEYS（KEYS会阻塞Redis）                  │   │
│  │ - 避免大key（单个value超过10MB），拆分存储              │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### Pipeline性能对比

```
┌──────────────────────────────────────────────────────────────┐
│               Pipeline vs 普通模式性能对比                      │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  测试场景: 批量查询100个商品                                   │
│                                                              │
│  普通模式:                                                    │
│  总耗时 = 100 × (网络RTT + Redis处理时间)                       │
│         = 100 × (1ms + 0.1ms)                                │
│         = 110ms                                               │
│                                                              │
│  Pipeline模式:                                                │
│  总耗时 = 1 × 网络RTT + 100 × Redis处理时间                     │
│         = 1ms + 10ms                                         │
│         = 11ms                                                │
│                                                              │
│  性能提升: 约10倍                                              │
│                                                              │
│  注意: Pipeline不是原子操作，但可以通过以下方式保证原子性：       │
│  - 使用Lua脚本（原子批量执行）                                 │
│  - 使用Redis事务（MULTI/EXEC，但性能不如Pipeline）             │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### 面试追问

1. **Pipeline和事务有什么区别？** Pipeline侧重减少网络往返，不保证原子性。事务（MULTI/EXEC）保证原子性但不减少网络往返（事务中命令是延迟执行的）。Lua脚本兼具两者优势：原子性 + 减少网络往返。
2. **项目中Pipeline为什么必须返回null？** `executePipelined`的`SessionCallback`中，所有命令不会立即返回结果，而是放入Pipeline队列。`executePipelined`方法会收集所有命令的返回结果并返回List。如果回调返回非null值，会导致Pipeline执行结果混乱。
3. **大key问题怎么处理？** 单个Redis key的value超过10MB即为大key。问题：网络传输慢、阻塞其他命令、内存不均。解决：拆分存储（如Hash分片）、压缩存储、设置maxmemory-policy。

---

## 题目十二: 索引优化与EXPLAIN

### 面试官追问

> 你们项目中的索引怎么设计的？EXPLAIN怎么用？遇到过索引失效的情况吗？

### 期望回答

**项目实践:**
```sql
-- 源码: EXPLAIN执行计划详解.sql
-- 联合索引设计
CREATE INDEX idx_brand_category ON sku_info_test(brand_id, category_id);

-- 使用联合索引第一列（有效）
EXPLAIN SELECT * FROM sku_info_test WHERE brand_id = 1;
-- type: ref, key: idx_brand_category, rows: 3

-- 使用联合索引两列（有效）
EXPLAIN SELECT * FROM sku_info_test WHERE brand_id = 1 AND category_id = 1;
-- type: ref, key: idx_brand_category, key_len: 18, rows: 2

-- 跳过第一列，只使用第二列（索引失效）
EXPLAIN SELECT * FROM sku_info_test WHERE category_id = 1;
-- type: ALL, 违反最左前缀法则，全表扫描
```

### EXPLAIN执行计划详解

```
┌──────────────────────────────────────────────────────────────┐
│                  EXPLAIN输出列详解                              │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  type (访问类型，从好到差排序):                                 │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ system  → 表只有一行（系统表）                         │   │
│  │ const   → 主键或唯一索引查询（一次定位）                │   │
│  │ eq_ref  → 唯一索引扫描（JOIN时使用）                   │   │
│  │ ref     → 非唯一索引扫描（匹配多行）                    │   │
│  │ range   → 索引范围扫描（BETWEEN、>、<、IN）            │   │
│  │ index   → 全索引扫描（遍历索引树）                     │   │
│  │ ALL     → 全表扫描（最差，需优化）                      │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  Extra (额外信息):                                            │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ Using index      → 覆盖索引，无需回表（好）             │   │
│  │ Using index condition → 索引条件下推（ICP，好）         │   │
│  │ Using where      → 使用WHERE条件过滤                    │   │
│  │ Using temporary  → 使用临时表（差，需优化）              │   │
│  │ Using filesort   → 额外排序操作（差，需优化）            │   │
│  │ Using join buffer→ 使用连接缓冲区（差，需优化）          │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### 索引失效场景

```
┌──────────────────────────────────────────────────────────────┐
│                  常见索引失效场景                               │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  1. 违反最左前缀法则                                          │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 联合索引 (a, b, c)                                   │   │
│  │ WHERE a=1 AND c=3  → 只用到a列索引                    │   │
│  │ WHERE b=2 AND c=3  → 索引失效，全表扫描                │   │
│  │ WHERE a=1 AND b=2 AND c=3 → 全用到                    │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  2. 对索引列进行运算                                          │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ WHERE price + 100 > 3000  → 索引失效                  │   │
│  │ WHERE price > 2900       → 索引有效（range）           │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  3. 前缀模糊查询                                              │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ WHERE name LIKE '%Pro'  → 索引失效 (前模糊)           │   │
│  │ WHERE name LIKE 'Pro%'  → 索引有效 (range)            │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  4. 字符串不加引号                                            │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ WHERE brand_name = 123      → 索引失效（隐式类型转换） │   │
│  │ WHERE brand_name = '123'    → 索引有效                │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  5. OR条件一边无索引                                          │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ WHERE brand_name='Apple' OR sku_attribute='黑色'     │   │
│  │ 如果sku_attribute无索引，brand_name索引也会失效        │   │
│  │ 解决: 使用UNION替代OR，或为所有列创建索引              │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  6. 不等于条件                                               │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ WHERE status != 0   → 索引失效                        │   │
│  │ WHERE status = 1    → 索引有效                        │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### 面试追问

1. **项目中商品查询的索引怎么设计的？** SKU表的`status`、`category_id`、`brand_id`、`price`字段建了联合索引。查询条件组合为：`status=0 AND category_id IN (...) AND price BETWEEN ...`，因此索引设计为`(status, category_id, price)`，满足最左前缀法则。
2. **`key_len`怎么计算？** `key_len`表示索引使用的字节数，值越大说明使用的索引列越多。例如`int`类型4字节，`varchar(100)`字符集utf8mb4为`100*4+2=402`字节（+2为变长字段长度标识）。
3. **覆盖索引是什么？** 查询的字段全部在索引中，无需回表查询。`Extra`列显示`Using index`。例如索引`(brand_id, category_id)`，查询`SELECT brand_id, category_id FROM ... WHERE brand_id=1`，直接从索引树获取数据，无需回表。

---

## 题目十三: N+1问题解决方案

### 面试官追问

> 项目中的商品分类查询存在N+1问题吗？你是怎么发现的？怎么解决的？

### 期望回答

**问题分析:**
```java
// 源码: ProductServiceImplOptimized.java
// 原代码: 存在N+1问题
// 根据一级分类递归获取所有三级分类ID
private List<Long> getThirdIdsByFirstId(Integer firstCatId) {
    // 1. 查询一级分类下的所有二级分类 (1次查询)
    List<CategoryDTO> secondCategories = categoryService.listChildren(firstCatId);
    
    // 2. 对每个二级分类，查询其下的三级分类 (N次查询)
    List<Long> thirdIds = new ArrayList<>();
    for (CategoryDTO second : secondCategories) {
        List<CategoryDTO> thirdCategories = categoryService.listChildren(second.getId());
        for (CategoryDTO third : thirdCategories) {
            thirdIds.add(third.getId().longValue());
        }
    }
    // 问题: 如果一级分类下有10个二级分类，共执行1+10=11次查询
    return thirdIds;
}
```

### N+1问题详解

```
┌──────────────────────────────────────────────────────────────┐
│                    N+1查询问题详解                              │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  问题定义:                                                    │
│  执行1次查询获取N条记录，然后对每条记录再执行1次查询              │
│  总查询次数 = 1 + N                                           │
│                                                              │
│  商品分类场景:                                                │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 一级分类: 手机通讯 (id=1)                             │   │
│  │    ├── 二级分类: 手机 (id=11)  → 查三级分类 (1次)     │   │
│  │    ├── 二级分类: 手机配件 (id=12) → 查三级分类 (1次)  │   │
│  │    └── 二级分类: 手机维修 (id=13) → 查三级分类 (1次)  │   │
│  │                                                        │   │
│  │ 原方案: 1次(查一级) + 3次(查二级) = 4次查询              │   │
│  │ 优化后: 1次(查一级) + 1次(批量查二级) = 2次查询          │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  常见的N+1场景:                                               │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 1. 分类层级查询：一级→二级→三级                        │   │
│  │ 2. 订单+商品：查订单列表，再查每个订单的商品             │   │
│  │ 3. 用户+文章：查用户列表，再查每个用户的文章             │   │
│  │ 4. 商品+评论：查商品列表，再查每个商品的评论             │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### 优化方案

```java
// 源码: ProductServiceImplOptimized.java (优化版)
// 优化方案1: 批量查询，解决N+1问题
private List<Long> getThirdIdsByFirstIdOptimized(Integer firstCatId) {
    if (firstCatId == null) return EMPTY_LONG_LIST;
    
    // 1. 获取一级分类下的所有二级分类 (1次查询)
    List<CategoryDTO> secondCategories = categoryService.listChildren(firstCatId);
    if (secondCategories == null || secondCategories.isEmpty()) return EMPTY_LONG_LIST;
    
    // 2. 提取二级分类ID
    List<Integer> secondIds = secondCategories.stream()
        .map(CategoryDTO::getId)
        .collect(Collectors.toList());
    
    // 【关键优化】批量查询所有二级分类下的三级分类
    // 原代码: 每个二级分类都调用一次listChildren，产生N+1查询
    // 优化后: 一次查询所有二级分类的子分类
    // 假设categoryService提供批量查询方法
    List<CategoryDTO> allThirdCategories = categoryService.listChildrenBatch(secondIds);
    
    return allThirdCategories.stream()
        .map(CategoryDTO::getId)
        .map(Integer::longValue)
        .collect(Collectors.toList());
}
```

```
┌──────────────────────────────────────────────────────────────┐
│                   N+1问题解决方案汇总                           │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  方案1: 批量查询 (项目中使用的方案)                             │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 原理: 一次性查询所有需要的数据，替代循环单条查询         │   │
│  │ 适用: 数据量不大，且有关联关系的数据                    │   │
│  │ 性能: 从N+1次查询降到2次查询                            │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  方案2: 延迟加载 (懒加载)                                     │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 原理: 只有真正使用时才加载关联数据                      │   │
│  │ 适用: 关联数据不一定被使用的场景                        │   │
│  │ 实现: mybatis-plus的延迟加载 / JPA的@OneToMany(lazy)   │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  方案3: 缓存优化                                              │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 原理: 缓存分类层级数据，避免重复查询                    │   │
│  │ 适用: 分类数据变化频率低，适合缓存                     │   │
│  │ 实现: 使用Redis缓存分类层级关系                        │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  方案4: 数据冗余                                              │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 原理: 在SKU表中冗余存储分类路径，避免JOIN查询          │   │
│  │ 适用: 查询频繁但分类层级固定的场景                      │   │
│  │ 实现: SKU表增加category_path字段，存储完整路径          │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### 面试追问

1. **如何发现N+1问题？** 开启MyBatis的SQL日志（`mybatis.configuration.log-impl=org.apache.ibatis.logging.stdout.StdOutImpl`），观察控制台输出的SQL数量。如果循环中有大量重复SQL，就是N+1问题。
2. **MyBatis-Plus的`listChildrenBatch`怎么实现？** 使用`IN`查询替代循环单条查询：`SELECT * FROM category WHERE parent_id IN (11, 12, 13)`。如果数据量大，需要分批查询（如每次500个ID）。
3. **如果分类层级很深（如4级、5级），怎么优化？** 使用闭包表（Closure Table）或物化路径（Materialized Path）方案，一次查询即可获取所有层级数据。或者使用Redis缓存分类树，避免频繁查库。

---

## 题目十四: 热点缓存架构设计

### 面试官追问

> 如果某个商品突然成为爆款（如秒杀商品），大量请求同时访问这个key，怎么设计架构？缓存击穿怎么防？

### 期望回答

**项目实践:**
```java
// 源码: ProductCacheServiceImpl.java
// 热点商品缓存：分布式锁 + 随机过期时间 + 缓存预热
@Override
public Product getProductByIdManual(Long id) {
    String cacheKey = CACHE_KEY_PREFIX + id;
    // 1. 查缓存
    Object cachedValue = redisTemplate.opsForValue().get(cacheKey);
    if (cachedValue != null) return (Product) cachedValue;
    
    // 2. 分布式锁，防止缓存击穿
    String lockKey = LOCK_KEY_PREFIX + id;
    Boolean locked = redisTemplate.opsForValue()
        .setIfAbsent(lockKey, "1", LOCK_EXPIRE_TIME, TimeUnit.SECONDS);
    
    if (Boolean.TRUE.equals(locked)) {
        // 3. 查DB
        Product product = productMapper.selectById(id);
        if (product != null) {
            // 4. 随机过期时间，防止缓存雪崩
            long expireTime = 1800 + (long)(Math.random() * 300);
            redisTemplate.opsForValue().set(cacheKey, product, expireTime, TimeUnit.SECONDS);
        }
        redisTemplate.delete(lockKey);
        return product;
    } else {
        // 5. 等待重试
        Thread.sleep(50);
        return getProductByIdManual(id);
    }
}
```

### 热点缓存架构设计

```
┌──────────────────────────────────────────────────────────────┐
│                   热点缓存架构设计                               │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  整体架构:                                                    │
│  ┌──────────────────────────────────────────────────────┐   │
│  │                    客户端请求                          │   │
│  │                        │                              │   │
│  │                        ▼                              │   │
│  │  ┌────────────────────────────────────────────┐     │   │
│  │  │  L1: 本地缓存 (Caffeine)                    │     │   │
│  │  │  ├── 热点数据预加载到本地                    │     │   │
│  │  │  ├── 过期时间短 (如5分钟)                   │     │   │
│  │  │  └── 极致性能，无网络开销                    │     │   │
│  │  └──────────────────┬─────────────────────────┘     │   │
│  │                     │ 未命中                         │   │
│  │                     ▼                                │   │
│  │  ┌────────────────────────────────────────────┐     │   │
│  │  │  L2: Redis分布式缓存                        │     │   │
│  │  │  ├── 集群共享                               │     │   │
│  │  │  ├── 过期时间长 (如30分钟)                  │     │   │
│  │  │  └── 分布式锁防击穿                         │     │   │
│  │  └──────────────────┬─────────────────────────┘     │   │
│  │                     │ 未命中                         │   │
│  │                     ▼                                │   │
│  │  ┌────────────────────────────────────────────┐     │   │
│  │  │  L3: 数据库                                │     │   │
│  │  │  ├── 读写分离                              │     │   │
│  │  │  ├── 分库分表                              │     │   │
│  │  │  └── 限流保护                              │     │   │
│  │  └────────────────────────────────────────────┘     │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  热点数据识别:                                                │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 1. 静态配置: 运营配置的爆款商品                        │   │
│  │ 2. 动态识别: 统计QPS，超过阈值自动标记为热点            │   │
│  │ 3. 预热机制: 应用启动时加载热点数据到缓存              │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### 热点Key解决方案

```
┌──────────────────────────────────────────────────────────────┐
│                   热点Key解决方案                               │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  问题: 单个Redis节点承受高并发读写，导致CPU/网络瓶颈            │
│                                                              │
│  方案1: 本地缓存 + Redis (多级缓存，推荐)                      │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 热点数据缓存在本地内存，减少Redis压力                    │   │
│  │ 本地缓存使用Caffeine/Guava Cache                      │   │
│  │ 一致性: 通过Redis Pub/Sub通知本地缓存失效               │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  方案2: 热点Key拆分                                          │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 将单个热点key拆分为多个key，分散到不同Redis节点          │   │
│  │ 例: product:hot:1 → product:hot:1:0, hot:1:1, ...   │   │
│  │ 客户端随机访问其中一个                                   │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  方案3: 读写分离                                              │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 主节点负责写，从节点负责读                               │   │
│  │ 适合读多写少的场景                                       │   │
│  │ 注意: 主从延迟可能导致读到旧数据                         │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  方案4: 限流降级                                              │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 对热点接口设置限流，超过阈值返回默认值或降级页面          │   │
│  │ 使用Redis滑动窗口或令牌桶限流                           │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### 面试追问

1. **本地缓存和Redis缓存的一致性怎么保证？** 使用Redis Pub/Sub广播缓存失效通知，所有应用实例收到通知后清空本地缓存。或者设置较短的本地缓存过期时间（如5分钟），允许短暂的不一致。
2. **热点key的动态识别怎么实现？** 在Redis中维护一个计数器，每个key被访问时原子递增，统计间隔时间内的访问次数。超过阈值（如1000次/秒）自动标记为热点key，触发本地缓存加载。
3. **缓存预热怎么做？** 项目中的`warmUpCache()`方法：查询热门商品ID列表(TOP 100) → 批量加载到缓存。可以结合`@PostConstruct`在应用启动时执行，也可以使用定时任务定期刷新。

---

## 题目十五: 多级缓存架构

### 面试官追问

> 如果Redis宕机了，你们的系统还能用吗？多级缓存是怎么设计的？本地缓存用了什么技术？

### 期望回答

**项目实践:**
```java
// 源码: Spring-Boot-Redis实战全指南.md
// 多级缓存实现: L1本地缓存(Caffeine) + L2分布式缓存(Redis)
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
    
    // 多级缓存查询
    @SuppressWarnings("unchecked")
    public <T> T get(String key, Function<String, T> dbLoader) {
        // 1. 查询L1本地缓存
        Object l1Value = localCache.getIfPresent(key);
        if (l1Value != null) {
            return (T) l1Value;  // L1命中，直接返回
        }
        
        // 2. 查询L2 Redis缓存
        Object l2Value = redisTemplate.opsForValue().get(key);
        if (l2Value != null) {
            localCache.put(key, l2Value);  // 回填L1
            return (T) l2Value;
        }
        
        // 3. 查询数据库
        T dbValue = dbLoader.apply(key);
        if (dbValue != null) {
            redisTemplate.opsForValue().set(key, dbValue, 30, TimeUnit.MINUTES);  // 回填L2
            localCache.put(key, dbValue);  // 回填L1
        }
        return dbValue;
    }
    
    // 多级缓存删除
    public void evict(String key) {
        redisTemplate.delete(key);  // 先删除L2
        localCache.invalidate(key); // 再删除L1
    }
}
```

### 多级缓存架构

```
┌──────────────────────────────────────────────────────────────┐
│                    多级缓存架构详解                              │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  ┌──────────────────────────────────────────────────────┐   │
│  │  L1: 本地缓存 (Caffeine/Guava Cache)                  │   │
│  ├──────────────────────────────────────────────────────┤   │
│  │  特点:                                                │   │
│  │  - 位于应用进程内，无网络开销                           │   │
│  │  - 响应时间: 微秒级 (<1ms)                             │   │
│  │  - 容量: 小 (1000个对象)                              │   │
│  │  - 生命周期: 随应用实例                               │   │
│  │  - 一致性: 各实例独立，需手动同步                       │   │
│  │                                                       │   │
│  │  优势:                                                 │   │
│  │  - Redis宕机时仍可提供服务                              │   │
│  │  - 极高并发场景下减轻Redis压力                          │   │
│  │  - 适合热点数据                                        │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  ┌──────────────────────────────────────────────────────┐   │
│  │  L2: 分布式缓存 (Redis)                                │   │
│  ├──────────────────────────────────────────────────────┤   │
│  │  特点:                                                │   │
│  │  - 所有应用实例共享                                    │   │
│  │  - 响应时间: 毫秒级 (1-5ms)                            │   │
│  │  - 容量: 大 (GB级别)                                  │   │
│  │  - 生命周期: 独立于应用                                │   │
│  │  - 集群部署，高可用                                    │   │
│  │                                                       │   │
│  │ 优势:                                                 │   │
│  │  - 数据共享，所有实例访问同一份数据                      │   │
│  │  - 持久化，重启不丢失                                  │   │
│  │  - 支持多种数据结构                                     │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  ┌──────────────────────────────────────────────────────┐   │
│  │  L3: 数据库 (MySQL)                                   │   │
│  ├──────────────────────────────────────────────────────┤   │
│  │  特点:                                                │   │
│  │  - 数据最终一致性保证                                   │   │
│  │  - 响应时间: 10-50ms                                  │   │
│  │  - 容量: 海量                                         │   │
│  │  - 持久化，事务支持                                    │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### Caffeine本地缓存配置

```java
// Caffeine详细配置
Cache<String, Object> cache = Caffeine.newBuilder()
    .maximumSize(10_000)                 // 最大缓存条目数
    .expireAfterWrite(5, TimeUnit.MINUTES) // 写入后过期
    .expireAfterAccess(3, TimeUnit.MINUTES) // 访问后过期
    .refreshAfterWrite(1, TimeUnit.MINUTES) // 写入1分钟后自动刷新
    .recordStats()                        // 开启统计
    .build(key -> loadFromDb(key));       // 自动加载函数
```

### 多级缓存一致性保证

```
┌──────────────────────────────────────────────────────────────┐
│                  多级缓存一致性策略                              │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  策略1: 主动失效 (Redis Pub/Sub)                              │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 流程:                                                │   │
│  │ 1. 服务A更新数据                                      │   │
│  │ 2. 删除Redis缓存                                      │   │
│  │ 3. 发布"cache:evict:product:1"消息到Redis Channel     │   │
│  │ 4. 服务B、C收到消息，删除本地缓存                       │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  策略2: 短过期时间 (推荐，项目使用)                            │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ L1: 5分钟过期                                         │   │
│  │ L2: 30分钟过期                                        │   │
│  │ 允许短暂的不一致（最多5分钟）                            │   │
│  │ 适用于对一致性要求不高的场景（如商品列表）                │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
│  策略3: 强一致性 (分布式锁)                                   │
│  ┌──────────────────────────────────────────────────────┐   │
│  │ 更新时加分布式锁，同步更新所有缓存层                    │   │
│  │ 性能开销大，只适用于对一致性要求极高的场景               │   │
│  └──────────────────────────────────────────────────────┘   │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### 面试追问

1. **Caffeine和Redis的缓存一致性怎么保证？** 项目中采用"短过期时间 + 被动失效"策略。L1本地缓存5分钟过期，Redis缓存30分钟过期。如果某个实例更新了数据，通过Redis Pub/Sub广播通知所有实例删除本地缓存。即使通知丢失，5分钟后L1过期自动重新加载。
2. **多级缓存怎么防止缓存雪崩？** Redis宕机时，L1本地缓存仍能提供服务（虽然命中率下降）。同时设置熔断降级机制：L1未命中且Redis不可用时，直接查DB，但限制并发数（如信号量限流），防止DB被打爆。
3. **项目中为什么要用Caffeine而不是Guava Cache？** Caffeine是Guava Cache的升级版，性能更好（使用W-TinyLFU淘汰算法，命中率更高），支持异步加载、自动刷新等高级功能，是Spring Boot 5.x默认的本地缓存实现。

---

## 总结

### Redis核心知识体系

```
┌──────────────────────────────────────────────────────────────┐
│                    Redis核心知识体系                            │
├──────────────────────────────────────────────────────────────┤
│                                                              │
│  基础篇                                                      │
│  ├── 数据结构: String/Hash/List/Set/ZSet/Bitmap/HLL/Geo     │
│  ├── RedisTemplate: opsForXxx/boundXxxOps/executePipelined  │
│  ├── 过期策略: 惰性删除/定期删除/内存淘汰                     │
│  └── 分布式锁: SETNX/Redisson/RedLock                        │
│                                                              │
│  进阶篇                                                      │
│  ├── 持久化: RDB/AOF/混合持久化                              │
│  ├── 缓存问题: 穿透/击穿/雪崩的解决方案                       │
│  ├── 序列化: String/JSON/JDK/Protobuf对比                    │
│  └── Token管理: 单点登录/登录状态/异常检测                    │
│                                                              │
│  高级篇                                                      │
│  ├── 缓存一致性: Cache-Aside/延时双删/Canal                  │
│  ├── 性能优化: Pipeline/批量操作/连接池/Lua                   │
│  ├── 索引优化: EXPLAIN/联合索引/索引失效/覆盖索引             │
│  ├── N+1问题: 批量查询/懒加载/缓存优化                       │
│  ├── 热点缓存: 多级缓存/热点拆分/本地缓存                    │
│  └── 多级缓存: Caffeine+Redis+MySQL三层架构                   │
│                                                              │
└──────────────────────────────────────────────────────────────┘
```

### 项目源码映射

| 面试题 | 核心源码文件 | 关键方法 |
|-------|------------|---------|
| 数据结构与场景 | `LoginStateServiceImpl.java` | `login()`, `validateToken()` |
| RedisTemplate | `RedisConfig.java` | `redisTemplate()`, `cacheManager()` |
| 缓存过期策略 | `ProductCacheServiceImpl.java` | `getProductByIdManual()` |
| 分布式锁 | `ProductCacheServiceImpl.java` | `setIfAbsent()`, `delete()` |
| 持久化机制 | `redis.conf` | RDB/AOF/混合持久化配置 |
| 缓存穿透/击穿/雪崩 | `ProductCacheServiceImpl.java` | 分布式锁 + 随机过期时间 |
| 序列化原理 | `RedisConfig.java` | `GenericJackson2JsonRedisSerializer` |
| 分布式锁Redlock | `SimpleDistributedLock.java` | Lua脚本解锁 |
| Token管理 | `LoginStateServiceImpl.java` | 单点登录/异常检测 |
| 缓存一致性 | `ProductCacheServiceImpl.java` | `@CacheEvict` + 先更新DB |
| 性能优化 | `ProductCacheServiceImpl.java` | `batchGetProducts()` Pipeline |
| 索引优化 | `EXPLAIN执行计划详解.sql` | 联合索引/覆盖索引 |
| N+1问题 | `ProductServiceImplOptimized.java` | `getThirdIdsByFirstIdOptimized()` |
| 热点缓存 | `ProductCacheServiceImpl.java` | 分布式锁 + 缓存预热 |
| 多级缓存 | `MultiLevelCache.java` | Caffeine + Redis |

---

> **版本历史**: v1.0 (2026-07-27)
> **贡献者**: Mall AI Team
> **核心源码路径**: 
> - `D:/code/codeClaudeCode/demo-practicalTrainingProject/mall-ai/mall-micro-cloud/mall-exercise/src/main/java/itcast/cloud/mall/exercise/redis/ProductCacheServiceImpl.java`
> - `D:/code/codeClaudeCode/demo-practicalTrainingProject/mall-ai/mall-micro-cloud/docs/redis/Redis实战15道业务场景题.md`
> - `D:/code/codeClaudeCode/demo-practicalTrainingProject/mall-ai/mall-micro-cloud/docs/redis/Spring-Boot-Redis实战全指南.md`
> - `D:/code/codeClaudeCode/demo-practicalTrainingProject/mall-ai/mall-micro-cloud/docs/sql/EXPLAIN执行计划详解.sql`