# XXL-Job Skill — 分布式任务调度中间件

> **一句话定位**：XXL-Job 是美团点评开源的轻量级分布式任务调度框架，在 mall-micro-cloud 中承担秒杀商品预热、订单超时取消、数据统计等定时任务。
> **项目模块**：mall-scheduler-service（调度服务）
> **版本**：XXL-Job 2.4.x

---

## 1. 核心概念

### 1.1 架构组件
| 组件 | 说明 |
|------|------|
| 调度中心 (Admin) | 管理调度任务，触发执行器，统一监控 |
| 执行器 (Executor) | 接收调度指令，执行任务逻辑 |
| 任务 (Job) | 具体的业务逻辑实现 |
| 日志 (Log) | 调度和执行日志，支持在线查看 |

### 1.2 任务类型
| 类型 | 说明 | 适用场景 |
|------|------|---------|
| Bean 模式（注解） | @XxlJob 注解方法 | 推荐，开发简单 |
| Bean 模式（API） | 实现 IJobHandler | 需要自定义初始化 |
| GLUE 模式（Java） | 在线编辑 Java 代码 | 热更新、快速调试 |
| GLUE 模式（Shell/Python） | 脚本任务 | 运维脚本 |

### 1.3 路由策略
| 策略 | 说明 | 适用场景 |
|------|------|---------|
| 第一个 | 固定第一个执行器 | 特定节点执行 |
| 最后一个 | 固定最后一个执行器 | 特定节点执行 |
| 轮询 | 依次分配 | 负载均衡 |
| 随机 | 随机分配 | 简单负载 |
| 一致性 HASH | 相同参数固定分配 | 分片处理 |
| 最不经常使用 | 优先选择使用频率最低 | 负载均衡 |
| 最近最久未使用 | 优先选择最久未使用 | 负载均衡 |
| 故障转移 | 失败自动切换到下一个 | 高可用 |
| 忙碌转移 | 检查忙碌状态，忙碌则跳过 | 避免重复执行 |
| 分片广播 | 广播到所有执行器，分片处理 | 大数据量分片处理 |

---

## 2. 配置模板

### 2.1 调度中心配置
```yaml
# xxl-job-admin application.yml
server:
  port: 8080
spring:
  datasource:
    url: jdbc:mysql://192.168.150.101:3306/xxl_job?useUnicode=true&characterEncoding=UTF-8
    username: root
    password: root123
    driver-class-name: com.mysql.cj.jdbc.Driver
```

### 2.2 执行器配置
```yaml
# mall-scheduler-service application.yml
xxl:
  job:
    admin:
      addresses: http://192.168.150.101:8080/xxl-job-admin
    accessToken: default_token
    executor:
      appname: mall-scheduler-executor
      address: ""
      ip: ""
      port: 9999
      logpath: /data/applogs/xxl-job/jobhandler
      logretentiondays: 30
```

### 2.3 执行器配置类
```java
@Configuration
public class XxlJobConfig {

    @Value("${xxl.job.admin.addresses}")
    private String adminAddresses;

    @Value("${xxl.job.executor.appname}")
    private String appname;

    @Bean
    public XxlJobSpringExecutor xxlJobExecutor() {
        XxlJobSpringExecutor executor = new XxlJobSpringExecutor();
        executor.setAdminAddresses(adminAddresses);
        executor.setAppname(appname);
        executor.setPort(9999);
        executor.setLogPath("/data/applogs/xxl-job/jobhandler");
        executor.setLogRetentionDays(30);
        return executor;
    }
}
```

---

## 3. 代码示例

### 3.1 秒杀商品预热
```java
package itcast.cloud.mall.scheduler.job;

import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class LoadSeckillProductTask {

    private final ISeckillGoodsService seckillGoodsService;

    /**
     * 秒杀商品预热：提前将秒杀商品加载到 Redis
     * cron: 0 0 0/1 * * ? （每小时执行）
     */
    @XxlJob("loadSeckillProduct")
    public void loadSeckillProduct() {
        log.info("开始加载秒杀商品到 Redis...");
        long start = System.currentTimeMillis();
        try {
            int count = seckillGoodsService.loadSeckillProductsToRedis();
            long cost = System.currentTimeMillis() - start;
            log.info("秒杀商品加载完成，共 {} 件，耗时 {}ms", count, cost);
        } catch (Exception e) {
            log.error("秒杀商品加载失败", e);
        }
    }
}
```

### 3.2 分片任务
```java
@XxlJob("shardingJobHandler")
public void shardingJobHandler() {
    // 获取分片参数
    int shardIndex = XxlJobHelper.getShardIndex();
    int shardTotal = XxlJobHelper.getShardTotal();

    log.info("分片参数：当前分片 = {}，总分片 = {}", shardIndex, shardTotal);

    // 查询需要处理的数据
    List<Long> orderIds = orderService.getPendingOrders();
    for (Long orderId : orderIds) {
        // 按 ID 取模分片
        if (orderId % shardTotal == shardIndex) {
            processOrder(orderId);
        }
    }
}
```

### 3.3 订单超时取消
```java
@XxlJob("cancelTimeoutOrder")
public void cancelTimeoutOrder() {
    // 每分钟执行
    log.info("开始检查超时未支付订单...");
    LocalDateTime deadline = LocalDateTime.now().minusMinutes(30);
    int count = orderService.cancelOrdersOlderThan(deadline);
    log.info("已取消 {} 笔超时未支付订单", count);
}
```

---

## 4. 场景实战

### 4.1 秒杀商品预热
```
场景：秒杀活动开始前，将商品信息加载到 Redis
策略：
1. 调度中心每小时触发一次
2. 执行器查询未来 2 小时内的秒杀活动
3. 将秒杀商品信息加载到 Redis
4. 秒杀期间直接读 Redis，不查数据库
```

### 4.2 分片批处理
```
场景：每天凌晨处理大量订单数据
策略：
1. 分片广播到所有执行器
2. 每个执行器按 ID 取模处理自己的数据
3. 并行处理，总耗时 = 单节点 / 节点数
```

### 4.3 失败重试
```
场景：通知下游服务失败后重试
策略：
1. 任务失败时，调度中心自动重试
2. 可配置重试次数和间隔
3. 超过重试次数后告警
```

---

## 5. 面试必备

| 问题 | 要点 |
|------|------|
| 分布式调度 vs @Scheduled？ | @Scheduled 单机无法集群，分布式调度支持分片、路由、高可用 |
| 调度中心如何调度？ | 调度中心通过注册中心发现执行器，触发任务执行 |
| 任务分片原理？ | 广播到所有执行器，每个执行器获得分片参数，按 ID 取模处理 |
| GLUE 模式？ | 在线编写代码，无需重启，适合热更新和调试 |
| 失败处理策略？ | 重试 + 故障转移 + 告警通知 |
| 如何保证任务不重复执行？ | 路由策略（第一个/轮询）+ 阻塞处理策略（丢弃/串行/并行）|
| 执行器注册？ | 启动时自动注册到调度中心，心跳保活 |

---

## 6. 故障排查

### 6.1 任务执行失败
```bash
# 查看调度日志
# 调度中心 → 任务管理 → 调度日志
# 查看执行器日志
tail -f /data/applogs/xxl-job/jobhandler/{yyyy-MM-dd}/**/*.log
```

### 6.2 常见问题
| 问题 | 排查 | 解决 |
|------|------|------|
| 任务未执行 | 检查调度中心和执行器连接 | 确认执行器注册成功 |
| 任务重复执行 | 检查路由策略 | 使用"第一个"或"轮询" |
| 执行超时 | 检查任务耗时 | 设置超时时间，优化逻辑 |
| 分片不均 | 检查分片逻辑 | 正确使用 shardIndex/shardTotal |

---

## 7. 参考链接

- [XXL-Job 官方文档](https://www.xuxueli.com/xxl-job/)
- [XXL-Job GitHub](https://github.com/xuxueli/xxl-job)