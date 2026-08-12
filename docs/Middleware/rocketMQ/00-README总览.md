# RocketMQ 深度剖析实战练习集 · 总览

> **编写说明**：本练习集基于《第七章 云商城购物车和订单服务的设计与实现》文档 **7.4 消息队列** 章节重构而成。原文是「讲解型」内容，告诉你**怎么用**；本练习集把它改造成 **24 道「场景驱动 + 原理深挖 + 编码落地 + 四类测试验收」的实战题**，逼迫你**动手做**，做到知其然更知其所以然。
>
> **适用场景**：Spring Cloud Alibaba 微服务商城项目（`mall-micro-cloud`），RocketMQ 5.x + Spring Cloud Stream 4.x。
>
> **前置知识**：Spring Boot 3.x、Spring Cloud、OpenFeign、Redis 基础、Docker 基本操作、对消息队列有概念性了解。

---

## 一、为什么需要这套练习

读完 7.4 你大概率会处于这种状态：

- ❌ 知道 StreamBridge.send 能发消息，但**不知道为什么 Stream 4.x 废弃了 `@Output` 注解**；
- ❌ 知道事务消息有半消息和回查，但**说不清 2PC 各阶段失败会发生什么**；
- ❌ 知道消费失败会进死信队列，但**没写过死信告警和人工补偿**；
- ❌ 知道「异步删购物车」用 MQ 解耦，但**没意识到 StreamBridge 调 Feign 会丢请求头**。

本练习集的每一题都遵循 **「场景痛点 → 抽象原理 → 设计 → 编码 → 四类测试 → 举一反三」** 的闭环，让你从「会用」升级到「会设计、会排查、会迁移」。

---

## 二、前置环境准备

### 1. RocketMQ 集群（Docker）

```bash
# 1) 创建集群局域网
docker network create --subnet=192.168.10.0/24 mq_net

# 2) NameServer
mkdir -p /data/local/rmq/srv/logs /data/local/rmq/srv/store
docker run --name rmqnamesrv -p 9876:9876 --network mq_net --ip 192.168.10.100 \
  -v /data/local/rmq/srv/logs:/home/rocketmq/logs \
  -v /data/local/rmq/srv/store:/home/rocketmq/store \
  -d apache/rocketmq sh mqnamesrv

# 3) Broker（broker.conf 中 namesrvAddr=192.168.10.100:9876, brokerIP1=本机IP）
docker run -d --name rmqbroker01 -p 10911:10911 -p 10909:10909 \
  --network mq_net --ip 192.168.10.11 \
  -e "NAMESRV_ADDR=rmqnamesrv:9876" -e JAVA_OPT="-Xms256m -Xmx512m" \
  apache/rocketmq sh mqbroker -c /home/rocketmq/rocketmq-5.5.0/conf/broker.conf

# 4) Web 控制台（浏览器访问 IP:9999）
docker run -d --name rmqadmin -p 9999:8080 --network mq_net --ip 192.168.10.254 \
  -e "JAVA_OPTS=-Drocketmq.namesrv.addr=192.168.10.100:9876 -Dcom.rocketmq.sendMessageWithVIPChannel=false -Duser.timezone='Asia/Shanghai'" \
  styletang/rocketmq-console-ng
```

> ⚠️ 若控制台 Topic 下看不到消息，多半是**时钟不同步**：`ntpdate -u ntp.aliyun.com && hwclock --systohc`。

### 2. Redis（消息去重/幂等用）

```bash
docker run -d --name redis-stack -p 6379:6379 -p 8001:8001 --restart=always \
  -e REDIS_ARGS="--requirepass 123456" redis/redis-stack
```

### 3. Maven 依赖（已在 `mall-common` / `mall-test-service` 中配置）

```xml
<dependency>
    <groupId>com.alibaba.cloud</groupId>
    <artifactId>spring-cloud-starter-stream-rocketmq</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-redis</artifactId>
</dependency>
<!-- 测试用：Testcontainers 启动 RocketMQ -->
<dependency>
    <groupId>org.testcontainers</groupId>
    <artifactId>rocketmq</artifactId>
    <scope>test</scope>
</dependency>
```

---

## 三、24 题总览表

| 题号 | 文件 | 核心技术 | 业务场景 | 难度 | 对应7.4章节 |
|:---:|------|------|------|:---:|:---:|
| 1 | 01-选型与价值剖析 | 异步化性能提升 | 订单创建链路 220ms→25ms | ⭐⭐ | 7.4.1 |
| 2 | 01-选型与价值剖析 | 解耦与故障隔离 | 购物车宕机不阻断下单 | ⭐⭐ | 7.4.1 |
| 3 | 01-选型与价值剖析 | MQ 技术选型决策 | 为什么首选 RocketMQ | ⭐⭐⭐ | 7.4.1 |
| 4 | 02-架构原理深挖 | NameServer 无状态注册中心 | Broker 心跳与路由发现 | ⭐⭐⭐ | 7.4.2 |
| 5 | 02-架构原理深挖 | Broker 主从与高可用 | 同步/异步刷盘与复制 | ⭐⭐⭐⭐ | 7.4.2 |
| 6 | 02-架构原理深挖 | Topic 与 MessageQueue 分区 | 订单 4 队列并行消费 | ⭐⭐⭐ | 7.4.2 |
| 7 | 02-架构原理深挖 | 消费者组与消费位点 | CLUSTERING vs BROADCASTING | ⭐⭐⭐⭐ | 7.4.2 |
| 8 | 03-SpringCloudStream整合 | Stream 四层模型 | Binder/Binding/Input/Output | ⭐⭐⭐ | 7.4.3 |
| 9 | 03-SpringCloudStream整合 | StreamBridge 动态绑定 | 为何废弃 @Output 注解 | ⭐⭐⭐ | 7.4.3 |
| 10 | 03-SpringCloudStream整合 | 函数式消费模型 | @Bean Consumer 绑定机制 | ⭐⭐⭐ | 7.4.3 |
| 11 | 04-高级特性实战 | Tag 标签与消息过滤 | 订单消息按类型路由 | ⭐⭐⭐ | 7.4.3 |
| 12 | 04-高级特性实战 | 延时消息（18 级别） | 订单超时未支付自动取消 | ⭐⭐⭐⭐ | 7.4.3 |
| 13 | 04-高级特性实战 | 重试与死信队列 | %RETRY% / %DLQ% 机制 | ⭐⭐⭐⭐ | 7.4.3 |
| 14 | 04-高级特性实战 | 并发消费与顺序消费 | 订单状态机有序性 | ⭐⭐⭐⭐⭐ | 7.4.3 |
| 15 | 04-高级特性实战 | 消息 Key 与消息轨迹 | 排查「消息丢了/重复了」 | ⭐⭐⭐ | 7.4.3 |
| 16 | 05-可靠性保障实战 | 消息发送可靠性 | 同步/异步/单向三种发送模式 | ⭐⭐⭐ | 7.4.3 |
| 17 | 05-可靠性保障实战 | 去重与幂等 | at-least-once + Redis SETNX | ⭐⭐⭐⭐ | 7.4.4 |
| 18 | 05-可靠性保障实战 | 消息存储与不丢失 | 刷盘策略 + 主从复制 | ⭐⭐⭐⭐ | 7.4.4 |
| 19 | 06-事务消息深度实战 | 事务消息原理 | 半消息 / 状态回查 / 2PC | ⭐⭐⭐⭐ | 7.4.5 |
| 20 | 06-事务消息深度实战 | 事务消息实战 | 库存扣减 + 订单最终一致性 | ⭐⭐⭐⭐⭐ | 7.4.5 |
| 21 | 06-事务消息深度实战 | 事务回查机制 | 60s 超时 / 15 次回查 / 幂等 | ⭐⭐⭐⭐ | 7.4.5 |
| 22 | 07-异步删购物车综合实战 | 异步解耦架构演进 | 从 Seata 全局回滚到 MQ | ⭐⭐⭐⭐ | 7.4.6 |
| 23 | 07-异步删购物车综合实战 | 请求头上下文透传 | MqHeaderUtil + MockRequest | ⭐⭐⭐⭐⭐ | 7.4.6 |
| 24 | 07-异步删购物车综合实战 | mall-consumer-service 搭建 | 独立消费服务全链路闭环 | ⭐⭐⭐⭐⭐ | 7.4.6 |

---

## 四、推荐学习路径

```
入门（理解为什么用 MQ）
  └─ 文件01（练习1-3）：建立「异步/解耦/削峰」直觉 + 选型决策
        ↓
架构（理解 RocketMQ 怎么组成）
  └─ 文件02（练习4-7）：NameServer/Broker/Topic/ConsumerGroup 四大件原理
        ↓
集成（学会在 Spring Cloud 中用）
  └─ 文件03（练习8-10）：Stream 四层模型 + StreamBridge + 函数式消费
        ↓
进阶（玩转高级特性）
  └─ 文件04（练习11-15）：Tag/延时/重试死信/顺序/轨迹 五大特性
        ↓
可靠（保证消息不丢不重）
  └─ 文件05（练习16-18）：发送可靠/幂等去重/存储不丢
        ↓
事务（解决分布式事务）
  └─ 文件06（练习19-21）：半消息/2PC/回查机制
        ↓
实战（打通真实业务全链路）
  └─ 文件07（练习22-24）：异步删购物车 + 上下文透传 + 消费者服务
```

---

## 五、每题统一结构（11 节）

为超越参考文档的 7 节深度，每题扩展为 **11 节闭环**：

```
## 练习N: 标题
### 1. 场景需求与问题驱动      ← 真实电商痛点
### 2. 抽象概念提取            ← 剥离业务，提炼机制 + 「为什么这么设计」
### 3. 思维链                  ← ASCII 数据流图
### 4. 详细设计与步骤分解      ← 有序列表 + 关键决策点
### 5. 具体实现                ← <details> 折叠 Java 代码
### 6. 测试验收标准            ← 功能/性能/可靠性验收清单
### 7. 单元测试                ← <details> 折叠 JUnit5 代码
### 8. 回归测试                ← <details> 测试套件场景
### 9. 冒烟测试                ← <details> 上线前最小验证 + curl/脚本
### 10. 中间件使用测试         ← <details> Testcontainers RocketMQ 端到端
### 11. 架构师点评与举一反三   ← > blockquote：性能分析 + 生产优化 + 同类迁移
---
```

**格式约定**（所有文件严格遵守）：
- 代码折叠：`<details><summary>点击展开/收起代码</summary>` + 空行 + ```` ```java ```` + 空行 + `</details>`，默认折叠。
- 测试代码 summary：`点击展开/收起测试代码`。
- 代码注释：`【关键步骤N】` 标注学习点。
- 包名：统一 `com.example.mall.*`（对应 `mall-services`/`mall-exercise` 真实模块）。
- 章节分隔：`---`；架构师点评：`>` blockquote + `**性能分析**:` / `**生产环境优化建议**:` 加粗标签。
- 每文件结尾 `## 总结`：汇总表 + `### 核心知识点总结`（无语言代码块）+ `### 进阶学习路径`。

---

## 六、测试技术栈说明

本练习集的「四类测试」覆盖从单测到端到端：

| 测试类型 | 工具 | 目的 |
|------|------|------|
| 单元测试 | JUnit5 + Mockito | 隔离中间件，验证业务逻辑分支 |
| 回归测试 | JUnit5 测试套件 | 确保新功能不破坏既有逻辑 |
| 冒烟测试 | curl + Shell 脚本 | 上线前最小可用性验证 |
| 中间件测试 | Testcontainers（rocketmq + redis）| 真实中间件端到端验证 |

> 中间件测试提供**双方案**：方案 A（推荐 CI，Testcontainers 自动起容器）、方案 B（本地连真实 Docker RocketMQ）。

---

## 七、学完即能动手 · 自检清单

完成 24 题后，问自己以下问题，能脱口而出即达标：

**原理层**
- [ ] NameServer 为什么是无状态的？相比 ZooKeeper 优势在哪？
- [ ] 同步刷盘 vs 异步刷盘、同步复制 vs 异步复制，四个组合分别什么场景用？
- [ ] 为什么 RocketMQ 用「同队列单消费者」保证顺序，而不是用锁？
- [ ] 半消息为什么对消费者不可见？回查为什么必须幂等？

**设计层**
- [ ] 给你一个「订单超时取消」需求，你会用延时消息还是定时任务？为什么？
- [ ] 消费者处理失败 16 次后进死信，你的告警 + 补偿方案是什么？
- [ ] StreamBridge 发消息后调 Feign，请求头丢了怎么办？为什么丢了？
- [ ] 库存扣减成功但发订单消息失败，用事务消息怎么保证最终一致？

**排查层**
- [ ] 消息堆积了 100 万条，你怎么定位是消费慢还是生产快？
- [ ] 用户说「订单重复创建了一次」，你从哪几个环节排查重复来源？
- [ ] 控制台看到 Topic 有消息但消费者收不到，排查路径是什么？

**迁移层**
- [ ] 把「异步删购物车」的能力，迁移到「积分发放」「库存补偿」「支付回调」三个场景，分别要注意什么？

---

## 八、与 7.4 文档章节对应关系

| 7.4 文档小节 | 对应练习 | 对应文件 |
|------|:---:|------|
| 7.4.1 消息中间件（价值 + 选型）| 练习 1、2、3 | 01-选型与价值剖析 |
| 7.4.2 RocketMQ（架构 + 概念 + 部署）| 练习 4、5、6、7 | 02-架构原理深挖 |
| 7.4.3 核心技术（Stream/延时/重试/顺序）| 练习 8-15 | 03-SpringCloudStream整合 + 04-高级特性实战 |
| 7.4.4 Redis 实现消息去重 | 练习 17、18 | 05-可靠性保障实战 |
| 7.4.5 事务消息 | 练习 19、20、21 | 06-事务消息深度实战 |
| 7.4.6 删除购物车（异步解耦实战）| 练习 22、23、24 | 07-异步删购物车综合实战 |

> 开始练习前，请确保 RocketMQ 集群与 Redis 已按「前置环境」启动。每一题都是**可独立运行**的，但按推荐路径顺序学习效果最佳。
